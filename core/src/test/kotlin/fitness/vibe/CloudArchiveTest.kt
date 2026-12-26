package fitness.vibe

import org.junit.Assert.*
import org.junit.Test
import java.security.GeneralSecurityException
import java.util.Base64

class CloudArchiveTest {
    private val password = "Пароль для теста 🌊".toCharArray()

    // Independent V1 fixture (Python hashlib.pbkdf2_hmac and AESGCM).
    // The original JSON predates look, timers and optional profile fields.
    private fun legacy() = Base64.getDecoder().decode(
        "VklCRQEAAQIDBAUGBwgJCgsMDQ4PEBESExQVFhcYGRob0yYlb2omekZHPT/msKeus9qH" +
            "PWbazYQALVygL6HfjrRpALetOfALS/7+qwBWh5xcFSBBvHvL8q4POw=="
    )

    @Test fun readsOldSnapshotAndUnicodePassword() {
        assertEquals(State(profile = Profile(name = "Аня"), epoch = "v1"),
            CloudArchive.decode(legacy(), password))
    }

    @Test fun eachSaveUsesFreshIvAndPreservesLogsAndOriginalXp() {
        val slot = Slot(Coach.catalog.first(), 8)
        val session = Session(1, listOf(slot), owner = Side.WATCH, ended = 20,
            logs = listOf(Log(slot, 19, reps = 7)), earnedXp = 137)
        val state = State(Profile("Ира"), epoch = uid(), history = listOf(session), revision = 5)
        val salt = CloudArchive.newSalt()
        assertEquals(16, salt.size)
        val key = CloudArchive.derive(password, salt)
        assertEquals(32, key.size)
        val first = CloudArchive.encode(state, key, salt)
        val second = CloudArchive.encode(state, key, salt)
        assertFalse(first.copyOfRange(21, 33).contentEquals(second.copyOfRange(21, 33)))
        assertEquals(state, CloudArchive.decode(first, password))
        assertEquals(state, CloudArchive.decode(second, password))
    }

    @Test fun rejectsWrongPasswordAndTamperingBeforeParsing() {
        val bytes = legacy()
        assertThrows(GeneralSecurityException::class.java) {
            CloudArchive.decode(bytes, "Другой пароль".toCharArray())
        }
        for (index in listOf(5, 21, 33, bytes.lastIndex)) {
            val modified = bytes.clone()
            modified[index] = (modified[index].toInt() xor 1).toByte()
            assertThrows(GeneralSecurityException::class.java) { CloudArchive.decode(modified, password) }
        }
    }

    @Test fun rejectsInvalidHeaderSizeAndKeyMaterial() {
        for (invalid in listOf(ByteArray(20), legacy().apply { this[0] = 0 },
            legacy().apply { this[4] = 2 }, ByteArray(CloudArchive.MAX_BYTES + 1))) {
            assertThrows(IllegalArgumentException::class.java) { CloudArchive.decode(invalid, password) }
        }
        assertThrows(IllegalArgumentException::class.java) { CloudArchive.derive(password, ByteArray(15)) }
        assertThrows(IllegalArgumentException::class.java) {
            CloudArchive.encode(State(), ByteArray(16), CloudArchive.newSalt())
        }
    }

    @Test fun authenticatedSnapshotMustStillPassBackupValidation() {
        val salt = CloudArchive.newSalt()
        val key = CloudArchive.derive(password, salt)
        val invalid = State(Profile("Ира", age = -1), epoch = uid())
        val bytes = CloudArchive.encode(invalid, key, salt)
        assertThrows(IllegalArgumentException::class.java) { CloudArchive.decode(bytes, password) }
    }
}
