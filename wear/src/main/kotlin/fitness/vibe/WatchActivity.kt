package fitness.vibe

import android.Manifest
import android.content.pm.PackageManager
import android.hardware.*
import android.os.Bundle
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private val Mint = Color(0xFF75E8D3)
private val Pink = Color(0xFFFF78A3)
private val Dusk = Color(0xFF2E2542)
private val Ink = Color(0xFF130F22)
private val Muted = Color(0xFFCABDDC)
private val LocalMotion = compositionLocalOf { true }
private val Gold = Color(0xFFFFCC80)

private enum class Emblem { CROWN, HEART, CUP, BOLT }

@Composable private fun SymbolArt(icon: Emblem, side: Int = 24) {
    Canvas(Modifier.size(side.dp)) {
        val factor = size.width / 24f
        val color = when (icon) {
            Emblem.HEART -> Pink
            Emblem.BOLT -> Mint
            else -> Color(0xFFFFC371)
        }
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = .24f), Color.Transparent)))
        val path = Path().apply {
            when (icon) {
                Emblem.CROWN -> {
                    moveTo(5f, 16f); lineTo(2f, 6f); lineTo(8f, 10f)
                    lineTo(12f, 3f); lineTo(16f, 10f); lineTo(22f, 6f)
                    lineTo(19f, 16f); close()
                    moveTo(6f, 20f); lineTo(18f, 20f)
                }
                Emblem.HEART -> {
                    moveTo(12f, 21f)
                    cubicTo(-8f, 8f, 7f, -2f, 12f, 7f)
                    cubicTo(17f, -2f, 32f, 8f, 12f, 21f)
                    close()
                }
                Emblem.CUP -> {
                    moveTo(6f, 4f); lineTo(18f, 4f)
                    cubicTo(18f, 19f, 6f, 19f, 6f, 4f)
                    moveTo(6f, 6f); lineTo(2f, 6f); quadraticTo(2f, 12f, 8f, 12f)
                    moveTo(18f, 6f); lineTo(22f, 6f); quadraticTo(22f, 12f, 16f, 12f)
                    moveTo(12f, 15f); lineTo(12f, 21f); moveTo(7f, 21f); lineTo(17f, 21f)
                }
                Emblem.BOLT -> {
                    moveTo(14f, 2f); lineTo(4f, 14f); lineTo(11f, 14f)
                    lineTo(10f, 22f); lineTo(20f, 10f); lineTo(13f, 10f); close()
                }
            }
        }
        withTransform({ scale(factor, factor, Offset.Zero) }) {
            drawPath(path, Brush.verticalGradient(listOf(Color.White, color), 2f, 12f),
                style = Stroke(width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

class WatchActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = Store.get(this)
        setContent {
            MaterialTheme {
                val data by store.state.collectAsStateWithLifecycle()
                val error by store.error.collectAsStateWithLifecycle()
                val pending by store.pending.collectAsStateWithLifecycle()
                Box(Modifier.fillMaxSize().clip(CircleShape).background(Brush.verticalGradient(
                    listOf(if (data?.active == null) Color(0xFF110F20) else Color(0xFF431E47),
                        Color(0xFF130D21), Color.Black)
                )), contentAlignment = Alignment.Center) {
                    if (data == null) Label(error ?: "Vibe Fitness", 15, Pink)
                    else CompositionLocalProvider(LocalMotion provides data!!.settings.motion) {
                        WatchScreen(data!!, store, pending, error)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        Store.get(this).sync()
    }
}

@Composable private fun Label(value: String, size: Int = 13, color: Color = Color.White, bold: Boolean = false) {
    Text(value, fontSize = size.sp, color = color, textAlign = TextAlign.Center,
        lineHeight = (size + 2).sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium)
}

@Composable private fun Touch(
    title: String, color: Color = Dusk, modifier: Modifier = Modifier.fillMaxWidth(), click: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = if (LocalMotion.current && pressed) .965f else 1f
    val glow = if (color == Dusk) Color.Black else color
    val background = if (color == Pink) Brush.horizontalGradient(listOf(Color(0xFFFFB473),Color(0xFFFF8968),Color(0xFFFF7690)))
        else Brush.horizontalGradient(listOf(color, color))
    Box(modifier.heightIn(min = 48.dp).graphicsLayer { scaleX = scale; scaleY = scale }
        .shadow(8.dp, CircleShape, ambientColor = glow, spotColor = glow).clip(CircleShape)
        .background(background)
        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = .15f), Color.Transparent, Color.Black.copy(alpha = .08f))))
        .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .32f), Color.White.copy(alpha = .04f))), CircleShape)
        .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = click)
        .padding(horizontal = 7.dp, vertical = 5.dp), contentAlignment = Alignment.Center) {
        Label(title, 14, if (color == Dusk) Color.White else Ink, true)
    }
}

@Composable private fun ScrollBody(content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    val bottom = LocalConfiguration.current.screenHeightDp.dp * .42f
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 15.dp)
        .padding(top = 24.dp, bottom = bottom),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically), content = content)
}

@Composable private fun WatchScreen(s: State, store: Store, pending: Boolean, error: String?) {
    val active = s.active
    var sessionId by rememberSaveable { mutableStateOf(active?.id) }
    var reward by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(active?.id) {
        if (active == null && sessionId != null && s.history.any { it.id == sessionId }) {
            reward = sessionId
        }
        sessionId = active?.id
    }
    val result = s.history.find { it.id == reward }
    when {
        error != null -> ScrollBody {
            Label(error, 13, Pink)
            Touch("Обновить") { store.sync() }
        }
        s.profile.name.isBlank() -> ScrollBody {
            SymbolArt(Emblem.BOLT, 32)
            Label("Vibe Fitness", 17, Pink, true)
            Label("Создай профиль на телефоне и включи Bluetooth", 13)
            Touch("Подключить", Mint) { store.sync() }
        }
        active != null -> Workout(s, active, store, pending)
        result != null -> Reward(s, result) { reward = null }
        else -> Home(s, store)
    }
}

@Composable private fun FeatureBody(
    reveal: Float = 1f, skip: (() -> Unit)? = null, scroll: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit
) {
    val compact = LocalConfiguration.current.screenHeightDp < 200
    val bottom = LocalConfiguration.current.screenHeightDp.dp * .44f
    Column(Modifier.fillMaxSize().drawWithContent {
        drawContent()
        if (scroll.canScrollForward) drawRect(Brush.verticalGradient(
            .87f to Color.Transparent, .92f to Color.Black
        ))
    }.verticalScroll(scroll)) {
        val art = Modifier.fillMaxWidth().height(if (compact) 48.dp else 62.dp)
        Horizon(if (skip == null) art else art.clickable(onClick = skip), reveal, skip != null)
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = bottom),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 5.dp), content = content)
    }
}

@Composable private fun Reward(s: State, result: Session, close: () -> Unit) {
    val stats = remember(s) { Progress.stats(s, result.ended) }
    val previous = remember(s) { Progress.stats(s.copy(history = s.history - result), result.started) }
    val known = previous.badges.filter { it.unlocked }.map { it.title }
    val badges = stats.badges.filter { it.unlocked && it.title !in known }
    val promoted = stats.level > previous.level
    val view = LocalView.current
    val progress = remember(result.id) { Animatable(if (s.settings.motion) 0f else 1f) }
    var skip by remember(result.id) { mutableStateOf(false) }
    LaunchedEffect(result.id) {
        if (s.settings.vibration) {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            if (promoted || badges.isNotEmpty()) {
                delay(160)
                if (!skip) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }
    }
    LaunchedEffect(result.id, skip, s.settings.motion) {
        if (skip || !s.settings.motion) progress.snapTo(1f) else progress.animateTo(1f, tween(820))
    }
    val reveal = progress.value
    FeatureBody(reveal, { skip = true }) {
        Label("Занятие завершено", 12, Mint, true)
        Row(Modifier.clickable { skip = true }.graphicsLayer {
            scaleX = .85f + reveal * .15f; scaleY = scaleX
        }) { Label("+${(result.earnedXp * reveal).roundToInt()} XP", 26, Color.White, true) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SymbolArt(if (promoted) Emblem.CROWN else Emblem.CUP, 18)
            Label(when {
                promoted -> "Уровень ${previous.level} → ${stats.level}"
                badges.isNotEmpty() -> badges.first().title
                else -> "Уровень ${stats.level}"
            }, 13, Gold, true)
        }
        Touch("Готово", Pink, Modifier.fillMaxWidth(.77f), click = close)
        Spacer(Modifier.height(9.dp))
        for ((index, badge) in badges.withIndex()) {
            if (promoted || index > 0) Label("★  ${badge.title}", 15, Gold, true)
            Label(badge.detail, 12, Muted)
        }
        Label("${clock(result.duration(result.ended))}  ·  ${result.work.size} подх.", 12, Muted)
        for (muscle in result.work.map { it.exercise.muscle }.distinct()) {
            Label(muscle.title, 14, Mint, true)
            Label(Coach.recovery(s, muscle, System.currentTimeMillis()).second, 12, Muted)
        }
    }
}

@Composable private fun Home(s: State, store: Store) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) { now = System.currentTimeMillis(); delay(30_000L) }
        }
    }
    val stats = remember(s, now) { Progress.stats(s, now) }
    val brief = remember(s, now) { coachBrief(s, now) }
    val path = remember(s, now) { journey(s, now) }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val motion = LocalMotion.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    var headingY by remember { mutableIntStateOf(0) }
    FeatureBody(scroll = scroll) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Label("УР.", 11, Gold, true)
            Label("${stats.level}", 25, Color.White, true)
            Label(if (stats.level == 100) "Легенда" else "${stats.within} / ${stats.need} XP", 12, Mint)
        }
        Box(Modifier.fillMaxWidth(.78f).height(4.dp).clip(CircleShape).background(Dusk)) {
            val pct = if (stats.level == 100) 1f else stats.within.toFloat() / stats.need.coerceAtLeast(1)
            Box(Modifier.fillMaxWidth(pct.coerceIn(0f, 1f)).fillMaxHeight().background(Mint))
        }
        if (brief.canTrain && !s.away) Touch("Начать", Pink) { store.dispatch(Action(Kind.START)) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Label("Неделя  ${path.weekDays}/${path.weekGoal}", 12, Color.White, true)
            repeat(path.weekGoal.coerceIn(0, 7)) { day ->
                Box(Modifier.size(7.dp).clip(CircleShape).background(if (day < path.weekDays) Mint else Color(0xFF62536F)))
            }
        }
        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .onGloballyPositioned { headingY = it.positionInRoot().y.roundToInt() }
            .clickable {
                expanded = !expanded
                val target = if (expanded) (scroll.value + headingY - scroll.viewportSize / 6).coerceAtLeast(0) else 0
                scope.launch { if (motion) scroll.animateScrollTo(target) else scroll.scrollTo(target) }
            }.padding(top = 2.dp), contentAlignment = Alignment.TopCenter) {
            Label(brief.title + if (expanded) "  −" else "  +", 13, Mint, true)
        }
        if (expanded) Label(brief.message, 12, Muted)
        for (card in stats.cards) {
            Spacer(Modifier.height(6.dp))
            SymbolArt(if (card.active) Emblem.BOLT else Emblem.HEART)
            Label(card.title, 15, if (card.active) Mint else Pink, true)
            Label(card.detail, 12, Muted)
            if (!card.active) {
                fun choose(option: String) = store.dispatch(Action(Kind.EFFECT, value = card.id, option = option))
                Touch("Выполнено", Mint) { choose("done") }
                Touch("Позже") { choose("later") }
                Touch("Пропустить") { choose("skip") }
            }
        }
        Touch("Обновить") { store.sync() }
    }
}

private fun clock(seconds: Long) = String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)

@Composable private fun TechniqueScreen(e: Exercise, timer: String, back: () -> Unit) {
    val code = e.guideKey()
    val guide = code?.let { techniqueGuides[it] }
    val height = LocalConfiguration.current.screenHeightDp.dp
    Column(Modifier.fillMaxSize().padding(top = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Label(timer, 12, Mint, true)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)
            .padding(bottom = height * .42f), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Label(e.name, 14, Color.White, true)
            if (e.exampleId != null || guide == null || e.id.startsWith("warm_") || e.id.startsWith("cool_")) {
                if (e.cue.isNotBlank()) Label(e.cue, 13)
            }
            if (code != null && guide != null) {
                if (e.exampleId != null) {
                    val original = Coach.catalog.firstOrNull { it.id == code }?.name
                    Label(if (original == null) "Пример" else "Пример · $original", 13, Gold, true)
                }
                for (finish in listOf(false, true)) {
                    val title = if (finish) "Движение" else "Исходная поза"
                    Image(painterResource(guideFrame(code, finish)), title, Modifier.size(height * .49f))
                    Label(title, 14, Gold, true)
                    Label(if (finish) guide.move else guide.setup)
                }
                Label("Возврат", 14, Mint, true)
                Label(guide.reset)
                Label("Проверь", 14, Mint, true)
                Label(guide.check)
                Label(guide.avoid, 13, Pink)
            }
            Touch("Назад", Mint, click = back)
        }
    }
}

@Composable private fun Workout(s: State, a: Session, store: Store, pending: Boolean) {
    val current = a.current ?: return
    val e = current.exercise
    val send = store::dispatch
    val correction by store.clockOffset.collectAsStateWithLifecycle()
    var now by remember(a.id, a.rev, correction) {
        mutableLongStateOf(store.sessionNow(a, System.currentTimeMillis()))
    }
    val pulse = rememberPulse()
    val view = LocalView.current
    val paused = a.pausedAt != 0L
    val resting = a.restUntil > if (paused) a.pausedAt else now
    val timing = e.timed && a.timerUntil > 0
    val deadline = maxOf(a.restUntil, a.timerUntil)
    val duration = clock(a.duration(now))
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(a.id, a.rev, correction, lifecycle, s.settings.vibration) {
        if (paused) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val previous = now
                now = store.sessionNow(a, System.currentTimeMillis())
                if (previous < deadline && now - deadline in 0..1500 && s.settings.vibration)
                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                delay(a.nextTick(now))
            }
        }
    }
    var menu by rememberSaveable(current.id, a.rev) { mutableStateOf("") }
    var guideOpen by rememberSaveable(current.id, e.id) { mutableStateOf(false) }
    var replacement by rememberSaveable(current.id, a.rev) { mutableStateOf("") }
    var kg by rememberSaveable(current.id, e.id) { mutableDoubleStateOf(current.kg) }
    var draftReps by rememberSaveable(current.id, e.id, a.timerSeconds, timing) {
        mutableIntStateOf(a.timerSeconds.takeIf { it > 0 } ?: current.reps)
    }
    val reps = if (timing) a.timerSeconds else draftReps
    var rir by rememberSaveable(current.id, e.id) { mutableIntStateOf(-1) }
    var good by rememberSaveable(current.id, e.id) { mutableStateOf(true) }
    val mass = if (e.step > 0) {
        val weight = if (s.settings.pounds) kg * 2.20462262 else kg
        val text = String.format(Locale.ROOT, "%.2f", weight).trimEnd('0').trimEnd('.')
        if (kg == 0.0) "Мин. вес" else "$text " + if (s.settings.pounds) "фнт" else "кг"
    } else ""
    val count = if (e.timed) "$reps с" else "$reps раз"
    val rirNames = listOf("На пределе · 0", "Тяжело · 1", "Нормально · 2–3", "Легко · 4+")
    val rirValues = listOf(0, 1, 2, 4)
    BackHandler(menu.isNotEmpty() || guideOpen) { menu = ""; guideOpen = false }
    if (pending || guideOpen) {
        val timer = when {
            paused -> "Пауза · $duration"
            resting -> "Отдых · " + clock((a.restUntil - now + 999) / 1000)
            timing -> "Таймер · " + clock(a.timerLeft(now))
            else -> "Всего · $duration"
        }
        if (pending) ScrollBody {
            Label(timer, 14, Mint, true)
            Label("Ждём ответ телефона", 16, Color.White, true)
            Label("Проверь Bluetooth. Команда сохранена.")
            Touch("Повторить") { store.sync() }
        } else TechniqueScreen(e, timer) { guideOpen = false }
        return
    }
    key(current.id, a.rev, resting, menu) {
        ScrollBody {
            when (menu) {
                "swap" -> {
                    Label("Замена", 16, Mint, true)
                    val options = remember(s) { Coach.alternatives(s, now).filter { it.id !in a.excluded } }
                    if (options.isEmpty()) Label("Нет подходящих вариантов")
                    for (option in options) Touch(option.name) {
                        replacement = option.id
                        menu = "preference"
                    }
                    Touch("Назад", Mint) { menu = "" }
                }
                "preference" -> {
                    Label("Как заменить?", 14, Mint, true)
                    for ((key, title) in listOf("now" to "Сейчас", "session" to "До конца занятия",
                        "favorite" to "По умолчанию", "block" to "Исключить старое")) {
                        Touch(title) { send(Action(Kind.SWAP, value = replacement, option = key)) }
                    }
                    Touch("Назад") { menu = "swap" }
                }
                "skip", "skipExercise" -> {
                    Label("Причина пропуска", 14, Mint, true)
                    for (reason in listOf("Оборудование занято", "Усталость", "Мало времени", "Другое")) {
                        Touch(reason) {
                            send(Action(if (menu == "skip") Kind.SKIP else Kind.SKIP_EXERCISE, value = reason))
                        }
                    }
                    Touch("Назад", Mint) { menu = "" }
                }
                "rir" -> {
                    Label("Запас повторов", 14, Mint, true)
                    for (i in rirNames.indices.reversed()) Touch(rirNames[i]) { rir = rirValues[i]; menu = "" }
                    Touch("Не знаю") { rir = -1; menu = "" }
                }
                "pain", "stop", "alert" -> {
                    val pain = menu == "pain"
                    Label(when (menu) {
                        "pain" -> "Прекрати движение. Исключить его и похожую нагрузку?"
                        "alert" -> "Остановись. При угрозе жизни вызови помощь."
                        else -> "Завершить занятие и сохранить результат?"
                    }, 14)
                    Touch(if (pain) "Исключить" else "Завершить", Pink) {
                        send(Action(when (menu) { "pain" -> Kind.PAIN; "alert" -> Kind.ALERT; else -> Kind.FINISH },
                            value = if (pain && (a.pausedAt != 0L || a.restUntil > now)) "previous" else ""))
                    }
                    Touch("Назад") { menu = "" }
                }
                else -> {
                    Label(if (paused) "Пауза" else if (resting) "Отдых" else a.position(), 11, Mint, true)
                    if (paused || resting) {
                        Label(clock(if (paused) a.duration(now) else (a.restUntil - now + 999) / 1000), 30, Color.White, true)
                        Label("Далее · ${e.name}", 13)
                        Touch("Продолжить", Mint) { send(Action(if (paused) Kind.PAUSE else Kind.REST_END)) }
                    } else {
                        Label(e.name, 15, Color.White, true)
                        val target = if (mass.isEmpty()) count else "$mass × $count"
                        Label(if (timing) "${clock(a.timerLeft(now))} · $target" else target, 16, Pink, true)
                        if (current.phase == Phase.WORK && !Coach.allowed(s.profile, e))
                            Label("Есть ограничение. Выбери замену или пропусти.", 13, Pink)
                        else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (e.timed) Touch(if (timing) "Сброс" else "Таймер", Dusk, Modifier.weight(1f)) {
                                send(Action(Kind.TIMER, reps = if (timing) 0 else reps))
                            }
                            Touch("Готово", Pink, Modifier.weight(1f)) {
                                send(Action(Kind.DONE, kg = kg, reps = reps, rir = rir.takeIf { it >= 0 }, goodForm = good))
                            }
                        }
                    }
                    if (!paused || pulse.granted) Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        if (!paused) Label("Всего · $duration", 12, Muted)
                        if (pulse.granted) {
                            SymbolArt(Emblem.HEART, 18)
                            Label(pulse.value?.toString() ?: "—", 13, Pink, true)
                        }
                    }
                    val compact = LocalConfiguration.current.screenWidthDp < 182
                    val canSwap = !paused && !resting && current.phase == Phase.WORK
                    Row(Modifier.widthIn(max = 160.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (canSwap && !compact)
                            Touch("⇄", Dusk, Modifier.weight(1f)) { menu = "swap" }
                        if (!paused && !resting || a.logs.lastOrNull()?.work == true)
                            Touch("Боль", Dusk, Modifier.weight(1f)) { menu = "pain" }
                        Touch("Стоп", Pink, Modifier.weight(1f)) { menu = "alert" }
                    }
                    if (canSwap && compact) Touch("⇄ Заменить") { menu = "swap" }
                    Touch("Техника") { guideOpen = true }
                    if (!paused && !resting) {
                        if (e.step > 0) {
                            if (e.perHand) Label("На каждую руку", 12, Muted)
                            val step = s.profile.steps[e.gear]?.takeIf { it > 0 } ?: e.step
                            Stepper(mass) { kg = (kg + it * step).coerceIn(0.0, 999.0) }
                        }
                        if (!timing) Stepper(count) {
                            draftReps = (reps + it * if (e.timed) 5 else 1).coerceIn(1, if (e.timed) 7200 else 200)
                        }
                        if (current.phase == Phase.WORK) {
                            Touch(rirNames.getOrNull(rirValues.indexOf(rir)) ?: "Сложность") { menu = "rir" }
                            Touch(if (good) "Техника · ок" else "Техника нарушена", if (good) Dusk else Pink) { good = !good }
                        }
                        Label(e.cue, 13, Muted)
                        if (current.note.isNotEmpty()) Label(current.note, 12, Mint)
                        Touch("Пропуск подхода") { menu = "skip" }
                        Touch("Пропуск упражнения") { menu = "skipExercise" }
                    }
                    if (!paused) Touch("Пауза") { send(Action(Kind.PAUSE)) }
                    Touch("Завершить") { menu = "stop" }
                    if (!pulse.granted && pulse.available) Touch("Разрешить пульс") { pulse.request() }
                }
            }
        }
    }
}

@Composable private fun Stepper(title: String, change: (Int) -> Unit) {
    // At the bottom of a round viewport the outer buttons otherwise land outside its clip.
    Row(Modifier.widthIn(max = 160.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Touch("−", Dusk, Modifier.width(48.dp)) { change(-1) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Label(title, 13) }
        Touch("+", Dusk, Modifier.width(48.dp)) { change(1) }
    }
}

private class Pulse(val value: Int?, val available: Boolean, val granted: Boolean, val request: () -> Unit)

@Composable private fun rememberPulse(): Pulse {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val manager = remember { context.getSystemService(SensorManager::class.java) }
    val sensor = remember { manager?.getDefaultSensor(Sensor.TYPE_HEART_RATE) }
    val permission = Manifest.permission.BODY_SENSORS
    fun allowed() = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    var granted by remember { mutableStateOf(allowed()) }
    var rate by remember { mutableStateOf<Int?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    DisposableEffect(granted, lifecycle) {
        val callback = object : SensorEventListener {
            override fun onAccuracyChanged(s: Sensor, accuracy: Int) = Unit
            override fun onSensorChanged(event: SensorEvent) {
                rate = event.values.firstOrNull()?.takeIf { it.isFinite() && it > 0 && event.accuracy > 0 }?.roundToInt()
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                granted = allowed()
                if (granted && sensor != null)
                    runCatching { manager?.registerListener(callback, sensor, SensorManager.SENSOR_DELAY_NORMAL) }
            }
            if (event == Lifecycle.Event.ON_PAUSE) { manager?.unregisterListener(callback); rate = null }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); manager?.unregisterListener(callback) }
    }
    return Pulse(rate, sensor != null, granted) { launcher.launch(permission) }
}
