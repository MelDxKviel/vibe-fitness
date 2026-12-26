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


import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.*
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlin.reflect.KClass
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

private val types = listOf(SleepSessionRecord::class, StepsRecord::class, RestingHeartRateRecord::class,
    HeartRateRecord::class, ExerciseSessionRecord::class, DistanceRecord::class, TotalCaloriesBurnedRecord::class,
    WeightRecord::class, BodyFatRecord::class, Vo2MaxRecord::class)
private val permissions = types.map { HealthPermission.getReadPermission(it) }.toSet()

private suspend fun readHealth(client: HealthConnectClient): CheckIn? {
    val granted = client.permissionController.getGrantedPermissions()
    val now = Instant.now()
    val day = TimeRangeFilter.between(now.minusSeconds(86400),now)
    val today = TimeRangeFilter.between(LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant(),now)
    val month = TimeRangeFilter.between(now.minusSeconds(29 * 86400L),now)
    suspend fun <T: Record> records(type: KClass<T>, range: TimeRangeFilter = day) =
        if (HealthPermission.getReadPermission(type) !in granted) emptyList() else runCatching {
            client.readRecords(ReadRecordsRequest(type,range,ascendingOrder = false)).records
        }.getOrDefault(emptyList())
    val sleep = records(SleepSessionRecord::class,TimeRangeFilter.between(now.minusSeconds(36*3600), now))
        .filter { it.endTime > now.minusSeconds(86400) }.maxByOrNull { Duration.between(it.startTime,it.endTime) }
    val stages = sleep?.stages.orEmpty().groupBy { it.stage }.mapValues { (_, parts) ->
        parts.sumOf { Duration.between(it.startTime,it.endTime).seconds }
    }
    val names = mapOf(0 to "Неизвестно",1 to "Бодрствование",2 to "Сон",3 to "Вне постели",
        4 to "Лёгкий",5 to "Глубокий",6 to "Быстрый",7 to "Пробуждения")
    val duration = sleep?.let {
        val known = stages.filterKeys { k -> k in setOf(2,4,5,6) }.values.sum()
        (if (known > 0) known else Duration.between(it.startTime,it.endTime).seconds)/3600.0
    }?.takeIf { it in 0.0..24.0 }
    val steps = runCatching { client.aggregate(AggregateRequest(setOf(StepsRecord.COUNT_TOTAL),today))[StepsRecord.COUNT_TOTAL] }.getOrNull()
    val distance = runCatching { client.aggregate(AggregateRequest(setOf(DistanceRecord.DISTANCE_TOTAL),today))[DistanceRecord.DISTANCE_TOTAL]?.inKilometers }.getOrNull()
    val kcal = runCatching { client.aggregate(AggregateRequest(setOf(TotalCaloriesBurnedRecord.ENERGY_TOTAL),today))[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories }.getOrNull()
    val hr = records(HeartRateRecord::class).firstOrNull()?.samples?.lastOrNull()?.beatsPerMinute
    val rest = records(RestingHeartRateRecord::class).firstOrNull()?.beatsPerMinute?.toInt()
    val vo2 = records(Vo2MaxRecord::class,month).firstOrNull()?.vo2MillilitersPerMinuteKilogram
    val weight = records(WeightRecord::class,month).firstOrNull()?.weight?.inKilograms
    val fat = records(BodyFatRecord::class,month).firstOrNull()?.percentage?.value
    val workouts = records(ExerciseSessionRecord::class,today).size.takeIf { it > 0 }
    if (listOf(steps,distance,kcal,hr,rest,vo2,weight,fat,workouts,duration).all { it == null }) return null
    return CheckIn(now.toEpochMilli(),sleep = duration,vo2 = vo2,pulse = rest,weight = weight,
        steps = steps,distanceKm = distance,calories = kcal,fat = fat,workouts = workouts,
        stages = stages.map { (id, seconds) -> "${names[id] ?: "Фаза"} ${seconds/60} мин" }.joinToString(),
        source = "Health Connect" + (hr?.let { " · пульс $it уд/мин" } ?: ""))
}

@Composable fun Privacy() {
    Title("Приватность")
    Panel {
        Heading("Ваш журнал")
        Text("Имя, параметры, ограничения, тренировки и показатели здоровья хранятся в базе на устройстве. Сервер Vibe Fitness не используется. При сопряжении копия профиля и журнала передаётся приложению на часах через Wear OS Data Layer. Возможна защищённая ретрансляция через Google.")
        Text("Health Connect используется только по вашему запросу. Сон помогает подобрать нагрузку. Активность, состав тела и пульс дополняют дневник, VO₂max используется в оценке выносливости. Запись в Health Connect не ведётся.")
        Text("Разрешения отзываются через системные настройки. Загруженные измерения можно удалить в разделе «Данные». Экспорт JSON и CSV создаёт незашифрованные файлы в выбранном вами месте. Отчёт попадает в буфер обмена только при копировании.")
        Text("Если подключить облачную копию, выбранный сервис получает зашифрованный файл журнала. Для восстановления нужен ваш пароль. При отключении копия останется в хранилище.")
        Text("По кнопке проверки обновлений телефон обращается к GitHub за версией. Загрузка APK требует отдельного нажатия. Данные профиля и занятий на GitHub не отправляются.")
    }
}

@Composable fun HealthScreen(s: State, store: Store, privacy: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<CheckIn?>(null) }
    val available = remember { runCatching { HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE }.getOrDefault(false) }
    fun read() {
        scope.launch {
            message = "Читаю доступные записи…"
            preview = runCatching { withContext(Dispatchers.IO) { readHealth(HealthConnectClient.getOrCreate(context)) } }.getOrNull()
            message = if (preview == null) "Нет доступных записей. Проверьте разрешения и передачу из Samsung Health." else "Проверьте перед сохранением"
        }
    }
    val request = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { read() }
    Title("Устройства")
    Panel {
        Heading("Galaxy Watch")
        Hint("Установите APK часов и откройте приложение на обоих устройствах. После первого обмена можно заниматься автономно.")
        val last by store.lastSync.collectAsStateWithLifecycle()
        var checking by remember { mutableStateOf(false) }
        var missed by remember { mutableStateOf(false) }
        Hint(last?.let {
            "Получены данные с часов · " + Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("dd.MM · HH:mm:ss"))
        } ?: "В этом сеансе данные с часов ещё не поступали")
        OutlinedButton(enabled = !checking, onClick = {
            checking = true
            scope.launch {
                val previous = last
                store.sync()
                missed = withTimeoutOrNull(12_000) { store.lastSync.filterNotNull().first { it != previous } } == null
                checking = false
            }
        }) { Text(if (checking) "Ждём ответ часов…" else "Синхронизировать") }
        LaunchedEffect(last) { missed = false }
        if (missed && !checking) Hint("Нет ответа. Откройте приложение на часах и проверьте связь. Журнал сохранён на телефоне.")
    }
    Panel {
        Heading("Health Connect")
        Hint("Источник записей выбирается в Health Connect. Разрешите Samsung Health делиться нужными данными. Доступ можно дать частично.")
        Hint("Активность за сегодня, самая длинная завершившаяся сессия сна и пульс за сутки. Состав тела и VO₂max — последняя запись за 29 дней. Отсутствующие данные не заменяются нулём.")
        if (available) {
            Primary("Выбрать разрешения") { request.launch(permissions) }
            OutlinedButton(onClick = { read() }) { Text("Обновить показатели") }
            TextButton(onClick = { runCatching { context.startActivity(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)) }
                .onFailure { message = "Откройте настройки Health Connect на телефоне" } }) { Text("Управление доступом") }
        } else Hint("Health Connect недоступен. Ручной ввод есть в разделе «Навыки».")
        if (message.isNotBlank()) Text(message)
        preview?.let { m ->
            SummaryMeasures(m)
            Primary("Сохранить измерения") {
                store.update { current ->
                    val old = current.check(m.at)
                    val combined = m.copy(tired = old.tired, sore = old.sore,
                        sleep = m.sleep ?: old.sleep)
                    current.copy(checks = current.checks + combined)
                }
                preview = null
                message = "Измерения добавлены"
            }
        }
        TextButton(onClick = privacy) { Text("Как используются данные") }
    }
    s.checks.lastOrNull { it.source.startsWith("Health Connect") }?.let { Panel { Heading("Последний импорт"); SummaryMeasures(it) } }
}

@Composable private fun SummaryMeasures(c: CheckIn) {
    Text(listOfNotNull(c.source, c.sleep?.let { "Сон ${it.pretty()} ч" }, c.stages.takeIf { it.isNotBlank() },
        c.steps?.let { "$it шагов" }, c.distanceKm?.let { "${it.pretty()} км" },
        c.calories?.let { "${it.roundToInt()} ккал" }, c.workouts?.let { "Тренировок · $it" },
        c.weight?.let { "${it.pretty()} кг" }, c.fat?.let { "${it.pretty()}% жира" },
        c.vo2?.let { "VO₂max ${it.pretty()}" }, c.pulse?.let { "Пульс покоя $it" }).joinToString("  ·  "))
}
