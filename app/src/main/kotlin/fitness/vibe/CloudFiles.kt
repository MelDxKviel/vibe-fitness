package fitness.vibe

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import androidx.core.net.toUri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.ByteArrayOutputStream
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal data class CloudStatus(val provider: String? = null, val saved: Long = 0, val failed: Boolean = false)

/** Only called on IO. Neither URI nor credentials are part of the journal sent to Wear. */
internal object CloudFiles {
    private const val ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    private const val ALIAS = "vibe.archive.v1"
    private val current = MutableStateFlow(CloudStatus())
    val status = current.asStateFlow()
    private fun Context.prefs() = getSharedPreferences("cloud_archive", Context.MODE_PRIVATE)
    private fun ByteArray.base64() = Base64.encodeToString(this, Base64.NO_WRAP)
    private fun String.bytes() = Base64.decode(this, Base64.NO_WRAP)

    private fun wrappingKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return ks.getKey(ALIAS, null) as? SecretKey ?: KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
            generateKey()
        }
    }

    private fun wrap(key: ByteArray, uri: Uri): ByteArray = Cipher.getInstance("AES/GCM/NoPadding").run {
        init(Cipher.ENCRYPT_MODE, wrappingKey())
        updateAAD(uri.toString().encodeToByteArray())
        iv + doFinal(key)
    }

    private fun unwrap(blob: ByteArray, uri: Uri): ByteArray = Cipher.getInstance("AES/GCM/NoPadding").run {
        init(Cipher.DECRYPT_MODE, wrappingKey(), GCMParameterSpec(128, blob, 0, 12))
        updateAAD(uri.toString().encodeToByteArray())
        doFinal(blob, 12, blob.size - 12)
    }

    private fun write(context: Context, uri: Uri, state: State, key: ByteArray, salt: ByteArray) {
        val data = CloudArchive.encode(state, key, salt)
        requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(data) }
    }

    @Synchronized fun connect(context: Context, uri: Uri, password: CharArray) {
        require(uri.scheme == "content" && password.size >= 10)
        val state = requireNotNull(Store.get(context).state.value)
        require(state.active == null && state.profile.name.isNotBlank())
        val prefs = context.prefs()
        val provider = context.packageManager.resolveContentProvider(uri.authority.orEmpty(), 0)
            ?.loadLabel(context.packageManager)?.toString() ?: uri.authority.orEmpty()
        val salt = CloudArchive.newSalt()
        val key = CloudArchive.derive(password, salt)
        try {
            val wrapped = wrap(key, uri)
            context.contentResolver.takePersistableUriPermission(uri, ACCESS)
            try {
                write(context, uri, state, key, salt)
                val now = System.currentTimeMillis()
                prefs.edit(commit = true) {
                    putString("uri", uri.toString())
                    putString("key", wrapped.base64())
                    putString("salt", salt.base64())
                    putString("epoch", state.epoch)
                    putString("provider", provider)
                    putLong("revision", state.revision)
                    putLong("time", now)
                }
                current.value = CloudStatus(provider, now)
            } catch (e: Exception) {
                runCatching { context.contentResolver.releasePersistableUriPermission(uri, ACCESS) }
                throw e
            }
        } finally { key.fill(0) }
    }

    @Synchronized fun disconnect(context: Context) {
        val prefs = context.prefs()
        val path = prefs.getString("uri", null)
        prefs.edit(commit = true) { clear() }
        current.value = CloudStatus()
        if (path != null) runCatching {
            context.contentResolver.releasePersistableUriPermission(path.toUri(), ACCESS)
        }
    }

    @Synchronized fun update(context: Context, state: State, force: Boolean = false) {
        val prefs = context.prefs()
        val path = prefs.getString("uri", null) ?: return
        if (state != Store.get(context).state.value) return
        // Reset and import must never overwrite the existing remote copy.
        if (state.epoch != prefs.getString("epoch", null) || state.profile.name.isBlank()) {
            disconnect(context)
            return
        }
        val previous = CloudStatus(prefs.getString("provider", null), prefs.getLong("time", 0))
        if (current.value.provider == null) current.value = previous
        if (state.active != null || (!force && state.revision <= prefs.getLong("revision", -1))) return
        try {
            val uri = path.toUri()
            val salt = requireNotNull(prefs.getString("salt", null)).bytes()
            val key = unwrap(requireNotNull(prefs.getString("key", null)).bytes(), uri)
            try { write(context, uri, state, key, salt) } finally { key.fill(0) }
            val now = System.currentTimeMillis()
            prefs.edit { putLong("revision", state.revision); putLong("time", now) }
            current.value = previous.copy(saved = now)
        } catch (_: Exception) {
            current.value = previous.copy(failed = true)
        }
    }

    fun read(context: Context, uri: Uri, password: CharArray): State {
        require(uri.scheme == "content")
        val bytes = ByteArrayOutputStream()
        requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
            val chunk = ByteArray(16384)
            while (true) {
                val n = input.read(chunk)
                if (n < 0) break
                require(bytes.size() + n <= CloudArchive.MAX_BYTES)
                bytes.write(chunk, 0, n)
            }
        }
        return CloudArchive.decode(bytes.toByteArray(), password)
    }
}
