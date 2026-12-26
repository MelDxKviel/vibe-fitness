package fitness.vibe

import android.content.Context
import android.os.SystemClock
import com.google.android.gms.wearable.*
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.io.ByteArrayOutputStream

@Serializable
internal data class Packet(
    val sender: Side, val state: State, val command: Command?, val request: Boolean, val ack: String?,
    // Older readers ignore unknown fields but reject a new enum in the original command field.
    val timerCommand: Command? = null, val supportsTimer: Boolean = false
)

internal object WearLink {
    private const val PREFIX = "/vibe/v1/"
    const val CLOCK = "${PREFIX}clock"
    private const val CHUNK = 80 * 1024
    private const val LIMIT = 256
    private class Buffer(val pieces: Array<ByteArray?>, val started: Long)
    private val buffers = linkedMapOf<String, Buffer>()

    suspend fun sendClock(context: Context, peer: String, signal: ClockSignal) {
        runCatching {
            val payload = codec.encodeToString(signal).encodeToByteArray()
            Wearable.getMessageClient(context).sendMessage(peer, CLOCK, payload).await()
        }
    }

    suspend fun send(context: Context, packet: Packet) {
        runCatching {
            val nearby = Wearable.getNodeClient(context).connectedNodes.await().filter { it.isNearby }
            if (nearby.isEmpty()) return
            val payload = compress(codec.encodeToString(packet))
            val count = (payload.size + CHUNK - 1) / CHUNK
            if (count > LIMIT) return
            val id = uid()
            val client = Wearable.getMessageClient(context)
            for (node in nearby) for (index in 0 until count) {
                val part = payload.copyOfRange(index * CHUNK, minOf(payload.size, (index + 1) * CHUNK))
                client.sendMessage(node.id, "$PREFIX$id/$index/$count", part).await()
            }
        } // Play Services may be absent. The Room snapshot is retried on reconnect.
    }

    @Synchronized fun receive(event: MessageEvent): Packet? = runCatching {
        if (!event.path.startsWith(PREFIX) || event.data.size > CHUNK) return null
        val (id, indexString, countString) = event.path.removePrefix(PREFIX).split('/')
        val count = countString.toInt()
        val index = indexString.toInt()
        if (count !in 1..LIMIT || index !in 0 until count) return null
        val now = SystemClock.elapsedRealtime()
        buffers.entries.removeAll { now - it.value.started > 60_000L }
        val key = "${event.sourceNodeId}/$id"
        val buffer = buffers.getOrPut(key) { Buffer(arrayOfNulls(count), now) }
        if (buffers.size > 4) buffers.remove(buffers.keys.first())
        if (buffer.pieces.size != count) return null
        buffer.pieces[index] = event.data
        if (buffer.pieces.any { it == null }) return null
        buffers.remove(key)
        val bytes = ByteArrayOutputStream().apply { buffer.pieces.forEach { write(it!!) } }
        codec.decodeFromString<Packet>(uncompress(bytes.toByteArray()))
    }.getOrNull()
}

class VibeListener : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        if (event.path == WearLink.CLOCK) {
            val elapsed = SystemClock.elapsedRealtime()
            val now = System.currentTimeMillis()
            if (event.data.size > 1024) return
            val signal = runCatching { codec.decodeFromString<ClockSignal>(event.data.decodeToString()) }
                .getOrNull() ?: return
            Store.get(this).receiveClock(event.sourceNodeId, signal, elapsed, now)
        } else {
            WearLink.receive(event)?.let { Store.get(this).receive(event.sourceNodeId, it) }
        }
    }
    override fun onCapabilityChanged(info: CapabilityInfo) {
        if (info.nodes.any { it.isNearby }) Store.get(this).sync()
    }
}
