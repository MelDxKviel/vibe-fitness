package fitness.vibe

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.*
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import java.time.*
import java.time.format.DateTimeFormatter
import kotlin.math.*


import androidx.activity.result.contract.ActivityResultContracts
import android.os.Build
import android.net.Uri
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream

fun resumeGame(store: Store) {
    store.update { s ->
        if (!s.away) s else s.copy(breaks = s.breaks.dropLast(1) +
            s.breaks.last().copy(end = System.currentTimeMillis()))
    }
}

@Composable fun Preferences(s: State, store: Store, go: (String) -> Unit) {
    val context = LocalContext.current
    val p = s.settings
    fun set(next: Settings) = store.update { it.copy(settings = next) }
    var requestTimer by rememberSaveable { mutableStateOf(false) }
    var allowed by remember { mutableStateOf(context.notificationsAllowed()) }
    var exact by remember { mutableStateOf(context.exactTimersAllowed()) }
    LifecycleResumeEffect(Unit) {
        allowed = context.notificationsAllowed()
        exact = context.exactTimersAllowed()
        onPauseOrDispose {}
    }
    fun changeAlert(timer: Boolean, on: Boolean) = store.update {
        it.copy(settings = if (timer) it.settings.copy(workoutNotifications = on) else it.settings.copy(reminders = on))
    }
    val grant = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = granted
        if (granted) changeAlert(requestTimer, true)
        if (!allowed) Toast.makeText(context,"Уведомления отключены в системе",Toast.LENGTH_LONG).show()
    }
    fun enable(timer: Boolean, on: Boolean) {
        if (on && !allowed && Build.VERSION.SDK_INT >= 33) {
            requestTimer = timer
            grant.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else changeAlert(timer, on)
    }
    Title("Настройки")
    Panel {
        Link("Профиль, цели и ограничения",Icons.Default.Person) { go("Профиль") }
        Link("Часы и Health Connect",Icons.Default.Favorite) { go("Интеграции") }
        Link("Данные и резервная копия",Icons.AutoMirrored.Filled.List) { go("Данные") }
        Link("Как это работает",Icons.Default.Info) { go("Справка") }
    }
    Panel {
        Heading("Перерыв")
        Hint("На время перерыва приостанавливаются задания, напоминания и накопление ржавчины. Рабочие веса после перерыва проходят повторную калибровку.")
        if (s.away) Primary("Завершить · ${s.breaks.last().reason}") { resumeGame(store) }
        else ChipRow(listOf("Отпуск","Болезнь"),-1) { i ->
            store.update { if (it.away) it else it.copy(breaks = it.breaks + Break(System.currentTimeMillis(),reason = if (i == 0) "Отпуск" else "Болезнь")) }
        }
    }
    Panel {
        Heading("Оформление")
        ChipRow(listOf("Система","Светлая","Тёмная"),p.theme) { set(p.copy(theme = it)) }
        Toggle("Анимации",p.motion) { set(p.copy(motion = it)) }
        Toggle("Вибрация",p.vibration) { set(p.copy(vibration = it)) }
        Toggle("Звуки",p.sound) { set(p.copy(sound = it)) }
        Hint("Вес отягощений")
        ChipRow(listOf("Килограммы","Фунты"),if (p.pounds) 1 else 0) { set(p.copy(pounds = it == 1)) }
    }
    Panel {
        Heading("Уведомления")
        Toggle("Таймер тренировки", p.workoutNotifications) { enable(true, it) }
        Hint("На экране блокировки видно время. По окончании отдыха и упражнения придёт сигнал.")
        if (!allowed) TextButton(onClick = {
            runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)) }
        }) { Text("Разрешить уведомления в системе") }
        if (p.workoutNotifications && !exact && Build.VERSION.SDK_INT >= 31) {
            Hint("В фоне сигнал может задержаться. Для точного таймера разрешите будильники.")
            TextButton(onClick = {
                runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    ("package:" + context.packageName).toUri())) }
                    .onFailure { Toast.makeText(context, "Откройте настройки будильников Android", Toast.LENGTH_LONG).show() }
            }) { Text("Настроить точный сигнал") }
        }
        Toggle("Ежедневные напоминания",p.reminders) { enable(false, it) }
        if (p.reminders) {
            Text("Около ${p.hour}:00 по местному времени")
            Slider(p.hour.toFloat(),{ set(p.copy(hour = it.roundToInt())) },valueRange = 0f..23f,steps = 22)
        }
    }
    UpdatePanel()
    TextButton(onClick = { go("Приватность") }) { Text("Приватность") }
}
private val backup = Json { encodeDefaults = true }

@Composable fun DataScreen(s: State, store: Store, home: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf("") }
    var imported by remember { mutableStateOf<State?>(null) }
    var status by remember { mutableStateOf("") }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            status = withContext(Dispatchers.IO) {
                runCatching {
                    requireNotNull(context.contentResolver.openOutputStream(uri)).bufferedWriter().use { out ->
                        out.write(backup.encodeToString(s))
                    }
                    "Копия сохранена"
                }.getOrElse { "Не удалось записать файл" }
            }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val parsed = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = ByteArrayOutputStream()
                    requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                        val buffer = ByteArray(16384)
                        while (true) {
                            val size = input.read(buffer)
                            if (size <= 0) break
                            require(bytes.size()+size <= 32*1024*1024)
                            bytes.write(buffer,0,size)
                        }
                    }
                    validateBackup(bytes.toString("UTF-8"))
                }.getOrNull()
            }
            if (parsed == null) status = "Не удалось прочитать копию Vibe Fitness. Проверьте версию и размер файла."
            else { imported = parsed; confirm = "Восстановить копию" }
        }
    }
    Title("Данные")
    CloudPanel(s) { imported = it; confirm = "Восстановить копию" }
    Panel {
        Heading("Резервная копия")
        Hint("JSON содержит личные сведения и историю. Храните файл в защищённом месте. Для восстановления выберите собственную копию размером до 32 МБ.")
        if (s.profile.name.isNotBlank()) Primary("Экспорт в JSON") { save.launch("vibe-${LocalDate.now()}.json") }
        OutlinedButton(onClick = { open.launch(arrayOf("application/json","text/plain","application/octet-stream")) }) {
            Text("Восстановить из JSON")
        }
        if (status.isNotBlank()) Text(status)
    }
    if (s.profile.name.isNotBlank()) Panel {
        Heading("Сброс и удаление")
        Hint("Сначала синхронизируйте часы, чтобы не потерять новые занятия. Сброс и удаление отключат облачную копию. Внешние файлы и записи Health Connect сохранятся.")
        listOf("Удалить измерения","Сбросить прогресс","Удалить все данные").forEach { label ->
            TextButton(onClick = { confirm = label }) { Text(label,color = MaterialTheme.colorScheme.error) }
        }
    }
    if (confirm.isNotBlank()) {
        val action = confirm
        val detail = when (action) {
            "Восстановить копию" -> "Профиль ${imported?.profile?.name} · тренировок ${imported?.history?.size} · ${imported?.history?.sumOf { it.earnedXp }} XP за занятия. Текущий журнал будет заменён, облачная запись отключится."
            "Удалить измерения" -> "Удалятся замеры, включая импортированные показатели и данные самочувствия в истории."
            "Сбросить прогресс" -> "История, достижения и опыт удалятся. Профиль, запреты и каталог сохранятся."
            else -> "Профиль, настройки и все записи Vibe Fitness будут удалены без возможности отмены."
        }
        Confirm("$action?",detail,{ confirm = "" }) {
            val value = imported
            store.update { old ->
                val next = when (action) {
                    "Восстановить копию" -> value ?: old
                    "Удалить измерения" -> old.copy(checks = emptyList(),history = old.history.map { it.copy(check = CheckIn()) })
                    "Сбросить прогресс" -> State(profile = old.profile.copy(startLevel = 0,created = System.currentTimeMillis()),
                        settings = old.settings, custom = old.custom,template = old.template)
                    else -> State()
                }
                next.copy(epoch = uid())
            }
            home()
        }
    }
}
@Composable fun Help() {
    Title("Как это работает")
    Panel {
        Heading("Занятия")
        Text("Сначала подберите лёгкий комфортный вес. В первые семь дней тренер собирает обратную связь. Отмечайте запас повторов и технику. При боли остановитесь и используйте кнопку самочувствия. Возврат исключённого движения доступен в профиле.")
        Hint("Настройки снарядов и исключения применяются к автоподбору, своему плану и замене. Нет подходящей нагрузки — выберите отдых.")
    }
    Panel {
        Heading("Развитие")
        Text("За план можно получить до 250 XP и бонусы. Засчитывается выполнение с сохранённой техникой в пределах числа тренировочных дней. Дополнительный вес не увеличивает награду. Следующий уровень стоит 250 + 20 × уровень.")
        Hint("После двух недель без занятий ржавчина временно блокирует часть XP. Достаточно одного или двух тренировочных дней для возврата. Показатели силы, выносливости и гибкости рассчитываются отдельно.")
    }
    Panel {
        Heading("Справочник эффектов")
        Text("Вода · 8 ч после занятия\nБелковая поддержка · 6 ч после силовой работы\nОтдых · 24 ч после отметки об усталости или коротком сне\nВ ритме · два дня занятий за последние семь дней")
        Hint("«Готово» отмечает действие. «Позже» возвращает карточку через час, пока она актуальна. Это игровые отметки без обещаний физиологического результата.")
    }
}
