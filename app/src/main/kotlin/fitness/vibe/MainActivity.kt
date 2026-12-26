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


import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect

class MainActivity : ComponentActivity() {
    private var launch by mutableStateOf<Intent?>(null)
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        launch = intent
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) launch = intent
        val store = Store.get(this)
        setContent {
            val state by store.state.collectAsStateWithLifecycle()
            val error by store.error.collectAsStateWithLifecycle()
            val settings = state?.settings ?: Settings()
            val dark = settings.theme == 2 || settings.theme == 0 && isSystemInDarkTheme()
            LaunchedEffect(dark) {
                val bars = if (dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0,0)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            LifecycleResumeEffect(Unit) { store.sync(); onPauseOrDispose {} }
            VibeTheme(settings) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val s = state
                    if (s == null) Box(contentAlignment = Alignment.Center) {
                        if (error == null) CircularProgressIndicator() else Text(error!!)
                    } else Vibe(s, store, launch) { launch = null }
                }
            }
        }
    }
}

@Composable fun Vibe(s: State, store: Store, intent: Intent?, consume: () -> Unit) {
    val context = LocalContext.current
    var route by rememberSaveable { mutableStateOf("Главная") }
    val home = { route = "Главная" }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var last by rememberSaveable { mutableStateOf(s.active?.id) }
    var reward by rememberSaveable { mutableStateOf<String?>(null) }
    val error by store.error.collectAsStateWithLifecycle()
    val nav = listOf("Главная" to Icons.Default.Home, "Зал" to Icons.Default.PlayArrow,
        "Навыки" to Icons.Default.Star, "Дневник" to Icons.Default.DateRange)
    val profile = s.profile.name.isNotBlank()
    val setup = !profile && route !in listOf("Данные", "Приватность")
    val active = s.active
    val summary = s.history.find { it.id == reward }
    val privacy = route == "Приватность"
    LaunchedEffect(active?.id, s.epoch) {
        if (active == null && last != null && s.history.any { it.id == last }) {
            reward = last
            home()
            feedback(context, s.settings, true)
        }
        last = active?.id
        if (active != null) reward = null
    }
    LaunchedEffect(intent) {
        val request = intent ?: return@LaunchedEffect
        if (request.action?.contains("PERMISSION") == true) route = "Приватность"
        else if (request.getBooleanExtra("gym",false) && profile) route = "Зал"
        else if (request.getBooleanExtra("home",false) && profile) home()
        consume()
    }
    LaunchedEffect(active?.rev, s.revision) {
        while (true) {
            now = System.currentTimeMillis()
            delay(if (active != null) 500 else 30000)
        }
    }
    LaunchedEffect(s.revision) {
        withContext(Dispatchers.IO) { refreshWidget(context, s) }
    }
    LaunchedEffect(s.settings.reminders, s.settings.hour) { schedule(context,s.settings) }
    val stats = remember(s, now / 60000) { Progress.stats(s, now) }
    val start: () -> Unit = {
        if (s.away || Coach.plan(s, System.currentTimeMillis()).none { it.phase == Phase.WORK }) {
            route = "Зал"
            Toast.makeText(context, if (s.away) "Сначала завершите перерыв" else
                "Нет доступной нагрузки. Проверьте ограничения и восстановление.", Toast.LENGTH_LONG).show()
        } else store.dispatch(Action(Kind.START))
    }
    val back: () -> Unit = {
        route = when (route) {
            "Профиль","Данные","Интеграции","Справка" -> if (profile) "Настройки" else "Главная"
            "Измерения" -> "Навыки"
            else -> "Главная"
        }
    }
    BackHandler(enabled = route != "Главная" || summary != null || active != null) {
        when {
            privacy -> home()
            summary != null -> reward = null
            active != null -> if (active.pausedAt == 0L) store.dispatch(Action(Kind.PAUSE)) else
                (context as? ComponentActivity)?.moveTaskToBack(true)
            else -> back()
        }
    }
    val showNav = profile && active == null && summary == null && nav.any { it.first == route }
    Column(Modifier.safeDrawingPadding().imePadding()) {
        val key = when {
            privacy -> route
            active != null -> "session" + active.logs.size + (active.restUntil > now)
            summary != null -> "result"
            setup -> "setup"
            else -> route
        }
        key(key) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)
                .padding(top = 12.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error)
                if (privacy || (!setup && active == null && summary == null && !showNav)) {
                    TextButton(onClick = back) { Icon(Icons.Default.ArrowBack, null); Text("  Назад") }
                }
                when {
                    privacy -> Privacy()
                    setup || route == "Профиль" && active == null -> ProfileEditor(s,store,home) { route = "Данные" }
                    active != null -> Workout(s, active, store, now)
                    summary != null -> Results(s, stats, summary, now) { reward = null }
                    route == "Зал" -> Gym(s,store,now,start)
                    route == "Навыки" -> Skills(s,store,stats) { route = it }
                    route == "Измерения" -> Measures(s,store,back)
                    route == "Дневник" -> Journal(s,store,now)
                    route == "Настройки" -> Preferences(s,store) { route = it }
                    route == "Данные" -> DataScreen(s,store,home)
                    route == "Интеграции" -> HealthScreen(s,store) { route = "Приватность" }
                    route == "Справка" -> Help()
                    route == "Награды" -> Awards(s,stats)
                    route == "Восстановление" -> Body(s,now)
                    else -> Home(s,stats,store,now,start) { route = it }
                }
            }
        }
        if (showNav) NavigationBar(windowInsets = WindowInsets(0)) {
            nav.forEach { (name, image) ->
                NavigationBarItem(route == name, { route = name }, icon = { Icon(image,null) }, label = { Text(name) })
            }
        }
    }
}

@Composable fun Home(s: State, st: Stats, store: Store, now: Long, start: () -> Unit, go: (String) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("VIBE", fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, fontSize = 25.sp, letterSpacing = (-1).sp)
        Text(" FITNESS", color = accent, fontSize = 19.sp, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, modifier = Modifier.weight(1f))
        IconButton(onClick = { go("Награды") }) { Icon(Icons.Default.Star, "Награды", tint = accent) }
        IconButton(onClick = { go("Настройки") }) { Icon(Icons.Default.Settings, "Настройки") }
    }
    Box {
        Coast(Modifier.matchParentSize())
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Tag(Progress.title(st.level),Mint)
            Text(s.profile.name, color = Color.White, fontWeight = FontWeight.Black, fontSize = 33.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(.65f))
            Spacer(Modifier.height(32.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text("Уровень ${st.level}", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(if (st.level == 100) "${st.xp} XP" else "${st.within} / ${st.need} XP", color = Color.White, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(9.dp))
            Meter(st.within / st.need.toFloat(),Mint,Color.White.copy(.24f))
            if (st.locked > 0) Text("Ржавчина   −${st.locked} XP временно", color = Coral)
        }
    }
    if (st.warning.isNotBlank()) Hint(st.warning)
    if (s.away) Primary("Завершить перерыв") { resumeGame(store) }
    else Primary("Начать тренировку", click = start)
    Panel {
        Row(Modifier.fillMaxWidth().clickable { go("Навыки") }, verticalAlignment = Alignment.CenterVertically) {
            Heading("Характеристики")
            Spacer(Modifier.weight(1f)); Icon(Icons.Default.KeyboardArrowRight,"Навыки")
        }
        st.skills.forEachIndexed { index, skill ->
            Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).clickable { go("Навыки") },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Emblem(index)
                Text(skill.title, fontWeight = FontWeight.Medium, fontSize = 15.sp)
                Box(Modifier.weight(1f)) { Meter((skill.score ?: 0) / 100f,listOf(Coral, Mint, Violet)[index]) }
                Text(skill.score?.toString() ?: "—", fontWeight = FontWeight.Bold)
            }
        }
        if (st.skills.any { it.score == null }) TextButton(onClick = { go("Измерения") }) { Text("Уточнить показатели  →") }
    }
    Effects(st,store)
    Panel {
        Link("Восстановление мышц",Icons.Default.Person) { go("Восстановление") }
        val count = Muscle.entries.count { Coach.recovery(s,it,now).first in 2..3 }
        Hint(if (count > 0) "Зон после нагрузки · $count" else "Отдых учитывается в следующем плане")
    }
    if (st.quests.isNotEmpty()) Panel {
        Heading("Задания")
        st.quests.forEach { Text(it) }
    }
}
@Composable fun Effects(st: Stats, store: Store) {
    st.cards.forEach { card ->
        Panel {
            Tag(if (card.active) "Эффект активен" else "Рекомендация")
            Heading(card.title)
            Hint(card.detail)
            if (!card.active) {
                fun act(value: String) = store.dispatch(Action(Kind.EFFECT,value = card.id,option = value))
                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = { act("done") }) { Text("Готово") }
                    TextButton(onClick = { act("later") }) { Text("Позже") }
                    TextButton(onClick = { act("skip") }) { Text("Пропустить") }
                }
            }
        }
    }
}
