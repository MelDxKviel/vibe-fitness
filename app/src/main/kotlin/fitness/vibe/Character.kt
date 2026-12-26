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


import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight

/** The same sunset V is used on the launcher, the phone and the watch. */
@Composable fun SunsetMark(size: Dp = 38.dp) {
    Canvas(Modifier.size(size)) {
        scale(this.size.width/40f,this.size.height/40f,Offset.Zero) {
            drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFCF84),Coral,Color(0xFFDC4273)),0f,34f),17f,Offset(20f,17f))
            drawPath(Path().apply {
                moveTo(2f,9f);lineTo(11f,9f);lineTo(20f,24f);lineTo(29f,9f);lineTo(38f,9f)
                lineTo(23f,34f);lineTo(17f,34f);close()
            },Night)
            drawLine(Mint,Offset(9f,36f),Offset(31f,36f),1.6f)
            drawLine(Violet,Offset(14f,39f),Offset(26f,39f),1f)
        }
    }
}

private val sceneNames = listOf("Набережная","Лагуна","Неоновая крыша","Над облаками")
private val outfitNames = listOf("Старт","Прибой","Золото побережья")

@Composable fun CharacterBanner(s: State, stats: Stats, trip: Journey, look: Look, edit: (() -> Unit)? = null) {
    val scene = trip.scene(look.scene)
    val costume = trip.outfit(look.outfit)
    val female = look.female ?: (s.profile.male == false)
    val motion = LocalMotion.current
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Night)
        .then(if (edit != null) Modifier.clickable(onClick = edit) else Modifier)) {
        Crossfade(scene, Modifier.matchParentSize(), tween(if (motion) 430 else 0),label = "Побережье") {
            Vista(it,Modifier.fillMaxSize())
        }
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
            0f to Color(0xE213102D),.32f to Color(0xAD221434),.76f to Color.Transparent)))
        val victory = edit != null && trip.workedToday && s.history.maxByOrNull { it.ended }?.let {
            it.earnedXp > 0 && !it.stop.contains("Боль") && it.stop != "Плохое самочувствие"
        } == true
        Crossfade(Triple(female, costume, victory),Modifier.align(Alignment.BottomEnd)
            .fillMaxWidth(if (victory) .54f else .49f).height(222.dp)
            .padding(end = 4.dp,top = 4.dp),tween(if (motion) 320 else 0),label = "Форма") { (woman, style, pose) ->
            HeroSprite(Modifier.fillMaxSize(),female = woman,celebrate = pose,outfit = style)
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to Color.Transparent,.57f to Color.Transparent,1f to Color(0xF5101129))))
        Column(Modifier.fillMaxWidth(.60f).padding(start = 17.dp, top = 17.dp, bottom = 65.dp)) {
            Row(Modifier.glass(tint = Color(0xBC201B33),lift = 0.dp).padding(horizontal = 10.dp,vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),verticalAlignment = Alignment.CenterVertically) {
                Sprite("xp",21.dp)
                Text("Уровень ${stats.level}",color = Color.White,fontWeight = FontWeight.Bold,fontSize = 14.sp)
            }
            Spacer(Modifier.height(9.dp))
            Text(s.profile.name, color = Color.White, fontWeight = FontWeight.Black,fontSize = 31.sp,
                lineHeight = 34.sp,maxLines = 1,overflow = TextOverflow.Ellipsis)
            Tag(Progress.title(stats.level), Mint)
            if (edit != null) Row(Modifier.heightIn(min = 45.dp),verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Edit,null,Modifier.size(15.dp),tint = Color.White)
                Text("  Мой герой",color = Color.White,fontSize = 14.sp,fontWeight = FontWeight.Medium)
            } else Text(trip.rank, color = Color.White,fontWeight = FontWeight.Bold)
        }
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(17.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (stats.level == 100) "${stats.xp} XP" else "${stats.within} / ${stats.need} XP",
                    color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp,modifier = Modifier.weight(1f))
                if (stats.locked > 0) Text("−${stats.locked} XP",color = Coral)
                else Text(sceneNames[scene],fontSize = 12.sp,color = Color.White.copy(.91f))
            }
            Spacer(Modifier.height(8.dp))
            Meter(stats.within.toFloat()/stats.need,Mint,Color.White.copy(.28f))
        }
    }
}

@Composable fun VibeToday(s: State, now: Long, trip: Journey, store: Store, go: (String) -> Unit) {
    val brief = remember(s,now/60000) { coachBrief(s, now) }
    val ctx = LocalContext.current
    var editing by rememberSaveable { mutableStateOf(false) }
    Panel {
        Row(Modifier.fillMaxWidth().clickable { go("Зал") },verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Sprite(if (!brief.canTrain || trip.workedToday || s.check(now).tired) "rest" else "energy",40.dp)
            Column(Modifier.weight(1f)) {
                Tag("Тренер · ${brief.phase}")
                Text(brief.title,fontWeight = FontWeight.Bold,fontSize = 19.sp)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight,"К плану")
        }
        Hint(brief.message)
        if (!s.away) {
            if (trip.todayCheck == null || editing) {
                Text("Как самочувствие?",fontWeight = FontWeight.Bold)
                fun mark(tired: Boolean) {
                    store.update { checkIn(it,System.currentTimeMillis(),tired) }
                    editing = false
                    feedback(ctx,s.settings,false)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { mark(false) },modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        contentPadding = PaddingValues(6.dp)) { Text("В норме") }
                    OutlinedButton(onClick = { mark(true) },modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        contentPadding = PaddingValues(6.dp)) { Text("Усталость") }
                }
            } else TextButton(onClick = { editing = true }) {
                Text("✓  ${if (s.check(now).tired) "Усталость" else "В норме"}   ·   Изменить")
            }
        }
    }
}

@Composable fun WeekStrip(trip: Journey) {
    Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceBetween) {
        listOf("ПН","ВТ","СР","ЧТ","ПТ","СБ","ВС").forEachIndexed { day,label ->
            val today = trip.today == day
            Column(horizontalAlignment = Alignment.CenterHorizontally,verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(label, color = if (today) accent else ink.copy(.72f), fontSize = 11.sp,fontWeight = FontWeight.Bold)
                Box(Modifier.size(30.dp).clip(CircleShape)
                    .background(if (trip.week[day]) Mint else ink.copy(.07f))
                    .then(if (today) Modifier.border(2.dp,accent,CircleShape) else Modifier),contentAlignment = Alignment.Center) {
                    if (trip.week[day]) Icon(Icons.Default.Check,"$label · тренировка",Modifier.size(19.dp),tint = Night)
                    else Box(Modifier.size(5.dp).clip(CircleShape).background(if (today) accent else ink.copy(.25f)))
                }
            }
        }
    }
}

@Composable fun SeasonCard(trip: Journey, click: () -> Unit) {
    Panel {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = click),verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Tag(trip.rank); Heading("Мой сезон") }
            Text("${trip.weekDays} из ${trip.weekGoal} дн.",color = lagoon,fontWeight = FontWeight.Bold)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight,null)
        }
        WeekStrip(trip)
        trip.next?.let {
            Row(Modifier.fillMaxWidth().clickable(onClick = click),verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Sprite(it.icon,40.dp)
                Column(Modifier.weight(1f)) {
                    Text("Дальше · ${it.title}",fontWeight = FontWeight.Bold)
                    Hint(it.rule)
                }
            }
        }
    }
}

@Composable fun Studio(s: State, stats: Stats, store: Store, now: Long, seasonFirst: Boolean) {
    val trip = remember(s,now/60000) { journey(s,now) }
    var tab by rememberSaveable { mutableIntStateOf(if (seasonFirst) 1 else 0) }
    var female by rememberSaveable { mutableStateOf(s.look.female ?: (s.profile.male == false)) }
    var selectedScene by rememberSaveable { mutableIntStateOf(s.look.scene) }
    var selectedOutfit by rememberSaveable { mutableIntStateOf(s.look.outfit) }
    val context = LocalContext.current
    val current = Look(female,selectedOutfit,selectedScene)
    val saved = current == s.look.copy(female = s.look.female ?: (s.profile.male == false))
    Title("Мой герой")
    ChipRow(listOf("Стиль","Мой сезон","Коллекция"),tab) { tab = it }
    when (tab) {
        0 -> {
            CharacterBanner(s,stats,trip,current)
            Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(false,true).forEach { woman ->
                    val selected = female == woman
                    Row(Modifier.weight(1f).clip(RoundedCornerShape(19.dp)).background(Night)
                        .border(2.dp,if (selected) Mint else Color.Transparent,RoundedCornerShape(19.dp))
                        .clickable { female = woman }.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HeroSprite(Modifier.size(51.dp,66.dp),female = woman,outfit = trip.outfit(selectedOutfit))
                        Text(if (woman) "Она" else "Он",color = Color.White,fontWeight = FontWeight.Bold)
                        if (selected) Icon(Icons.Default.Check,null,Modifier.size(16.dp),tint = Mint)
                    }
                }
            }
            StylePicks(trip,true,selectedOutfit,female) { selectedOutfit = it }
            StylePicks(trip,false,selectedScene,female) { selectedScene = it }
            Primary(if (saved) "Стиль сохранён" else "Сохранить стиль",!saved) {
                store.update { it.copy(look = current) }; feedback(context,s.settings,false)
            }
            Hint("«Авто» выбирает последнее открытие. Внешность не влияет на физические показатели.")
        }
        1 -> {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(25.dp))) {
                Vista(trip.scene(-1),Modifier.matchParentSize())
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Night.copy(.38f),Night.copy(.97f)))))
                Column(Modifier.padding(19.dp),verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Tag("Сезон · ${trip.season}",Mint)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(trip.rank,color = Color.White,fontSize = 25.sp,fontWeight = FontWeight.Black)
                            Text("До ${trip.seasonEnd.format(DateTimeFormatter.ofPattern("d MMMM",java.util.Locale.forLanguageTag("ru")))}",
                                color = Color.White,fontSize = 14.sp)
                        }
                        Sprite("trophy",76.dp)
                    }
                    val n = trip.seasonWeeks.coerceAtMost(trip.seasonGoal)
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        repeat(trip.seasonGoal) { i -> Box(Modifier.weight(1f)) { Meter(if (i < n) 1f else 0f,Mint,Color.White.copy(.27f)) } }
                    }
                    Text(if (n >= trip.seasonGoal) "Кубок в коллекции" else "Активные недели · $n из ${trip.seasonGoal}",color = Color.White)
                }
            }
            Panel {
                Heading("Неделя · ${trip.weekDays} из ${trip.weekGoal} дн.")
                WeekStrip(trip)
                HorizontalDivider()
                Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Triple("calendar","Неделю назад","${trip.previousDays} дн."),
                        Triple("star","Лучшая серия","${trip.bestRun} нед."),
                        Triple("heart","Забота","${trip.careDays} дн.")).forEach { (icon,label,number) ->
                        Column(Modifier.weight(1f),horizontalAlignment = Alignment.CenterHorizontally) {
                            Sprite(icon,32.dp)
                            Text(number,fontWeight = FontWeight.Bold,fontSize = 17.sp)
                            Hint(label)
                        }
                    }
                }
            }
            Panel {
                Heading("Задания")
                if (s.away) Hint("Перерыв. Цели подождут.")
                else {
                    val brief = remember(s,now/60000) { coachBrief(s, now) }
                    Hint(when {
                        trip.todayCheck != null -> "✓ Самочувствие отмечено"
                        trip.workedToday || !brief.canTrain -> "Сегодня · отметь самочувствие и восстановись."
                        else -> "Сегодня · отметь самочувствие перед залом."
                    })
                    Hint(if (trip.weekDays >= trip.weekGoal) "✓ Цель недели достигнута" else "По плану на неделю осталось · ${trip.weekGoal - trip.weekDays} дн.")
                    Hint(if (trip.seasonWeeks >= trip.seasonGoal) "✓ Кубок сезона получен"
                        else "Кубок · тренировки в шести разных неделях. Пропуски не нужно догонять.")
                }
            }
            Primary("Открыть коллекцию") { tab = 2 }
        }
        2 -> {
            Heading("Путь по побережью")
            Hint("Активных недель за всё время · ${trip.activeWeeks}")
            trip.discoveries.forEach { d ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(MaterialTheme.colorScheme.surface)
                    .clickable(enabled = d.unlocked && (d.outfit != null || d.scene != null)) {
                        d.scene?.let { selectedScene = it }; d.outfit?.let { selectedOutfit = it }; tab = 0
                    }.padding(12.dp),verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                    Box(Modifier.size(76.dp,86.dp).clip(RoundedCornerShape(15.dp)).background(Night),contentAlignment = Alignment.Center) {
                        Vista(d.scene ?: trip.scene(-1),Modifier.matchParentSize())
                        d.outfit?.let { HeroSprite(Modifier.fillMaxSize(),female,outfit = it) }
                        if (!d.unlocked) Box(Modifier.matchParentSize().background(Night.copy(.55f)),contentAlignment = Alignment.Center) { Sprite("lock",30.dp) }
                        else if (d.title == trip.discoveries.last().title) Sprite(d.icon,46.dp)
                    }
                    Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Tag(if (d.unlocked) "✓ ${d.category}" else d.category)
                        Text(d.title,fontWeight = FontWeight.Bold)
                        if (!d.unlocked) { Hint(d.rule); Meter(d.progress) }
                    }
                }
            }
            Panel {
                Heading("Кубки сезонов")
                if (trip.trophies.isEmpty()) Hint("Первый кубок откроется за шесть активных недель в одном сезоне.")
                trip.trophies.forEach { label ->
                    Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Sprite("trophy",42.dp); Text(label,fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable private fun StylePicks(trip: Journey, clothing: Boolean, selection: Int, female: Boolean, choose: (Int) -> Unit) {
    val names = if (clothing) outfitNames else sceneNames
    var info by remember { mutableStateOf<Discovery?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (clothing) "Костюм" else "Локация",Modifier.weight(1f),fontWeight = FontWeight.Bold,fontSize = 18.sp)
            FilterChip(selected = selection == -1,onClick = { choose(-1) },label = { Text("Авто") })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            names.forEachIndexed { index,name ->
                val d = trip.discoveries.firstOrNull { (if (clothing) it.outfit else it.scene) == index }
                val open = d?.unlocked != false
                val sel = index == (if (clothing) trip.outfit(selection) else trip.scene(selection))
                Box(Modifier.weight(1f).height(77.dp).clip(RoundedCornerShape(15.dp)).background(Night)
                    .border(2.dp,if (sel) Mint else Color.Transparent,RoundedCornerShape(15.dp))
                    .clickable { if (open) choose(index) else info = d }.semantics { contentDescription = name },
                    contentAlignment = Alignment.Center) {
                    if (clothing) HeroSprite(Modifier.fillMaxSize(),female = female,outfit = index)
                    else Vista(index,Modifier.matchParentSize())
                    if (!open) Box(Modifier.matchParentSize().background(Night.copy(.42f)),contentAlignment = Alignment.Center) { Sprite("lock",28.dp) }
                    if (sel) Icon(Icons.Default.Check,null,Modifier.align(Alignment.TopEnd).padding(5.dp).size(18.dp).background(Night,CircleShape),tint = Mint)
                }
            }
        }
        Hint(names[if (clothing) trip.outfit(selection) else trip.scene(selection)])
    }
    info?.let { item ->
        Choices(item.title,{ info = null }) { Text(item.rule); Meter(item.progress) }
    }
}
