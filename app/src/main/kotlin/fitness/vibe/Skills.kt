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


import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.drawscope.Stroke

@Composable fun Emblem(index: Int) = Sprite(listOf("strength","energy","flex")[index % 3],44.dp)

private val branches = listOf(Coral, Mint, Violet)
private val dusk = Brush.linearGradient(listOf(Color(0xFF322443), Night, Color(0xFF10353D)))
private fun Long.stamp() = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault())
    .format(DateTimeFormatter.ofPattern("d MMM yy", java.util.Locale.forLanguageTag("ru")))

@Composable private fun NightPanel(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(dusk)
        .border(1.dp, Color.White.copy(.12f), RoundedCornerShape(26.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CompositionLocalProvider(LocalContentColor provides Color.White) { content() }
    }
}

@Composable private fun Spark(values: List<Number>, color: Color, modifier: Modifier) {
    Canvas(modifier.padding(4.dp)) {
        if (values.isEmpty()) return@Canvas
        val top = values.maxOf { it.toFloat() }.coerceAtLeast(1f)
        val width = size.width / values.size
        values.forEachIndexed { i, n ->
            val h = max(2f, size.height * n.toFloat() / top)
            val bar = min(width * .65f, 18.dp.toPx())
            drawRoundRect(if (i == values.lastIndex) color else color.copy(.48f),
                Offset(width * (i + .5f) - bar/2, size.height - h), Size(bar,h), CornerRadius(bar/3))
        }
    }
}

@Composable fun Skills(s: State, store: Store, stats: Stats, go: (String) -> Unit) {
    Title("Навыки")
    var tab by rememberSaveable { mutableIntStateOf(0) }
    ChipRow(listOf("Способности","Мастерство","Награды"),tab) { tab = it }
    when (tab) {
        0 -> {
            var chosen by rememberSaveable { mutableIntStateOf(0) }
            val perk = stats.perks[chosen]
            val skill = stats.skills.first { it.title == perk.skill }
            val confirmed = perk.id in s.confirmed
            val unlocked = perk.score >= perk.required
            val tint = branches[chosen / 3]
            NightPanel {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Tag("Дерево способностей", Mint)
                    Text("${s.confirmed.size} / ${stats.perks.size}", fontWeight = FontWeight.Bold)
                }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxWidth().height(54.dp)) {
                        val mid = size.width/2
                        branches.forEachIndexed { i, c ->
                            val x = size.width * (i + .5f) / 3
                            drawPath(Path().apply {
                                moveTo(mid, 9f)
                                cubicTo(mid,size.height*.68f,x,0f,x,size.height)
                            }, c.copy(.7f), style = Stroke(2.dp.toPx()))
                        }
                    }
                    Box(Modifier.align(Alignment.TopCenter).glass(tint = Night).padding(5.dp)) { Sprite("star", 32.dp) }
                }
                Row {
                    stats.skills.forEachIndexed { i, stat ->
                        val color = branches[i]
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Emblem(i)
                            Text(listOf("Сила","Выносл.","Гибкость")[i], fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(stat.score?.toString() ?: "—", color = color, fontSize = 20.sp, fontWeight = FontWeight.Black)
                            stats.perks.filter { it.skill == stat.title }.forEachIndexed { j, node ->
                                val id = i * 3 + j
                                val marked = node.id in s.confirmed
                                val ready = node.score >= node.required
                                val active = chosen == id
                                val fill by animateFloatAsState(((node.score - node.required + 25) / 25f).coerceIn(0f,1f),
                                    tween(if (LocalMotion.current) 420 else 0), label = "Этап")
                                Box(Modifier.width(3.dp).height(19.dp).background(Color.White.copy(.14f))) {
                                    Box(Modifier.fillMaxWidth().fillMaxHeight(fill).background(color))
                                }
                                val title = node.title + if (marked) " · подтверждено" else " · порог ${node.required}"
                                Box(Modifier.size(58.dp).semantics { contentDescription = title; selected = active }
                                    .drawBehind {
                                        if (active) drawCircle(Brush.radialGradient(listOf(color.copy(.52f),Color.Transparent),
                                            radius = size.width), radius = size.width)
                                    }.clip(CircleShape).background(if (active) color.copy(.18f) else Night)
                                    .border(if (active) 2.dp else 1.dp, if (active || ready || marked) color else Color.White.copy(.24f), CircleShape)
                                    .clickable { chosen = id }, contentAlignment = Alignment.Center) {
                                    Box(Modifier.alpha(if (active || marked || ready) 1f else .51f)) {
                                        Sprite(listOf("bag","shield","strength","shoe","energy","medal","flex","star","heart")[id], 38.dp)
                                    }
                                    if (marked || !ready) Box(Modifier.align(Alignment.BottomEnd).padding(4.dp).background(Night,CircleShape)) {
                                        Sprite(if (marked) "medal" else "lock",18.dp)
                                    }
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(color = Color.White.copy(.15f))
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text(perk.title, Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("${skill.score ?: "—"} / ${perk.required}", color = tint)
                }
                Meter(perk.score.toFloat()/perk.required, tint, Color.White.copy(.14f))
                Text(when {
                    confirmed -> "Подтверждено в жизни"
                    unlocked -> "Замечаешь, что это уже легче в обычной жизни?"
                    skill.score == null -> "${skill.title} · нужен замер"
                    else -> "${skill.title} · ещё ${perk.required - perk.score} балл."
                }, color = Color.White.copy(.82f), fontSize = 14.sp)
                if (unlocked || confirmed) Primary(if (confirmed) "Снять отметку" else "Подтвердить") {
                    store.update { it.copy(confirmed = if (confirmed) it.confirmed - perk.id else it.confirmed + perk.id) }
                }
            }
            Primary("Внести измерения") { go("Измерения") }
            var detail by rememberSaveable { mutableStateOf(false) }
            TextButton(onClick = { detail = !detail }) { Text(if (detail) "Свернуть" else "Как считается") }
            if (detail) Panel {
                stats.skills.forEach { Heading(it.title); Hint(it.detail) }
                Hint("Способности — предположения. Подтверждай только уже знакомый бытовой опыт.")
            }
        }
        1 -> {
            var move by rememberSaveable { mutableStateOf(stats.mastery.maxBy { it.value }.key) }
            val days = remember(s.history, move) { Atlas.practice(s, move) }
            val score = stats.mastery.getValue(move)
            NightPanel {
                Tag(Progress.masteryTitle(score), Mint)
                Heading(move.title)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("$score", fontSize = 42.sp, fontWeight = FontWeight.Black)
                    Spark(days.takeLast(16), Mint, Modifier.weight(1f).height(60.dp))
                }
                Meter(score/100f, Mint, Color.White.copy(.12f))
                Text("Дней с хорошей техникой · ${days.size}", fontSize = 14.sp)
            }
            Panel {
                stats.mastery.entries.sortedByDescending { it.value }.forEach { (m,n) ->
                    Row(Modifier.fillMaxWidth().clickable { move = m }.heightIn(min = 46.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Sprite(when(m) { Move.CARDIO -> "shoe"; Move.MOBILITY -> "flex"; else -> "strength" },28.dp)
                        Column(Modifier.weight(1f)) {
                            Text(m.title, fontWeight = if (m == move) FontWeight.Bold else FontWeight.Normal)
                            Meter(n/100f, if (m == move) Coral else lagoon)
                        }
                        Text("$n")
                    }
                }
            }
        }
        else -> Awards(s,stats)
    }
}

@Composable fun Awards(s: State, st: Stats) {
    val stamps = remember(s.history) { Atlas.firstAwards(s) }
    val levels = remember(s.history) { s.history.sortedBy { it.ended }.filter { it.levelAfter != null } }
    var inspected by rememberSaveable { mutableIntStateOf(0) }
    NightPanel {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Heading("Достижения")
            Tag("${st.badges.count { it.unlocked }} / ${st.badges.size}", Mint)
        }
        val icons = listOf("shoe","medal","star","energy","xp","trophy")
        st.badges.indices.chunked(3).forEach { chunk ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                for (i in chunk) {
                    val b = st.badges[i]
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                        .background(Brush.verticalGradient(listOf(branches[i%3].copy(if (inspected == i) .26f else .07f), Color.Transparent)))
                        .border(1.dp, if (i == inspected) branches[i%3] else Color.Transparent, RoundedCornerShape(18.dp))
                        .clickable { inspected = i }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box {
                            Box(Modifier.alpha(if (b.unlocked) 1f else .38f)) { Sprite(icons[i % icons.size], 52.dp) }
                            if (!b.unlocked) Box(Modifier.align(Alignment.BottomEnd)) { Sprite("lock",22.dp) }
                        }
                        Text(b.title, fontSize = 12.sp, lineHeight = 15.sp, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        val badge = st.badges[inspected]
        Text(badge.detail, fontWeight = FontWeight.Bold)
        Tag(stamps[badge.title]?.stamp() ?: if (badge.unlocked) "Открыто" else "Впереди", Mint)
    }
    Records(s)
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Sprite("xp",44.dp)
            Column(Modifier.weight(1f)) {
                Heading("Уровень ${st.level}")
                Hint("Пик ${st.peak} · ${st.xp} XP")
            }
            Spark(levels.takeLast(20).mapNotNull { it.levelAfter }, lagoon, Modifier.width(110.dp).height(50.dp))
        }
        Meter(st.within.toFloat()/st.need)
        var show by rememberSaveable { mutableStateOf(false) }
        if (levels.isNotEmpty()) TextButton(onClick = { show = !show }) { Text("История уровней") }
        if (show) {
            var previous = s.profile.startLevel
            levels.mapNotNull { session ->
                val next = session.levelAfter ?: return@mapNotNull null
                val label = if (next != previous) "${session.ended.stamp()}     $previous → $next" else null
                previous = next
                label
            }.asReversed().forEach { Text(it) }
        }
    }
    val effects = s.effects.filter { it.action == "done" }
    if (effects.isNotEmpty()) Panel {
        Heading("История эффектов")
        effects.takeLast(20).reversed().forEach {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Sprite(it.id,28.dp)
                Text(mapOf("rest" to "Отдых","meal" to "Питание","water" to "Вода")[it.id] ?: "Эффект", Modifier.weight(1f))
                Hint(it.at.stamp())
            }
        }
    }
}

@Composable internal fun Records(s: State, sessionIds: Set<String>? = null) {
    val best = remember(s.history, sessionIds) {
        val logIds = sessionIds?.let { ids -> s.history.filter { it.id in ids }.flatMap { it.work }.map { it.id }.toSet() }
        Atlas.records(s).filter { logIds == null || it.log.id in logIds }
    }
    if (best.isEmpty()) return
    var index by rememberSaveable(best.size) { mutableIntStateOf(0) }
    val entry = best[index.coerceIn(best.indices)]
    val log = entry.log
    fun Log.value() = if (entry.weighted) kg * (if (s.settings.pounds) 2.20462262 else 1.0) else reps.toDouble()
    val unit = if (entry.weighted) (if (s.settings.pounds) "фунт." else "кг") else if (log.exercise.timed) "с" else "повт."
    NightPanel {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Sprite("trophy",42.dp)
            Text("Личные рекорды", Modifier.weight(1f), fontWeight = FontWeight.Bold)
            if (best.size > 1) {
                TextButton(onClick = { index = (index + 1) % best.size }) { Text("${index + 1}/${best.size} ›",color = Mint) }
            }
        }
        Text(log.exercise.name, fontWeight = FontWeight.SemiBold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${log.value().pretty()} $unit", fontSize = 26.sp, fontWeight = FontWeight.Black)
            Spark(entry.curve.takeLast(12).map { it.value() }, Coral, Modifier.weight(1f).height(48.dp))
        }
        val delta = entry.previous?.let { log.value() - it.value() }
        Tag(log.at.stamp() + (if (log.exercise.perHand) " · на руку" else "") +
            (if (delta != null && delta > 0) " · +${delta.pretty()} $unit" else ""), Mint)
    }
}

@Composable fun Measures(s: State, store: Store, back: () -> Unit) {
    Title("Измерения")
    val labels = listOf("Вес, кг","Жир, %","VO₂max, мл/кг/мин","Пульс покоя, уд/мин","Время на 1 км, с","Сон, ч")
    val limits = listOf(20.0..500.0,0.0..100.0,1.0..120.0,20.0..250.0,60.0..7200.0,0.0..24.0)
    val fields = remember { mutableStateListOf("","","","","","") }
    val mobility = remember { mutableStateMapOf<Muscle,Int>() }
    Panel {
        Heading("Заполните известное")
        labels.forEachIndexed { i,l -> Field(l,fields[i],true) { fields[i] = it } }
    }
    val tests = Progress.mobilityTests(s.profile)
    if (tests.isNotEmpty()) Panel {
        Heading("Подвижность")
        Hint("Оцените привычные движения. Пропустите сомнительные или неприятные пробы. Не преодолевайте боль.")
        tests.forEach { (key,label) ->
            Text(label)
            ChipRow(listOf("Ограничено","Частично","Свободно"),mobility[key] ?: -1) {
                if (mobility[key] == it) mobility.remove(key) else mobility[key] = it
            }
        }
    }
    val v = fields.map { it.toDoubleOrNull() }
    val invalid = fields.indices.firstOrNull { fields[it].isNotEmpty() && (v[it] ?: -1.0) !in limits[it] }
    if (invalid != null) Hint("Проверьте поле «${labels[invalid]}»")
    Primary("Записать",invalid == null && (mobility.isNotEmpty() || v.any { it != null })) {
        val ratings = mobility.toMap()
        store.update {
            val now = System.currentTimeMillis()
            val old = it.check(now)
            it.copy(checks = it.checks + CheckIn(now,sleep = v[5] ?: old.sleep,tired = old.tired,sore = old.sore,
                vo2 = v[2],pulse = v[3]?.roundToInt(),mobility = ratings,weight = v[0],fat = v[1],cardioSeconds = v[4]?.roundToInt()))
        }
        back()
    }
}

@Composable fun Body(s: State, now: Long) {
    Title("Восстановление")
    val palette = listOf(Color(0xFF9893AF),Mint,Color(0xFFFFCF5B),Coral)
    val zones = remember(s, now/60000) { Muscle.entries.associateWith { Coach.recovery(s,it,now) } }
    var selected by rememberSaveable { mutableStateOf(zones.maxBy { it.value.first }.key) }
    val trail = remember(selected, s, now/60000) { Atlas.trail(s, selected, now) }
    val status = zones.getValue(selected)
    val color = palette[status.first]
    NightPanel {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (rear in listOf(false,true)) {
                Column(Modifier.weight(1f),horizontalAlignment = Alignment.CenterHorizontally) {
                    Figure(Modifier.fillMaxWidth().aspectRatio(.53f), rear, selected,
                        { palette[zones.getValue(it).first] }) { selected = it }
                    Text(if (rear) "Сзади" else "Спереди", fontWeight = FontWeight.Medium, fontSize = 13.sp)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Heading(selected.title)
            Box(Modifier.size(13.dp).clip(CircleShape).background(color))
        }
        Text(status.second, color = color, fontSize = 15.sp)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(5.dp)) {
            trail.days.forEach { (at,n) ->
                Column(Modifier.weight(1f),horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(palette[n]))
                    Text(at.stamp().substringBefore(' '), fontSize = 12.sp)
                }
            }
        }
        val legend = listOf("Нет данных", "Вероятно готово", "Восстановление", "Недавняя нагрузка")
        for (pair in legend.indices.chunked(2)) Row(Modifier.fillMaxWidth()) {
            for (i in pair) Text("●  ${legend[i]}", Modifier.weight(1f), color = palette[i], fontSize = 12.sp)
        }
    }
    ChipRow(Muscle.entries.map { it.title },selected.ordinal) { selected = Muscle.entries[it] }
    if (trail.last.isNotEmpty()) Panel {
        Tag("Последняя нагрузка · " + trail.last.maxOf { it.at }.stamp())
        trail.last.groupBy { it.exercise.id }.values.forEach { logs ->
            val e = logs.first().exercise
            Text(e.name, fontWeight = FontWeight.Bold)
            Hint(logs.joinToString("   ·   ") { log ->
                val mass = when {
                    log.kg <= 0 -> ""
                    s.settings.pounds -> "${(log.kg*2.20462262).pretty()} фунт. × "
                    else -> "${log.kg.pretty()} кг × "
                }
                mass + log.reps + if (e.timed) " с" else " повт."
            })
        }
        if (trail.sets.size > 1) {
            Tag("Подходы за занятие · ${trail.sets.first()} → ${trail.sets.last()}")
            Spark(trail.sets, lagoon, Modifier.fillMaxWidth().height(56.dp))
        }
    }
    Hint("Оценка примерная. При боли прекрати нагрузку.")
}

// Mirrored cubic contours in anatomical coordinates. The same geometry drives touch selection.
private data class Contour(val muscle: Muscle?, val path: Path, val hit: android.graphics.Region)
private fun anatomy(rear: Boolean): List<Contour> = buildList {
    fun part(m: Muscle?, data: String) {
        val path = androidx.compose.ui.graphics.vector.PathParser().parsePathString(data).toPath()
        val hit = android.graphics.Region().apply {
            setPath(path.asAndroidPath(), android.graphics.Region(-1,0,51,201))
        }
        add(Contour(m,path,hit))
    }
    part(null,"M0 4 C8 4 9 10 8 15 Q10 15 8 20 L7 21 Q6 27 0 28 Z")
    part(null,"M0 28 Q4 27 6 24 Q5 32 12 33 L0 38 Z")
    part(null,"M37 94 Q34 99 35 104 Q36 105 38 101 L41 110 Q44 114 44 108 L43 96 Z")
    part(null,"M8 182 L14 181 Q14 188 20 192 Q23 196 17 196 L8 195 Q6 193 8 182 Z")
    part(Muscle.SHOULDERS,"M14 34 C24 31 30 37 31 48 L29 53 C27 48 24 48 20 44 Q18 37 14 34 Z")
    part(Muscle.ARMS, if (rear)
        "M21 45 Q31 48 32 58 L34 69 Q30 71 29 66 Q27 62 26 65 Q22 60 21 45 Z"
        else "M21 45 C23 51 30 48 31 58 L32 68 Q21 63 21 45 Z")
    part(Muscle.ARMS,"M26 64 Q31 69 34 66 L35 71 L29 74 Z")
    part(Muscle.FOREARMS,"M29 74 Q33 69 36 70 C40 73 40 85 43 96 L38 95 Q33 78 29 74 Z")
    part(Muscle.FOREARMS,"M28 75 L31 77 Q34 82 37 94 C33 90 30 81 28 75 Z")
    if (rear) {
        part(Muscle.BACK,"M0 27 Q6 30 17 35 Q7 40 0 57 Z")
        part(Muscle.BACK,"M17 36 Q23 44 20 52 Q12 54 3 51 Q7 41 17 36 Z")
        part(Muscle.BACK,"M20 53 Q19 68 14 72 L16 83 Q6 80 1 61 L3 52 Q12 55 20 53 Z")
        part(Muscle.BACK,"M0 61 C4 76 9 82 16 84 L13 88 Q5 86 0 93 Z")
        part(Muscle.GLUTES,"M1 93 Q6 86 16 87 C21 93 23 105 14 107 Q4 107 1 102 Z")
        part(Muscle.LEGS,"M2 104 Q10 111 19 106 C22 117 17 131 15 142 Q12 131 8 139 C5 127 4 112 2 104 Z")
        part(Muscle.LEGS,"M7 145 Q10 139 12 148 Q14 138 17 148 Q21 158 14 168 Q12 161 11 168 Q6 162 7 145 Z")
    } else {
        part(Muscle.CHEST,"M0 38 Q12 31 17 38 L21 48 Q18 57 3 54 Q0 53 0 50 Z")
        part(Muscle.CORE,"M11 55 Q18 55 20 50 C19 68 12 67 17 84 L8 92 Q9 73 11 55 Z")
        for (y in listOf(56,65,74)) {
            val x = if (y == 56) 10 else 9
            part(Muscle.CORE,"M0 $y Q5 ${y-1} $x $y L${x-1} ${y+7} Q3 ${y+9} 0 ${y+7} Z")
        }
        part(Muscle.CORE,"M0 83 Q5 84 8 82 L7 93 L0 100 Z")
        part(Muscle.LEGS,"M1 101 L16 85 C24 98 21 123 16 138 L9 134 Q5 119 1 101 Z")
        part(Muscle.LEGS,"M3 107 L10 132 Q5 127 5 117 Z")
        part(Muscle.LEGS,"M8 142 C8 150 3 154 9 168 C14 159 14 151 16 143 Z")
        part(Muscle.LEGS,"M17 144 C22 155 17 160 14 173 L11 166 Z")
    }
    part(null,"M8 137 Q11 133 16 138 Q18 145 12 146 Q8 145 8 137 Z")
    part(Muscle.LEGS,"M8 164 Q11 169 16 165 L14 182 L8 182 Z")
}

@Composable private fun Figure(modifier: Modifier, rear: Boolean, selected: Muscle?, paint: (Muscle)->Color, choose: (Muscle)->Unit) {
    val paths = remember(rear) { anatomy(rear) }
    Canvas(modifier.semantics { contentDescription = if (rear) "Мышцы сзади" else "Мышцы спереди" }
        .pointerInput(rear) {
            detectTapGestures { point ->
                val x = (abs(point.x / size.width - .5f) * 100).roundToInt()
                val y = (point.y / size.height * 200).roundToInt()
                paths.lastOrNull { it.hit.contains(x,y) }?.muscle?.let(choose)
            }
        }) {
        drawCircle(Brush.radialGradient(listOf(Violet.copy(.2f),Color.Transparent),radius = size.width),size.width)
        translate(size.width / 2,0f) {
            scale(size.width/100f,size.height/200f,Offset.Zero) {
                for (k in listOf(-1f,1f)) scale(k,1f,Offset.Zero) {
                    paths.forEach { (m,path,_) ->
                        val c = m?.let(paint) ?: Color(0xFF9B95B2)
                        val bounds = path.getBounds()
                        val active = m != null && selected == m
                        if (active) drawPath(path, c.copy(.25f),style = Stroke(4f))
                        drawPath(path, Brush.linearGradient(listOf(lerp(c,Color.White,.42f), c,
                            lerp(c,Night,.42f)), bounds.topLeft, bounds.bottomRight))
                        if (m != null) drawPath(path, if (active) Color.White else Night.copy(.55f),
                            style = Stroke(if (active) .77f else .38f))
                    }
                    val lines = if (rear) listOf("M5 108 Q15 116 10 136","M15 108 Q14 127 16 131",
                        "M2 61 Q8 60 18 54") else listOf("M4 104 Q12 117 11 132","M16 93 Q20 122 13 134",
                        "M2 41 Q12 36 19 46","M13 60 L17 57 M12 66 L16 63 M11 73 L15 70")
                    for (data in lines) drawPath(androidx.compose.ui.graphics.vector.PathParser().parsePathString(data).toPath(),
                        Night.copy(.4f), style = Stroke(.65f))
                }
            }
        }
    }
}

@Composable fun Technique(e: Exercise) {
    Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Figure(Modifier.width(76.dp).height(133.dp),e.muscle in listOf(Muscle.BACK,Muscle.GLUTES),e.muscle,
            { if (it == e.muscle) Coral else Color(0xFF5C5672) }) {}
        Column {
            Tag(e.move.title)
            Text(e.muscle.title,fontWeight = FontWeight.Bold)
            Hint(e.gear.title + if (e.perHand) " · вес на руку" else "")
        }
    }
}
