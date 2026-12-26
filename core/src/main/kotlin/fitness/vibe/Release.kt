package fitness.vibe

import kotlinx.serialization.json.*

const val GITHUB_REPO = "MelDxKviel/vibe-fitness"
const val RELEASE_PAGE = "https://github.com/$GITHUB_REPO/releases"
const val PHONE_APK = "Vibe-Fitness-Phone.apk"

data class PhoneUpdate(val version: String, val size: Long, val sha256: String) {
    val url get() = "$RELEASE_PAGE/download/v$version/$PHONE_APK"
}

private fun versionParts(version: String): List<Int> {
    require(Regex("""(0|[1-9][0-9]{0,8})(\.(0|[1-9][0-9]{0,8})){2}""").matches(version))
    return version.split('.').map { it.toInt() }
}

fun phoneUpdate(installed: String, response: String): PhoneUpdate? {
    val release = Json.parseToJsonElement(response).jsonObject
    require(!release.getValue("draft").jsonPrimitive.boolean && !release.getValue("prerelease").jsonPrimitive.boolean)
    val tag = release.getValue("tag_name").jsonPrimitive.content
    require(tag.startsWith("v"))
    val version = tag.drop(1)
    val delta = versionParts(version).zip(versionParts(installed)) { a, b -> a.compareTo(b) }
    if (delta.firstOrNull { it != 0 } != 1) return null
    val apk = release.getValue("assets").jsonArray.map { it.jsonObject }
        .single { it["name"]?.jsonPrimitive?.content == PHONE_APK }
    val size = apk.getValue("size").jsonPrimitive.long
    val digest = apk.getValue("digest").jsonPrimitive.content
    require(size in 1..128L * 1024 * 1024 && digest.matches(Regex("sha256:[0-9a-f]{64}")))
    val update = PhoneUpdate(version, size, digest.removePrefix("sha256:"))
    require(apk.getValue("browser_download_url").jsonPrimitive.content == update.url)
    return update
}
