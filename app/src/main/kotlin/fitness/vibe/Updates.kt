package fitness.vibe

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import fitness.vibe.app.BuildConfig
import kotlinx.coroutines.*
import java.io.File
import java.io.InputStream
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

private const val API = "https://api.github.com/repos/$GITHUB_REPO/releases/latest"

private fun <T> github(url: String, read: (InputStream) -> T): T {
    var target = URL(url)
    repeat(4) {
        require(target.protocol == "https" && target.host in setOf("api.github.com", "github.com",
            "release-assets.githubusercontent.com", "objects.githubusercontent.com"))
        val connection = target.openConnection() as HttpsURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("User-Agent", "Vibe-Fitness-Android")
            when (connection.responseCode) {
                200 -> return connection.inputStream.use(read)
                301, 302, 303, 307, 308 -> target = URL(target, requireNotNull(connection.getHeaderField("Location")))
                else -> error("GitHub ${connection.responseCode}")
            }
        } finally { connection.disconnect() }
    }
    error("Too many redirects")
}

private fun latest() = github(API) { input ->
    val json = StringBuilder()
    input.bufferedReader().use { reader ->
        val buffer = CharArray(4096)
        while (true) {
            val n = reader.read(buffer)
            if (n < 0) break
            require(json.length + n <= 1024 * 1024)
            json.append(buffer, 0, n)
        }
    }
    phoneUpdate(BuildConfig.VERSION_NAME, json.toString())
}

@Suppress("DEPRECATION")
private fun checkPackage(context: Context, apk: File, expected: PhoneUpdate) {
    val pm = context.packageManager
    val current = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
    val next = requireNotNull(pm.getPackageArchiveInfo(apk.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES))
    require(next.packageName == current.packageName && next.longVersionCode > current.longVersionCode &&
        next.versionName == expected.version)
    val signers = requireNotNull(current.signingInfo).apkContentsSigners
    require(signers.isNotEmpty() && signers.contentEquals(requireNotNull(next.signingInfo).apkContentsSigners))
}

private suspend fun download(context: Context, update: PhoneUpdate): File = withContext(Dispatchers.IO) {
    val folder = File(context.cacheDir, "updates").apply { mkdirs() }
    val apk = File.createTempFile("phone-", ".apk", folder)
    try {
        val hash = MessageDigest.getInstance("SHA-256")
        github(update.url) { source ->
            apk.outputStream().use { output ->
                var total = 0L
                val buffer = ByteArray(65536)
                while (true) {
                    ensureActive()
                    val n = source.read(buffer)
                    if (n < 0) break
                    total += n
                    require(total <= update.size)
                    hash.update(buffer, 0, n)
                    output.write(buffer, 0, n)
                }
                require(total == update.size)
            }
        }
        require(hash.digest().joinToString("") { "%02x".format(it) } == update.sha256)
        checkPackage(context, apk, update)
        folder.listFiles()?.filter { it != apk && it.extension == "apk" }?.forEach { it.delete() }
        apk
    } catch (e: Exception) {
        apk.delete()
        throw e
    }
}

@Composable internal fun UpdatePanel() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var update by remember { mutableStateOf<PhoneUpdate?>(null) }
    var ready by remember { mutableStateOf<File?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    fun runAction(failure: String, action: suspend () -> Unit) {
        busy = true
        scope.launch {
            try { action() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { message = failure }
            finally { busy = false }
        }
    }
    Panel {
        Heading("Обновления · ${BuildConfig.VERSION_NAME}")
        Hint("Проверка по запросу через GitHub. APK часов обновляется отдельно.")
        if (message.isNotBlank()) Text(message)
        if (busy) LinearProgressIndicator()
        val newer = update
        val apk = ready
        when {
            newer == null -> OutlinedButton(enabled = !busy, onClick = {
                message = "Проверяем GitHub…"
                runAction("Не удалось проверить версию. Проверьте сеть или откройте релизы.") {
                    val result = withContext(Dispatchers.IO) { latest() }
                    update = result
                    message = if (result == null) "Установлена актуальная версия" else "Доступна версия ${result.version}"
                }
            }) { Text("Проверить обновления") }
            apk == null -> Primary("Скачать на телефон · ${newer.size / 1048576} МБ", !busy) {
                message = "Загружаем и проверяем APK…"
                runAction("Загрузка или проверка APK не удалась. Установка отменена.") {
                    ready = download(context, newer)
                    message = "Версия ${newer.version} · подпись и файл проверены"
                }
            }
            else -> Primary("Установить обновление", !busy) {
                runAction("Не удалось открыть установщик. Проверьте разрешения Android.") {
                    if (!apk.isFile) {
                        ready = null
                        message = "Кэш очищен. Загрузите APK ещё раз."
                    } else if (!context.packageManager.canRequestPackageInstalls()) {
                        message = "Разрешите установку из Vibe Fitness, вернитесь и нажмите «Установить обновление»."
                        context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            "package:${context.packageName}".toUri()))
                    } else {
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
                        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,
                            "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                    }
                }
            }
        }
        TextButton(onClick = {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, "$RELEASE_PAGE/latest".toUri())) }
                .onFailure { message = "Не найден браузер" }
        }) { Text("Релизы и APK часов") }
    }
}
