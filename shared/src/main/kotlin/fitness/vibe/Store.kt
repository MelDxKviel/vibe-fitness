package fitness.vibe

import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import androidx.room.*
import kotlinx.coroutines.*
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

// Keep each SQLite row below the cursor window limit even for multi-year histories.
@Entity
data class FragmentRow(@PrimaryKey val part: Int, val bytes: ByteArray)

@Dao
interface SnapshotDao {
    @Query("SELECT * FROM FragmentRow ORDER BY part")
    suspend fun read(): List<FragmentRow>
    @Query("DELETE FROM FragmentRow")
    suspend fun clear()
    @Insert suspend fun insert(rows: List<FragmentRow>)
    @Transaction suspend fun replace(rows: List<FragmentRow>) {
        clear()
        insert(rows)
    }
}

@Database(entities = [FragmentRow::class], version = 1, exportSchema = false)
abstract class VibeDatabase : RoomDatabase() {
    abstract fun snapshot(): SnapshotDao
}

@Serializable
internal data class Snapshot(
    val state: State = State(),
    val knownPhoneRev: Long = -1,
    val pending: Command? = null,
    val lastAction: String? = null
)

internal val codec = Json { encodeDefaults = true; ignoreUnknownKeys = true }
internal fun compress(value: String): ByteArray = ByteArrayOutputStream().use { out ->
    GZIPOutputStream(out).use { it.write(value.encodeToByteArray()) }
    out.toByteArray()
}
internal fun uncompress(bytes: ByteArray) =
    GZIPInputStream(bytes.inputStream()).bufferedReader().use { it.readText() }

class Store private constructor(private val context: Context) {
    companion object {
        @Volatile private var instance: Store? = null
        fun get(context: Context): Store = instance ?: synchronized(this) {
            instance ?: Store(context.applicationContext).also { instance = it }
        }
    }

    val side = if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_WATCH))
        Side.WATCH else Side.PHONE
    private val dao = Room.databaseBuilder(context, VibeDatabase::class.java, "vibe.db").build().snapshot()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val ui = Handler(Looper.getMainLooper()).asCoroutineDispatcher("VibeUI").immediate
    private val commands = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private val loaded = MutableStateFlow<State?>(null)
    val state = loaded.asStateFlow()
    private val waiting = MutableStateFlow(false)
    val pending = waiting.asStateFlow()
    private val failure = MutableStateFlow<String?>(null)
    val error = failure.asStateFlow()
    private var db = Snapshot()
    private var retry: Job? = null

    init {
        scope.launch {
            try {
                val rows = dao.read()
                if (rows.isNotEmpty()) {
                    val bytes = ByteArrayOutputStream().apply { rows.forEach { write(it.bytes) } }
                    db = codec.decodeFromString(uncompress(bytes.toByteArray()))
                }
                publish()
                send(request = true)
            } catch (e: Exception) {
                withContext(ui) { failure.value = "Не удалось открыть журнал. Данные не перезаписаны." }
                return@launch
            }
            for (operation in commands) {
                try {
                    operation()
                    if (failure.value != null) withContext(ui) { failure.value = null }
                } catch (_: Exception) {
                    withContext(ui) { failure.value = "Не удалось сохранить изменение. Повторите ещё раз." }
                }
            }
        }
    }

    private suspend fun publish() = withContext(ui) {
        loaded.value = db.state
        waiting.value = db.pending != null
        retry?.cancel()
        if (db.pending != null) retry = scope.launch {
            for (seconds in listOf(3, 10, 30)) {
                delay(seconds * 1000L)
                if (waiting.value) sync() else break
            }
        }
    }

    private suspend fun commit(next: Snapshot) {
        if (next == db) return
        val result = if (next.state == db.state) next else
            next.copy(state = next.state.copy(revision = db.state.revision + 1))
        val data = compress(codec.encodeToString(result))
        val rows = (data.indices step 262144).mapIndexed { index, start ->
            FragmentRow(index, data.copyOfRange(start, minOf(start + 262144, data.size)))
        }
        dao.replace(rows)
        db = result
        publish()
    }

    fun update(transform: (State) -> State) {
        commands.trySend {
            val next = transform(db.state)
            val snapshot = if (next.epoch != db.state.epoch) Snapshot(next) else db.copy(state = next)
            commit(snapshot)
            send()
        }
    }

    fun dispatch(action: Action) {
        val shown = loaded.value ?: return
        val command = shown.active?.let { Command(it.id, it.rev, action) }
        commands.trySend {
            val s = db.state
            if (db.lastAction != action.id && shown.epoch == s.epoch) {
                when {
                    action.kind == Kind.EFFECT || (action.kind == Kind.START && s.active == null) ||
                        command?.appliesTo(s, side) == true -> {
                        commit(db.copy(state = reduce(s, action, side, System.currentTimeMillis()),
                            lastAction = action.id))
                        send()
                    }
                    command != null && db.pending == null &&
                        command.appliesTo(s, if (side == Side.PHONE) Side.WATCH else Side.PHONE) -> {
                        commit(db.copy(pending = command))
                        send()
                    }
                }
            }
        }
    }

    fun sync() { commands.trySend { send(request = true) } }

    private fun send(request: Boolean = false, ack: String? = null) {
        val packet = Packet(side, db.state, db.pending, request, ack)
        scope.launch { WearLink.send(context, packet) }
    }

    internal fun receive(packet: Packet) {
        if (packet.sender == side) return
        commands.trySend {
            val original = db.state
            if (packet.state.version == original.version) {
                val remote = packet.state
                val merged = mergeReplica(original, remote, side, db.knownPhoneRev)
                val command = packet.command
                val accepted = command != null && original.epoch == remote.epoch &&
                    command.appliesTo(merged, side) && db.lastAction != command.action.id
                val result = if (accepted)
                    reduce(merged, command!!.action, side, System.currentTimeMillis()) else merged
                val pending = db.pending?.takeIf {
                    packet.ack != it.action.id && original.epoch == result.epoch &&
                        it.appliesTo(result, packet.sender)
                }
                commit(Snapshot(
                    result,
                    if (side == Side.WATCH) maxOf(db.knownPhoneRev, remote.revision) else -1,
                    pending,
                    if (accepted) command!!.action.id else db.lastAction
                ))
                if (packet.request || command != null ||
                    (side == Side.PHONE && (original != result || original.epoch != remote.epoch))) {
                    send(ack = command?.action?.id)
                }
            }
        }
    }
}
