package fitness.vibe

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProfileEditor(s: State, store: Store, home: () -> Unit, data: () -> Unit) {
    val first = s.profile.name.isBlank()
    var p by remember { mutableStateOf(s.profile) }
    var page by remember { mutableIntStateOf(0) }
    var age by remember { mutableStateOf(p.age.toString()) }
    var height by remember { mutableStateOf(p.height.toString()) }
    var weight by remember { mutableStateOf(p.weight.pretty()) }
    var fat by remember { mutableStateOf(p.fat?.pretty().orEmpty()) }
    var months by remember { mutableStateOf(p.experienceMonths.toString()) }
    var minutes by remember { mutableStateOf(p.minutes.toString()) }
    var mode by remember { mutableIntStateOf(0) }
    var level by remember { mutableStateOf("0") }
    var recent by remember { mutableIntStateOf(0) }
    var usual by remember { mutableIntStateOf(3) }
    var weights by remember { mutableStateOf("") }
    var steps by remember { mutableStateOf(p.steps.mapValues { it.value.pretty() }) }
    val focus = LocalFocusManager.current
    val top = remember { BringIntoViewRequester() }
    LaunchedEffect(page) { focus.clearFocus(); top.bringIntoView() }
    BackHandler(enabled = page > 0) { page-- }
    Box(Modifier.fillMaxWidth().bringIntoViewRequester(top).clip(RoundedCornerShape(26.dp))) {
        if (first) {
            Vista(0,Modifier.fillMaxWidth().height(145.dp))
            Box(Modifier.matchParentSize().background(androidx.compose.ui.graphics.Brush.horizontalGradient(
                listOf(Night.copy(.88f),Color.Transparent))))
            HeroSprite(Modifier.align(Alignment.BottomEnd).padding(end = 10.dp).size(109.dp, 139.dp),
                female = p.male == false, celebrate = page == 3)
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth(.65f).padding(18.dp)) {
                SunsetMark(36.dp)
                Text("Vibe Fitness", fontWeight = FontWeight.Black, fontSize = 26.sp, color = Color.White)
                Text("Шаг ${page + 1} из 4", color = Color.White)
            }
        } else Title("Профиль · ${page + 1}/4")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(4) { i -> Box(Modifier.weight(1f)) { Meter(if (i <= page) 1f else 0f) } }
    }
    val exercises = Coach.catalog + s.custom
    val estimate = Progress.recommendLevel(months.toIntOrNull() ?: 0, usual, listOf(7, 30, 90)[recent])
    val start = when (mode) { 1 -> estimate; 2 -> level.toIntOrNull() ?: -1; else -> 0 }
    val increments = exercises.filter { it.step > 0 && it.gear in p.gear }.distinctBy { it.gear }
    val valid = when (page) {
        0 -> p.name.isNotBlank() && (age.toIntOrNull() ?: 0) in 18..120 && (height.toIntOrNull() ?: 0) in 80..260 &&
            (weight.toDoubleOrNull() ?: 0.0) in 20.0..500.0 &&
            (fat.isBlank() || (fat.toDoubleOrNull() ?: -1.0) in 0.0..100.0)
        1 -> (months.toIntOrNull() ?: -1) in 0..1200 && (minutes.toIntOrNull() ?: 0) in 15..180 && start in 0..100
        2 -> p.gear.isNotEmpty() && increments.all { e ->
            val v = steps[e.gear].orEmpty()
            v.isBlank() || (v.toDoubleOrNull() ?: 0.0) in 0.01..100.0
        }
        else -> true
    }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Sprite(listOf("star", "calendar", "strength", "shield")[page])
            Heading(listOf(if (first) "Создай персонажа" else "О тебе", "Цель и ритм", "Что есть в зале", "Ограничения")[page])
        }
        when (page) {
            0 -> {
                Field("Имя персонажа", p.name) { p = p.copy(name = it.take(35)) }
                Hint("Пол")
                ChipRow(listOf("Не указан", "Мужской", "Женский"), listOf(null, true, false).indexOf(p.male)) {
                    p = p.copy(male = listOf(null, true, false)[it])
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) { Field("Возраст 18+", age, true) { age = it } }
                    Box(Modifier.weight(1f)) { Field("Рост, см", height, true) { height = it } }
                    Box(Modifier.weight(1f)) { Field("Вес, кг", weight, true) { weight = it } }
                }
                var extra by remember { mutableStateOf(fat.isNotEmpty()) }
                if (extra) Field("Жир, % · необязательно", fat, true) { fat = it }
                else TextButton(onClick = { extra = true }) { Text("+ Процент жира") }
                Hint("Данные остаются на твоих устройствах.")
            }
            1 -> {
                ChipRow(Goal.entries.map { it.title }, p.goal.ordinal) { p = p.copy(goal = Goal.entries[it]) }
                Hint("Занятий в неделю")
                ChipRow((1..7).map { it.toString() }, p.days - 1) { p = p.copy(days = it + 1) }
                Field("Минут на тренировку · 15–180", minutes, true) { minutes = it }
                Field("Опыт занятий в месяцах", months, true) { months = it }
                if (first) {
                    Heading("Стартовый уровень")
                    ChipRow(listOf("С нуля", "Анкета", "Указать"), mode) { mode = it }
                    if (mode == 1) {
                        Hint("Сколько раз в неделю ты занимался раньше?")
                        ChipRow(listOf("0", "1", "2", "3+"), usual) { usual = it }
                        Hint("Когда была последняя тренировка?")
                        ChipRow(listOf("До 2 недель", "До 2 месяцев", "Давно"), recent) { recent = it }
                        Field("Знакомые рабочие веса · по желанию", weights) { weights = it }
                        Hint("Для оценки используем стаж, частоту и перерыв. Запись о весах только для сверки и не сохраняется.")
                    }
                    if (mode == 2) Field("Уровень от 0 до 100", level, true) { level = it }
                    if (start in 0..100) {
                        Tag("$start · ${Progress.title(start)}")
                        Hint(listOf("Знакомство с залом", "Осваиваешь базовую технику", "Тренируешься регулярно",
                            "Прошёл несколько циклов", "Уверенно выполняешь знакомые движения",
                            "Оцениваешь запас повторов", "Самостоятельно регулируешь нагрузку",
                            "Освоил разные программы", "Долго поддерживаешь форму",
                            "Строго следишь за техникой", "Верхняя точка игрового пути")[start / 10])
                    }
                    Hint("Уровень фиксируется. Вес подберём за первую неделю.")
                }
            }
            2 -> {
                Many(Gear.entries, p.gear, { it.title }) { gear ->
                    p = p.copy(gear = gear, preferred = p.preferred?.takeIf { it in gear })
                }
                Hint("Предпочтение")
                val options = listOf(null) + Gear.entries.filter { it in p.gear && it != Gear.BENCH }
                ChipRow(options.map { it?.title ?: "Смешанный" }, options.indexOf(p.preferred)) {
                    p = p.copy(preferred = options[it])
                }
                var tuning by remember { mutableStateOf(false) }
                Toggle("Настроить шаг веса", tuning) { tuning = it }
                if (tuning) for (e in increments) {
                    Field("${e.gear.title} · шаг в кг", steps[e.gear].orEmpty(), true) {
                        steps = steps + (e.gear to it)
                    }
                }
                if (!valid) Hint("Выбери снаряды. Шаг веса оставь пустым или укажи от 0,01 до 100 кг.")
            }
            3 -> {
                Hint("Необязательно. При ограничениях тренер снизит объём.")
                Many(Limit.entries, p.limits, { it.title }) { p = p.copy(limits = it) }
                if (p.limits.any { it in listOf(Limit.HEART, Limit.BREATH, Limit.INJURY) })
                    Text("До начала тренировок проконсультируйся со специалистом.", color = accent)
                val suggested = Coach.suggestions(p.limits) - p.banned
                if (suggested.isNotEmpty()) {
                    Hint("Можно исключить движения · " + suggested.joinToString { it.title })
                    OutlinedButton(onClick = { p = p.copy(banned = p.banned + suggested) }) { Text("Применить исключения") }
                }
                Hint("Автоматические рекомендации носят общий характер. Для более точной адаптации программы рекомендуется индивидуально настроить ограничения с учётом рекомендаций врача.")
                var detail by remember { mutableStateOf(false) }
                Toggle("Настроить индивидуально", detail) { detail = it }
                if (detail) {
                    Hint("Исключить типы движений")
                    Many(Move.entries, p.banned, { it.title }) { p = p.copy(banned = it) }
                    val ids = exercises.associate { it.id to it.name }
                    Hint("Исключить упражнения")
                    Many(ids.keys.toList(), p.blocked, { ids.getValue(it) }) { p = p.copy(blocked = it) }
                    Hint("Любимые упражнения")
                    Many(exercises.filter { Coach.allowed(p, it) }.map { it.id }, p.favorites, { ids.getValue(it) }) {
                        p = p.copy(favorites = it)
                    }
                }
                if (exercises.none { Coach.allowed(p, it) }) Hint("Доступных упражнений не осталось. Можно вести дневник.")
            }
        }
    }
    Primary(if (page < 3) "Далее" else if (first) "Создать персонажа" else "Сохранить", valid) {
        if (page < 3) page++ else {
            val profile = p.copy(name = p.name.trim(), age = age.toInt(), height = height.toInt(),
                weight = weight.toDouble(), fat = fat.toDoubleOrNull(), experienceMonths = months.toInt(),
                minutes = minutes.toInt(), startLevel = if (first) start else p.startLevel,
                created = if (first) System.currentTimeMillis() else p.created,
                steps = steps.mapNotNull { (gear, v) -> v.toDoubleOrNull()?.let { gear to it } }.toMap())
            store.update { it.copy(profile = profile, epoch = if (first) uid() else it.epoch) }
            home()
        }
    }
    if (page > 0) TextButton(onClick = { page-- }) { Text("Предыдущий шаг") }
    else if (first) TextButton(onClick = data) { Text("Восстановить копию") }
}
