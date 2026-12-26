package fitness.vibe

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** V1 authenticates the full header (VIBE, version byte, salt, IV) with the UTF-8 snapshot. */
object CloudArchive {
    private const val MAGIC = 0x56494245
    private const val VERSION: Byte = 1
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BYTES = 16
    private const val KEY_BYTES = 32
    private const val HEADER_BYTES = 4 + 1 + SALT_BYTES + IV_BYTES
    private const val JSON_LIMIT = 32 * 1024 * 1024
    const val MAX_BYTES = HEADER_BYTES + JSON_LIMIT + TAG_BYTES

    private val random = SecureRandom()
    private val json = Json { encodeDefaults = true }

    fun newSalt(): ByteArray = ByteArray(SALT_BYTES).also(random::nextBytes)

    /** Callers own the input password and returned key and clear both after use. */
    fun derive(password: CharArray, salt: ByteArray): ByteArray {
        require(password.isNotEmpty() && salt.size == SALT_BYTES)
        val spec = PBEKeySpec(password, salt, 600_000, KEY_BYTES * 8)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun cipher(mode: Int, key: ByteArray, iv: ByteArray, archive: ByteArray): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BYTES * 8, iv))
            updateAAD(archive, 0, HEADER_BYTES)
        }

    fun encode(state: State, key: ByteArray, salt: ByteArray): ByteArray {
        require(key.size == KEY_BYTES && salt.size == SALT_BYTES)
        val plain = json.encodeToString(state).encodeToByteArray()
        try {
            require(plain.size <= JSON_LIMIT)
            val iv = ByteArray(IV_BYTES).also(random::nextBytes)
            val archive = ByteArray(HEADER_BYTES + plain.size + TAG_BYTES)
            ByteBuffer.wrap(archive).putInt(MAGIC).put(VERSION).put(salt).put(iv)
            val encrypt = cipher(Cipher.ENCRYPT_MODE, key, iv, archive)
            val written = encrypt.doFinal(plain, 0, plain.size, archive, HEADER_BYTES)
            check(written == plain.size + TAG_BYTES)
            return archive
        } finally {
            plain.fill(0)
        }
    }

    fun decode(bytes: ByteArray, password: CharArray): State {
        require(bytes.size in (HEADER_BYTES + TAG_BYTES + 1)..MAX_BYTES)
        val header = ByteBuffer.wrap(bytes)
        require(header.int == MAGIC && header.get() == VERSION)
        val salt = ByteArray(SALT_BYTES).also { header.get(it) }
        val iv = ByteArray(IV_BYTES).also { header.get(it) }
        val key = derive(password, salt)
        val plain = try {
            cipher(Cipher.DECRYPT_MODE, key, iv, bytes).doFinal(bytes, HEADER_BYTES, bytes.size - HEADER_BYTES)
        } finally {
            key.fill(0)
        }
        return try {
            validateBackup(plain.decodeToString(throwOnInvalidSequence = true))
        } finally {
            plain.fill(0)
        }
    }
}
