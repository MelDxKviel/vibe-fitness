package fitness.vibe

import org.junit.Assert.*
import org.junit.Test

class ReleaseTest {
    private val hash = "abcd".repeat(16)
    private val release = """{"tag_name":"v1.10.0","draft":false,"prerelease":false,
        "assets":[{"name":"Vibe-Fitness-Watch.apk"},{"name":"$PHONE_APK","size":3456,
        "browser_download_url":"$RELEASE_PAGE/download/v1.10.0/$PHONE_APK","digest":"sha256:$hash"}]}"""

    @Test fun comparesNumericPartsAndChoosesPhone() {
        assertEquals(PhoneUpdate("1.10.0", 3456, hash), phoneUpdate("1.9.9", release))
        assertNull(phoneUpdate("1.10.0", release))
        assertNull(phoneUpdate("2.0.0", release))
    }

    @Test fun ignoresUntrustedLocationPrereleaseAndBrokenMetadata() {
        for ((key, replacement) in listOf("github.com" to "example.org", "false" to "true",
            "v1.10.0" to "v2.0.0-beta", hash to "00", "3456" to "999999999", PHONE_APK to "other.apk")) {
            assertThrows(RuntimeException::class.java) {
                phoneUpdate("1.3.0", release.replace(key, replacement))
            }
        }
    }
}
