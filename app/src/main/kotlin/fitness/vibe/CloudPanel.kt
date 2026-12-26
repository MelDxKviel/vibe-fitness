package fitness.vibe

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable internal fun CloudPanel(s: State, restored: (State) -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val cloud by CloudFiles.status.collectAsStateWithLifecycle()
    var file by rememberSaveable { mutableStateOf<Uri?>(null) }
    var create by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) {
        file = it
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file = it }
    fun runTask(block: suspend () -> Unit) {
        busy = true
        message = ""
        scope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                message = if (create) "Не удалось подключить файл. Выберите хранилище с доступом на запись."
                else "Не удалось открыть копию. Проверьте файл, подключение и пароль."
            } finally { busy = false }
        }
    }

    Panel {
        Heading("Облачная копия")
        Hint("Выберите Google Диск или другое облако в меню Android. Если выбрать память телефона, копия останется на нём.")
        if (cloud.provider == null) {
            Hint("После тренировки и изменений журнала приложение обновляет зашифрованный файл. На другом телефоне откройте его и введите пароль.")
            if (s.profile.name.isNotBlank()) Primary("Подключить хранилище", !busy) {
                create = true
                message = ""
                save.launch("Vibe-Fitness.vibe")
            }
        } else {
            val time = Instant.ofEpochMilli(cloud.saved).atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("dd.MM.yyyy · HH:mm"))
            Text("${cloud.provider} · запись $time")
            Hint("Доставку на другие устройства выполняет выбранный сервис. Отключение сохранит файл в хранилище.")
            if (cloud.failed) Text("Запись не удалась. Проверьте доступ к файлу и повторите.", color = MaterialTheme.colorScheme.error)
            Primary("Обновить копию", !busy) {
                runTask { withContext(Dispatchers.IO) { CloudFiles.update(context, s, force = true) } }
            }
            TextButton(enabled = !busy, onClick = {
                runTask { withContext(Dispatchers.IO) { CloudFiles.disconnect(context) } }
            }) { Text("Отключить хранилище") }
        }
        OutlinedButton(enabled = !busy, onClick = {
            create = false
            message = ""
            load.launch(arrayOf("*/*"))
        }) { Text("Восстановить из облака") }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (message.isNotBlank() && file == null) Text(message)
    }
    file?.let { uri ->
        // Never put either password into a saved instance state.
        var pass by remember(uri) { mutableStateOf("") }
        var repeat by remember(uri) { mutableStateOf("") }
        val close = { if (!busy) { file = null; message = "" } }
        AlertDialog(onDismissRequest = close, title = { Heading(if (create) "Защитите копию" else "Открыть копию") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (create) Hint("Не менее 10 символов. Сохраните пароль отдельно. Без него восстановление невозможно.")
                    SecretField("Пароль", pass) { pass = it }
                    if (create) SecretField("Повторите пароль", repeat) { repeat = it }
                    if (message.isNotBlank()) Text(message, color = MaterialTheme.colorScheme.error)
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = close) { Text("Отмена") } },
            confirmButton = {
                TextButton(enabled = !busy && pass.isNotBlank() && (!create || (pass.length >= 10 && pass == repeat)),
                    onClick = {
                        runTask {
                            val password = pass.toCharArray()
                            val result = try {
                                withContext(Dispatchers.IO) {
                                    if (create) {
                                        CloudFiles.connect(context, uri, password)
                                        null
                                    } else CloudFiles.read(context, uri, password)
                                }
                            } finally { password.fill('\u0000') }
                            file = null
                            if (result != null) restored(result)
                        }
                    }) { Text(if (create) "Подключить" else "Проверить") }
            })
    }
}

@Composable private fun SecretField(title: String, value: String, set: (String) -> Unit) {
    OutlinedTextField(value, { if (it.length <= 256) set(it) }, label = { Text(title) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
}
