package fitness.vibe

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun Gym(s: State, store: Store, now: Long, start: () -> Unit) {
    val all = Coach.catalog + s.custom
    val plan = remember(s, now / 60_000) { Coach.plan(s, now) }
    val tasks = plan.filter { it.phase == Phase.WORK }.groupBy { it.exercise }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Sprite(listOf("energy", "calendar", "strength")[tab], 42.dp)
        Title("Тренировка")
    }
    ChipRow(listOf("Сегодня", "Мой план", "Каталог"), tab) { tab = it }
    when (tab) {
        0 -> {
            val brief = remember(s, now / 60_000) { coachBrief(s, now) }
            Readiness(s, store, now)
            Panel {
                var why by rememberSaveable { mutableStateOf(false) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Sprite(if (brief.canTrain) "star" else "rest", 40.dp)
                    Column(Modifier.weight(1f)) {
                        Tag(brief.phase)
                        Heading(brief.title)
                    }
                }
                Text(brief.message)
                TextButton(onClick = { why = !why }) { Text(if (why) "Свернуть" else "Почему так?") }
                if (why) {
                    brief.reasons.forEach { Hint("•  $it") }
                    Tag("Ближайшая цель")
                    Text(brief.goal, fontWeight = FontWeight.SemiBold)
                }
                if (tasks.isNotEmpty()) Primary("Начать тренировку", click = start)
            }
            Panel {
                if (tasks.isNotEmpty()) {
                    Heading(if (s.template.isEmpty()) "План тренера" else "Мой план")
                    val warm = plan.first().reps
                    Hint("Разминка и заминка по ${warm.toLong().clock()} · рабочих подходов ${tasks.values.sumOf { it.size }}")
                    tasks.entries.forEachIndexed { index, (e, sets) ->
                        val first = sets.first()
                        val load = when {
                            first.kg > 0 -> if (s.settings.pounds) " · ${(first.kg * 2.20462262).pretty()} фунт."
                                else " · ${first.kg.pretty()} кг"
                            e.step > 0 -> " · подбор веса"
                            else -> ""
                        }
                        GymRow(e, "${index + 1}. ${e.name}", "${sets.size} × ${first.reps} " +
                            (if (e.timed) "с" else "повт.") + load + if (e.perHand) " на руку" else "", first.note,
                            comparison = brief.comparisons[e.id])
                    }
                }
                TextButton(onClick = { tab = 1 }) { Text("Изменить состав") }
            }
        }
        1 -> Panel {
            Heading("Мои упражнения")
            Hint(if (s.template.isEmpty()) "Сейчас работает автоподбор." else "Тренер учтёт ограничения и восстановление.")
            if (s.template.isEmpty() && tasks.isNotEmpty()) {
                OutlinedButton(onClick = { store.update { it.copy(template = tasks.keys.map(Exercise::id)) } }) {
                    Text("Взять за основу план тренера")
                }
            }
            s.template.forEachIndexed { i, id -> key(id) {
                val e = all.find { it.id == id }
                val name = e?.name ?: "Упражнение недоступно"
                if (i > 0) HorizontalDivider(color = ink.copy(alpha = .10f))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (e != null) GuideThumbnail(e)
                    Column(Modifier.weight(1f)) {
                        Text("${i + 1}. $name", fontWeight = FontWeight.SemiBold)
                        Hint(if (e == null || e !in tasks) "Вне плана на сегодня" else e.gear.title)
                    }
                    if (e != null) GuideButton(e, compact = true)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    listOf(-1 to "↑", 1 to "↓", 0 to "×").forEach { (delta, icon) ->
                        val label = when (delta) { -1 -> "Выше"; 1 -> "Ниже"; else -> "Убрать" }
                        IconButton(enabled = i + delta in s.template.indices,
                            modifier = Modifier.semantics { contentDescription = "$label · $name" },
                            onClick = {
                                store.update { state ->
                                    val ids = state.template.toMutableList()
                                    val at = ids.indexOf(id)
                                    if (at >= 0 && at + delta in ids.indices) {
                                        ids.removeAt(at)
                                        if (delta != 0) ids.add(at + delta, id)
                                    }
                                    state.copy(template = ids)
                                }
                            }) { Text(icon, style = MaterialTheme.typography.titleLarge) }
                    }
                }
            } }
            Primary("Добавить из каталога", s.template.size < 8) { tab = 2 }
            TextButton(onClick = { tab = 0 }) { Text("Посмотреть занятие") }
            var clear by remember { mutableStateOf(false) }
            if (s.template.isNotEmpty()) TextButton(onClick = { clear = true }) { Text("Вернуть автоподбор") }
            if (clear) Confirm("Вернуть автоподбор?", "Состав ручного плана будет очищен. История сохранится.",
                { clear = false }) {
                store.update { it.copy(template = emptyList()) }
                clear = false
                tab = 0
            }
        }
        2 -> {
            var move by rememberSaveable { mutableIntStateOf(0) }
            var creating by rememberSaveable { mutableStateOf(false) }
            var query by rememberSaveable { mutableStateOf("") }
            var filters by remember { mutableStateOf(false) }
            val focus = LocalFocusManager.current
            val types = listOf("Все движения") + Move.entries.map { it.title }
            if (creating) CustomExercise(store) { creating = false; move = 0; query = "" }
            else {
                OutlinedTextField(query, { query = it.take(80) }, modifier = Modifier.fillMaxWidth(),
                    singleLine = true, placeholder = { Text("Упражнение или мышца") },shape = RoundedCornerShape(22.dp),
                    leadingIcon = { Icon(Icons.Default.Search,null) },
                    trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = ""; focus.clearFocus() }) {
                        Icon(Icons.Default.Close,"Очистить поиск")
                    } })
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.weight(1f)) {
                        OutlinedButton(onClick = { filters = true }, contentPadding = PaddingValues(horizontal = 12.dp)) {
                            Text(types[move],Modifier.weight(1f,fill = false))
                            Icon(Icons.Default.KeyboardArrowDown,null)
                        }
                        DropdownMenu(filters,{ filters = false },Modifier.heightIn(max = 360.dp)) {
                            types.forEachIndexed { index, title ->
                                DropdownMenuItem(text = { Text(title) }, onClick = { move = index; filters = false })
                            }
                        }
                    }
                    TextButton(onClick = { creating = true }) { Text("+ Своё упражнение") }
                }
            }
            fun String.searchable() = trim().lowercase().replace('ё','е')
            val results = all.filter { e ->
                (move == 0 || e.move.ordinal + 1 == move) &&
                    query.searchable() in "${e.name} ${e.muscle.title} ${e.gear.title}".searchable()
            }.sortedByDescending { it in s.custom }
            if (results.isEmpty()) TextButton(onClick = { move = 0; query = "" }) { Text("Ничего не найдено · Сбросить") }
            for (e in results) {
                val allowed = Coach.allowed(s.profile, e)
                val included = e.id in s.template
                val subtitle = (setOf(e.gear) + e.extra).joinToString(" + ") { it.title } +
                    when { included -> " · в плане"; !allowed -> " · недоступно"; else -> "" }
                key(e.id) { Panel {
                    GymRow(e, e.name, subtitle, e.move.title, available = allowed) {
                        OutlinedButton(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            enabled = included || (allowed && s.template.size < 8), onClick = {
                            store.update { state ->
                                val ids = state.template
                                state.copy(template = when {
                                    e.id in ids -> ids - e.id
                                    ids.size < 8 && Coach.allowed(state.profile, e) -> ids + e.id
                                    else -> ids
                                })
                            }
                        }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Text(if (included) "Убрать из плана" else "Добавить в план")
                        }
                    }
                    if (!included && allowed && s.template.size >= 8) Hint("В плане уже 8 упражнений.")
                } }
            }
        }
    }
}

@Composable
private fun GymRow(e: Exercise, title: String, subtitle: String, note: String, comparison: String? = null,
                   available: Boolean = true,
                   action: (@Composable () -> Unit)? = null) {
    var open by remember(e.id) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GuideThumbnail(e)
        Row(Modifier.weight(1f).clickable(onClickLabel = if (open) "Свернуть" else "Подробнее") {
            open = !open
        }.heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Hint(subtitle)
            }
            Text(if (open) "−" else "+", color = ink, style = MaterialTheme.typography.titleLarge)
        }
        if (action == null) GuideButton(e, compact = true)
    }
    if (open) {
        comparison?.let { Text(it, color = lagoon, fontWeight = FontWeight.SemiBold) }
        Tag(e.muscle.title + if (e.perHand) " · вес на руку" else "")
        if (note.isNotBlank()) Hint(note)
        Text(e.cue)
        if (!available) Hint("Проверь снаряды и исключения в профиле.")
    }
    if (action != null) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GuideButton(e)
            Box(Modifier.weight(1f)) { action() }
        }
    }
}

@Composable
private fun Readiness(s: State, store: Store, now: Long) {
    val check = s.check(now)
    var editing by rememberSaveable { mutableStateOf(false) }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Sprite(if (check.tired) "rest" else "heart")
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("${s.profile.minutes} мин · ${s.profile.goal.title}", fontWeight = FontWeight.Bold)
                Hint(listOfNotNull(check.sleep?.let { "Сон ${it.pretty()} ч" }, if (check.tired) "Усталость" else null,
                    check.sore.takeIf { it.isNotEmpty() }?.joinToString { it.title })
                    .joinToString(" · ").ifBlank { "Сон и самочувствие" })
            }
            TextButton(onClick = { editing = !editing }) { Text(if (editing) "Отмена" else "Изменить") }
        }
        if (editing) {
            var minutes by remember { mutableStateOf(s.profile.minutes.toString()) }
            var sleep by remember { mutableStateOf(check.sleep?.toString().orEmpty()) }
            var tired by remember { mutableStateOf(check.tired) }
            var sore by remember { mutableStateOf(check.sore) }
            Field("Минут на занятие · 15–180", minutes, true) { minutes = it }
            Field("Часов сна · необязательно", sleep, true) { sleep = it }
            ChipRow(listOf("В норме", "Есть усталость"), if (tired) 1 else 0) { tired = it == 1 }
            Hint("Если мышцы болят, отметь их")
            Many(Muscle.entries, sore, { it.title }) { sore = it }
            val mins = minutes.toIntOrNull() ?: 0
            val hours = sleep.replace(',', '.').toDoubleOrNull()
            Hint("Время сохранится в профиле. Самочувствие учитывается сутки.")
            Primary("Обновить план", mins in 15..180 && (sleep.isBlank() || hours != null && hours in 0.0..24.0)) {
                val entry = CheckIn(at = now, sleep = hours, tired = tired, sore = sore)
                store.update { it.copy(profile = it.profile.copy(minutes = mins), checks = it.checks + entry) }
                editing = false
            }
        }
    }
}

@Composable
private fun CustomExercise(store: Store, close: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var cue by rememberSaveable { mutableStateOf("") }
    var move by rememberSaveable { mutableIntStateOf(0) }
    var muscle by rememberSaveable { mutableIntStateOf(0) }
    var gear by rememberSaveable { mutableIntStateOf(0) }
    var timed by rememberSaveable { mutableIntStateOf(0) }
    var step by rememberSaveable { mutableStateOf("") }
    var exampleId by rememberSaveable { mutableStateOf<String?>(null) }
    var selecting by remember { mutableStateOf(false) }
    Panel {
        Heading("Новое упражнение")
        Field("Название", name) { name = it.take(80) }
        Field("Подсказка по технике", cue) { cue = it.take(300) }
        val example = Coach.catalog.firstOrNull { it.id == exampleId }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (example != null) GuideThumbnail(example, 48.dp)
            Box(Modifier.weight(1f)) {
                OutlinedButton(onClick = { selecting = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(example?.name ?: "Пример техники", Modifier.weight(1f))
                    Text("▾")
                }
                DropdownMenu(expanded = selecting, onDismissRequest = { selecting = false },
                    modifier = Modifier.heightIn(max = 320.dp)) {
                    DropdownMenuItem(text = { Text("Без примера") },
                        onClick = { exampleId = null; selecting = false })
                    Coach.catalog.forEach { option ->
                        DropdownMenuItem(text = { Text(option.name) },
                            onClick = { exampleId = option.id; selecting = false })
                    }
                }
            }
        }
        Hint("Движение")
        ChipRow(Move.entries.map { it.title }, move) { move = it }
        Hint("Основная зона")
        ChipRow(Muscle.entries.map { it.title }, muscle) { muscle = it }
        Hint("Снаряд")
        ChipRow(Gear.entries.map { it.title }, gear) { gear = it }
        ChipRow(listOf("Повторы", "Секунды"), timed) { timed = it }
        Field("Шаг, кг · пусто для работы без веса", step, true) { step = it }
        val kg = if (step.isBlank()) 0.0 else step.replace(',', '.').toDoubleOrNull() ?: -1.0
        Primary("Сохранить в каталоге", name.isNotBlank() && cue.isNotBlank() && kg in 0.0..100.0) {
            val e = Exercise(uid(), name.trim(), Move.entries[move], Muscle.entries[muscle], Gear.entries[gear],
                cue.trim(), step = kg, timed = timed == 1, exampleId = example?.id)
            store.update { it.copy(custom = it.custom + e) }
            close()
        }
        TextButton(onClick = close) { Text("Отмена") }
    }
}
