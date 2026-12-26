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


import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.VibrationEffect
import android.os.Vibrator

@Suppress("DEPRECATION")
fun feedback(context: Context, settings: Settings, reward: Boolean) {
    if (settings.vibration) runCatching {
        context.getSystemService(Vibrator::class.java)?.vibrate(
            VibrationEffect.createOneShot(if (reward) 85 else 35, VibrationEffect.DEFAULT_AMPLITUDE))
    }
    if (settings.sound) runCatching {
        val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 45)
        tone.startTone(if (reward) ToneGenerator.TONE_PROP_ACK else ToneGenerator.TONE_PROP_BEEP, 160)
        android.os.Handler(context.mainLooper).postDelayed({ tone.release() }, 350)
    }
}

@Composable fun Workout(s: State, a: Session, store: Store, now: Long) {
    val slot = a.current ?: return
    val e = slot.exercise
    val brief = remember(s) { coachBrief(s,now) }
    val paused = a.pausedAt > 0
    val rest = ((a.restUntil - now + 999) / 1000).coerceAtLeast(0)
    val context = LocalContext.current
    val wait by store.pending.collectAsStateWithLifecycle()
    var menu by rememberSaveable { mutableStateOf("") }
    val send: (Action) -> Unit = { menu = ""; store.dispatch(it) }
    val unit = if (s.settings.pounds) "фунты" else "кг"
    val factor = if (s.settings.pounds) 2.20462262 else 1.0
    var kg by rememberSaveable(slot.id,e.id) { mutableDoubleStateOf(slot.kg) }
    val timing = e.timed && a.timerUntil > 0
    var reps by rememberSaveable(slot.id, e.id, a.timerSeconds, timing) {
        mutableIntStateOf(a.timerSeconds.takeIf { it > 0 } ?: slot.reps)
    }
    var rir by rememberSaveable(slot.id,e.id) { mutableIntStateOf(-1) }
    var good by rememberSaveable(slot.id,e.id) { mutableStateOf(true) }
    val work = slot.phase == Phase.WORK
    val step = if (e.step > 0) s.profile.steps[e.gear] ?: e.step else 0.0
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Tag(a.duration(now).clock())
        Spacer(Modifier.weight(1f))
        TextButton(onClick = { menu = "health" }) { Text("Плохо себя чувствую", color = MaterialTheme.colorScheme.error) }
    }
    Meter(a.logs.size.toFloat()/a.plan.size)
    if (wait) Hint("Команда ожидает связи с часами. При недомогании прекратите нагрузку сразу.")
    when {
        paused -> {
            Title("Пауза")
            Hint("Тренировка сохранена на устройстве")
            Primary("Продолжить",!wait) { send(Action(Kind.PAUSE)) }
        }
        rest > 0 -> {
            Tag("Отдых")
            Box(Modifier.fillMaxWidth().padding(10.dp),contentAlignment = Alignment.Center) {
                val total = a.logs.lastOrNull()?.slot?.rest?.coerceAtLeast(1) ?: 1
                CircularProgressIndicator(progress = { (rest.toFloat()/total).coerceAtMost(1f) },
                    modifier = Modifier.size(198.dp),color = lagoon,trackColor = ink.copy(.12f),strokeWidth = 10.dp)
                Text(rest.clock(),fontSize = 46.sp,fontWeight = FontWeight.Black)
            }
            Panel {
                if (a.logs.lastOrNull()?.let { !it.goodForm || it.rir == 0 } == true) {
                    Tag(brief.title); Text(brief.message)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Hint("Далее  ·  ${a.position()}")
                        Heading(e.name)
                    }
                    GuideButton(e)
                }
                Hint(brief.comparisons[e.id] ?: slot.note)
            }
            Primary("Закончить отдых",!wait) { send(Action(Kind.REST_END)) }
        }
        else -> {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { Tag(a.position()) }
                GuideButton(e)
            }
            Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GuideThumbnail(e, 64.dp)
                Box(Modifier.weight(1f)) { Title(e.name) }
            }
            if (a.logs.lastOrNull()?.skip == "Боль") Text(brief.message,color = MaterialTheme.colorScheme.error)
            if (slot.note.isNotBlank()) Hint(slot.note)
            if (work) brief.comparisons[e.id]?.takeIf { it.startsWith("В прошлый") }?.let {
                Text(it, color = lagoon,fontWeight = FontWeight.SemiBold)
            }
            Panel {
                if (step > 0) Stepper(if (e.perHand) "$unit на руку" else unit,
                    if (kg == 0.0) "Мин." else (kg * factor).pretty(), { kg = (kg-step).coerceAtLeast(0.0) },
                    { kg = (kg + step).coerceAtMost(999.0) }) { menu = "weight" }
                if (timing) {
                    val left = a.timerLeft(now)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(left.clock(), fontSize = 34.sp, color = lagoon, fontWeight = FontWeight.Black)
                        Spacer(Modifier.width(14.dp))
                        Hint(if (left == 0L) "Время вышло" else "из " + a.timerSeconds.toLong().clock())
                    }
                    Meter(1f - left.toFloat() / a.timerSeconds)
                    TextButton(enabled = !wait, onClick = { send(Action(Kind.TIMER, reps = 0)) }) { Text("Сбросить отсчёт") }
                } else {
                    Stepper(if (e.timed) "Время" else "Повторы", if (e.timed) reps.toLong().clock() else "$reps",
                        { reps = (reps - if (e.timed) 5 else 1).coerceAtLeast(1) },
                        { reps = (reps + if (e.timed) 5 else 1).coerceAtMost(if (e.timed) 7200 else 200) }) { menu = "reps" }
                    if (e.timed) TextButton(enabled = !wait, onClick = { send(Action(Kind.TIMER, reps = reps)) }) {
                        Text("Запустить отсчёт")
                    }
                }
                if (step > 0 && kg == 0.0) Hint("Лёгкий вес · нажмите «Мин.» для ввода")
                if (work && !e.timed) {
                    Hint("Повторы в запасе")
                    ChipRow(listOf("4+ · легко","2–3","1 · тяжело","0","Не знаю"),listOf(4,2,1,0,-1).indexOf(rir)) {
                        rir = listOf(4,2,1,0,-1)[it]
                    }
                }
            }
            Primary("Выполнено",!wait) {
                feedback(context,s.settings,false)
                send(Action(Kind.DONE,kg = kg,reps = if (timing) a.timerSeconds else reps,rir = rir.takeIf { it >= 0 },goodForm = good))
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceEvenly) {
                if (work) TextButton(onClick = { menu = "swap" }) { Text("⇄  Заменить") }
                TextButton(onClick = { menu = "skip" }) { Text("Пропустить") }
            }
            if (work) Panel {
                Toggle("Техника сохранена",good) { good = it }
                Tag("${e.muscle.title} · ${e.gear.title}" + if (e.perHand) " · вес на руку" else "")
                Text(e.cue)
            }
        }
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceEvenly) {
        if (!paused) OutlinedButton(onClick = { send(Action(Kind.PAUSE)) }, enabled = !wait) { Text("Пауза") }
        TextButton(onClick = { menu = "finish" }) { Text("Завершить") }
    }
    val close = { menu = "" }
    when (menu) {
        "health" -> Choices("Остановите нагрузку",close) {
            Hint("Головокружение, предобморок, резкая слабость, необычная одышка, давление или боль в груди требуют остановки. При опасных симптомах немедленно вызовите экстренную помощь.")
            Primary("Остановить тренировку") { send(Action(Kind.ALERT)) }
            if (!paused && rest == 0L) OutlinedButton(onClick = { send(Action(Kind.PAIN)) }) { Text("Местная боль · исключить движение") }
            if ((paused || rest > 0) && a.logs.lastOrNull()?.work == true)
                OutlinedButton(onClick = { send(Action(Kind.PAIN,value = "previous")) }) {
                    Text("Боль после подхода · исключить движение и завершить")
                }
            Hint("При местной боли движение блокируется до пересмотра в профиле.")
        }
        "weight","reps" -> {
            val weight = menu == "weight"
            var text by remember { mutableStateOf(if (weight) (kg*factor).pretty() else "$reps") }
            Choices("Фактическое значение",close) {
                Field(if (weight) unit else if (e.timed) "Секунды" else "Повторы",text,true) { text = it }
                val input = text.toDoubleOrNull()
                Primary("Применить",if (weight) input != null && input/factor in 0.0..999.0 else
                    (text.toIntOrNull() ?: 0) in 1..(if (e.timed) 7200 else 200)) {
                    if (weight) kg = input!! / factor else reps = text.toInt()
                    close()
                }
            }
        }
        "skip" -> Choices("Причина пропуска",close) {
            var reason by remember { mutableIntStateOf(0) }
            val reasons = listOf("Занято","Усталость","Нет времени","Другое")
            ChipRow(reasons,reason) { reason = it }
            Primary("Пропустить подход") { send(Action(Kind.SKIP,value = reasons[reason])) }
            TextButton(onClick = { send(Action(Kind.SKIP_EXERCISE,value = reasons[reason])) }) { Text("Всё упражнение") }
        }
        "swap" -> Choices("Заменить упражнение",close) {
            var mode by remember { mutableIntStateOf(0) }
            val options = listOf("Сейчас","До конца занятия","По умолчанию","Исключить старое")
            ChipRow(options,mode) { mode = it }
            val choices = Coach.alternatives(s,now).filter { it.id !in a.excluded }
            if (choices.isEmpty()) Hint("Нет доступной замены. Можно пропустить упражнение.")
            choices.forEach { other ->
                TextButton(onClick = { send(Action(Kind.SWAP,value = other.id,
                    option = listOf("now","session","favorite","block")[mode])) }) { Text(other.name) }
            }
        }
        "finish" -> Confirm("Завершить занятие?", "Сохраним только выполненную работу и отметки о пропусках.",close) {
            send(Action(Kind.FINISH))
        }
    }
}
@Composable private fun Stepper(label: String, value: String, minus: () -> Unit, plus: () -> Unit, edit: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f),fontSize = 14.sp)
        FilledTonalIconButton(onClick = minus) { Text("−",fontSize = 22.sp) }
        Text(value,Modifier.widthIn(min = 70.dp).clickable(onClick = edit).padding(vertical = 7.dp),
            textAlign = TextAlign.Center,fontSize = 21.sp,fontWeight = FontWeight.Bold)
        FilledTonalIconButton(onClick = plus) { Text("+",fontSize = 22.sp) }
    }
}
@Composable fun Choices(title: String, close: () -> Unit, body: @Composable ColumnScope.()->Unit) {
    AlertDialog(onDismissRequest = close, title = { Heading(title) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement = Arrangement.spacedBy(12.dp),content = body)
    }, confirmButton = { TextButton(onClick = close) { Text("Закрыть") } })
}

@Composable fun Results(s: State, st: Stats, a: Session, now: Long, finish: () -> Unit) {
    val before = remember(s,a) { Progress.stats(s.copy(history = s.history.filterNot { it.id == a.id }),now) }
    val changes = remember(s,a) { wins(s,a,now) }
    val trip = remember(s) { journey(s,now) }
    val stop = a.stop == "Плохое самочувствие" || a.stop.contains("Боль")
    if (a.stop == "Плохое самочувствие") Panel {
        Heading("Остановитесь и обратитесь за помощью")
        Text("При боли или давлении в груди, выраженной одышке или предобмороке немедленно вызовите местную экстренную помощь. Не возобновляйте занятие.")
    } else if (stop) Panel {
        Heading("Движение исключено")
        Hint("Ограничение сохранено. Проверьте его в профиле перед возвращением.")
    }
    RewardStage(s,trip,st,before,a,changes,stop)
    Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf("Время" to a.duration(now).clock(),"Подходы" to a.work.size.toString(),
            "Неделя" to "${trip.weekDays}/${trip.weekGoal}").forEach { (label,value) ->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surface)
                .padding(vertical = 12.dp),horizontalAlignment = Alignment.CenterHorizontally) {
                Text(value,fontWeight = FontWeight.Black,fontSize = 21.sp)
                Hint(label)
            }
        }
    }
    if (!stop && changes.isNotEmpty()) Panel {
        changes.take(3).forEach { change -> WinRow(change) }
    }
    if (!stop && a.work.isNotEmpty()) Panel {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp),verticalAlignment = Alignment.CenterVertically) {
            Sprite("heart",36.dp)
            Column {
                Tag("Тренер · восстановление")
                val muscles = a.work.map { it.exercise.muscle }.distinct()
                Text(muscles.joinToString { it.title },fontWeight = FontWeight.Bold)
                Hint(Coach.recovery(s,muscles.first(),now).second)
            }
        }
        if (a.earnedXp == 0) Hint("Подходы записаны. Бонусы ограничены планом и техникой.")
    }
    Primary("На главную",click = finish)
    var more by remember { mutableStateOf(false) }
    TextButton(onClick = { more = !more }) { Text(if (more) "Свернуть" else "Подробные результаты") }
    if (more) Panel {
        changes.drop(if (stop) 0 else 3).forEach { WinRow(it) }
        a.work.groupBy { it.exercise.name }.forEach { (name, logs) -> Text("$name  ·  ${logs.size}") }
        Hint("Объём с отягощением · ${a.work.filterNot { it.exercise.timed }.sumOf { it.kg * it.reps * if (it.exercise.perHand) 2 else 1 }.pretty()} кг")
        a.work.map { it.exercise.move }.distinct().forEach {
            Text("${it.title}  ${before.mastery[it]} → ${st.mastery[it]}")
        }
        st.skills.forEachIndexed { index, skill -> Text("${skill.title}  ${before.skills[index].score ?: "—"} → ${skill.score ?: "—"}") }
        a.work.map { it.exercise.muscle }.distinct().forEach { Hint(it.title + " · " + Coach.recovery(s,it,now).second) }
    }
}
