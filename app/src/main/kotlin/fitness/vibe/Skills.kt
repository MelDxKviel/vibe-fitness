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

@Composable fun Emblem(index: Int) {
    val c = listOf(Coral,Mint,Violet)[index%3]
    Canvas(Modifier.size(35.dp).clip(CircleShape).background(Night)) {
        scale(size.width/36f,size.height/36f,Offset.Zero) {
            fun line(x: Int,y: Int,u: Int,v: Int, w: Float = 2.4f) =
                drawLine(c,Offset(x.toFloat(),y.toFloat()),Offset(u.toFloat(),v.toFloat()),w,StrokeCap.Round)
            when (index%3) {
                0 -> rotate(-32f,Offset(18f,18f)) {
                    line(6,18,30,18); line(10,12,10,24,4f); line(26,12,26,24,4f)
                }
                1 -> { line(6,19,12,19);line(12,19,16,10);line(16,10,20,26);line(20,26,24,16);line(24,16,29,16) }
                else -> {
                    drawCircle(c,3f,Offset(18f,10f));line(8,13,16,17);line(16,17,28,12)
                    line(16,17,19,22);line(19,22,10,27);line(19,22,27,27)
                }
            }
        }
    }
}

@Composable fun Skills(s: State, store: Store, stats: Stats, go: (String) -> Unit) {
    Title("Навыки")
    var tab by rememberSaveable { mutableIntStateOf(0) }
    ChipRow(listOf("Способности","Мастерство","Награды"),tab) { tab = it }
    when (tab) {
        0 -> {
            Primary("Внести измерения") { go("Измерения") }
            Hint("Возможности предположительные. Подтверждайте только то, что уже заметили в обычной жизни.")
            stats.skills.forEachIndexed { index, skill -> Panel {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Emblem(index); Heading(skill.title + "   " + (skill.score ?: "—"))
                }
                Hint(skill.detail)
                val color = listOf(Coral, Mint, Violet)[index]
                Meter((skill.score ?: 0)/100f,color)
                stats.perks.filter { it.skill == skill.title }.forEach { perk ->
                    val open = perk.score >= perk.required
                    val confirmed = perk.id in s.confirmed
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(if (open || confirmed) color else ink.copy(.08f)),
                            contentAlignment = Alignment.Center) {
                            Icon(if (confirmed) Icons.Default.Check else if (open) Icons.Default.Star else Icons.Default.Lock,
                                null,tint = if (open || confirmed) Night else ink)
                        }
                        Column {
                            Text(perk.title,fontWeight = FontWeight.Bold)
                            Hint(when {
                                confirmed -> "Подтверждено в жизни"
                                open -> "Возможно, уже стало легче"
                                else -> "Порог ${perk.required} · ещё ${perk.required - perk.score}"
                            })
                            if (open || confirmed) TextButton(onClick = {
                                store.update { it.copy(confirmed = if (confirmed) it.confirmed - perk.id else it.confirmed + perk.id) }
                            }) { Text(if (confirmed) "Снять отметку" else "Подтвердить") }
                        }
                    }
                }
            } }
        }
        1 -> Panel {
            Heading("Опыт движений")
            Hint("Засчитываются разные дни с качественной техникой. Знакомое движение помогает при замене, но рабочий вес определяется заново.")
            stats.mastery.forEach { (move,n) ->
                Text("${move.title}  ·  $n")
                Meter(n / 100f)
                Hint(Progress.masteryTitle(n))
            }
        }
        else -> Awards(s,stats)
    }
}
@Composable fun Awards(s: State, st: Stats) {
    Heading("Достижения  ${st.badges.count { it.unlocked }}/${st.badges.size}")
    st.badges.forEachIndexed { i,b -> Panel {
        Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (b.unlocked) Emblem(i) else Icon(Icons.Default.Lock,null)
            Column { Text(b.title,fontWeight = FontWeight.Bold); Hint(b.detail) }
        }
    } }
    Panel {
        Heading("Лучший уровень · ${st.peak}")
        Text("Активный опыт  ·  ${st.xp} XP")
        Hint("Следующая ступень · ${if (st.level == 100) "максимум" else "${st.need - st.within} XP"}")
        s.history.sortedByDescending { it.ended }.take(12).forEach {
            Text("${Instant.ofEpochMilli(it.ended).atZone(ZoneId.systemDefault()).toLocalDate()}   +${it.earnedXp} XP")
        }
    }
    if (s.effects.isNotEmpty()) Panel {
        Heading("История эффектов")
        s.effects.filter { it.action == "done" }.takeLast(20).reversed().forEach {
            val label = mapOf("rest" to "Отдых","meal" to "Белковая поддержка","water" to "Вода")[it.id] ?: "Эффект"
            Hint("${Instant.ofEpochMilli(it.at).atZone(ZoneId.systemDefault()).toLocalDate()}  ·  $label")
        }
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
    val palette = listOf(Color(0xFF827F99),Mint,Color(0xFFFFCF5B),Coral)
    val zones = Muscle.entries.associateWith { Coach.recovery(s,it,now) }
    var selected by remember { mutableStateOf(Muscle.CHEST) }
    Panel {
        Hint("Выберите мышечную группу на схеме или в списке.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (rear in listOf(false,true)) {
                Column(Modifier.weight(1f),horizontalAlignment = Alignment.CenterHorizontally) {
                    Figure(Modifier.fillMaxWidth().aspectRatio(.53f),rear,selected,{ palette[zones.getValue(it).first] }) { selected = it }
                    Hint(if (rear) "Сзади" else "Спереди")
                }
            }
        }
        ChipRow(Muscle.entries.map { it.title },selected.ordinal) { selected = Muscle.entries[it] }
        Heading(selected.title)
        Text(zones.getValue(selected).second)
        listOf("Нет данных","Вероятно восстановлено","Восстановление продолжается","Недавняя нагрузка").forEachIndexed { i,label ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(13.dp).clip(CircleShape).background(palette[i]))
                Spacer(Modifier.width(10.dp));Hint(label)
            }
        }
    }
    Hint("Сроки ориентировочные. При боли, усталости или ограничениях ориентируйтесь на самочувствие и рекомендации специалиста.")
}

@Composable private fun Figure(modifier: Modifier, rear: Boolean, selected: Muscle?, paint: (Muscle)->Color, choose: (Muscle)->Unit) {
    val trunk = if (rear) Muscle.BACK else Muscle.CHEST
    val paths = remember(rear) {
        listOf(
            trunk to listOf(1,32,8,28,20,33,22,47,14,54,1,51),
            Muscle.SHOULDERS to listOf(18,30,25,31,31,36,32,44,24,46,22,37),
            Muscle.ARMS to listOf(24,48,32,46,35,65,28,68,24,59),
            Muscle.FOREARMS to listOf(28,70,36,67,39,73,43,94,37,96,31,83),
            (if (rear) Muscle.BACK else Muscle.CORE) to listOf(1,54,14,56,20,51,16,72,17,79,1,87),
            (if (rear) Muscle.GLUTES else Muscle.CORE) to listOf(1,89,17,81,20,98,11,101,2,99),
            Muscle.LEGS to listOf(2,102,12,103,20,100,21,111,17,133,8,133,5,121),
            Muscle.LEGS to listOf(8,136,17,136,19,147,15,168,10,168,7,150)
        ).map { (m,points) ->
            val p = Path().apply {
                moveTo(points[0].toFloat(),points[1].toFloat())
                for (i in 2 until points.size step 2) lineTo(points[i].toFloat(),points[i+1].toFloat())
                close()
            }
            m to p
        }
    }
    Canvas(modifier.clip(RoundedCornerShape(22.dp)).background(Night).pointerInput(rear) {
        detectTapGestures { point ->
            val x = abs(point.x / size.width - .5f) * 100
            val y = point.y / size.height * 185
            choose(when {
                y >= 102 -> Muscle.LEGS
                x >= 27 && y > 67 -> Muscle.FOREARMS
                x >= 23 && y >= 45 -> Muscle.ARMS
                x >= 19 && y < 46 -> Muscle.SHOULDERS
                y >= 80 && rear -> Muscle.GLUTES
                y >= 52 && !rear -> Muscle.CORE
                else -> trunk
            })
        }
    }) {
        translate(size.width / 2,0f) {
            scale(size.width/100f,size.height/185f,Offset.Zero) {
                val neutral = Color(0xFFB8B2CC)
                drawOval(neutral,Offset(-8f,5f),Size(16f,20f));drawRect(neutral,Offset(-5f,22f),Size(10f,7f))
                for (k in listOf(-1f,1f)) scale(k,1f,Offset.Zero) {
                    drawOval(neutral,Offset(37f,97f),Size(7f,11f))
                    drawRoundRect(neutral,Offset(9f,170f),Size(12f,7f),CornerRadius(3f))
                    paths.forEach { (m,path) ->
                        drawPath(path,paint(m))
                        if (selected == m) drawPath(path,Color.White,style = Stroke(1.1f))
                    }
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
