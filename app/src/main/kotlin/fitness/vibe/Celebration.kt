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


@Composable fun WinRow(win: Win) {
    Row(horizontalArrangement = Arrangement.spacedBy(13.dp),verticalAlignment = Alignment.CenterVertically) {
        Sprite(win.icon,42.dp)
        Column { Text(win.title,fontWeight = FontWeight.Bold,fontSize = 17.sp); Hint(win.detail) }
    }
}

@Composable private fun Shimmer(progress: Float, modifier: Modifier) {
    if (progress <= 0f || progress >= 1f) return
    Canvas(modifier) {
        val origin = Offset(size.width*.72f,size.height*.38f)
        repeat(30) { n ->
            val theta = n*(2*PI/30)
            val t = (progress*1.25f-(n%5)*.045f).coerceIn(0f,1f)
            val distance = size.minDimension*(.07f+(n%4+3)*.153f)*(1-(1-t)*(1-t))
            val center = origin + Offset(cos(theta).toFloat()*distance,sin(theta).toFloat()*distance + size.height*.28f*t*t)
            val c = listOf(Mint,Color(0xFFFFDB7B),Color.White,Coral,Violet)[n%5].copy(alpha = sin(PI*t).toFloat().coerceIn(0f,1f))
            rotate(n*28f+t*230f,center) {
                drawRoundRect(c,center-Offset(2.dp.toPx(),4.dp.toPx()),Size(4.dp.toPx(),8.dp.toPx()),CornerRadius(3f))
            }
        }
    }
}

@Composable fun RewardStage(s: State, trip: Journey, stats: Stats, before: Stats, a: Session, changes: List<Win>, stop: Boolean) {
    val animate = LocalMotion.current && !stop && a.earnedXp > 0
    val progress = remember(a.id) { Animatable(if (animate) 0f else 1f) }
    var skip by remember(a.id) { mutableStateOf(false) }
    LaunchedEffect(animate,skip,a.id) {
        if (skip || !animate) progress.snapTo(1f)
        else progress.animateTo(1f,tween(1600,easing = LinearEasing))
    }
    val t = progress.value
    val reveal = FastOutSlowInEasing.transform((t*1.65f).coerceIn(0f,1f))
    val leveled = stats.level > before.level
    val achieved = (leveled && !stop && reveal >= .74f)
    val pct = if (leveled) {
        if (reveal < .74f) androidx.compose.ui.util.lerp(before.within.toFloat()/before.need,1f,reveal/.74f)
        else stats.within.toFloat()/stats.need*(reveal-.74f)/.26f
    } else androidx.compose.ui.util.lerp(before.within.toFloat()/before.need,stats.within.toFloat()/stats.need,reveal)
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Night)
        .clickable(enabled = t < 1f, onClickLabel = "Пропустить анимацию") { skip = true }) {
        Vista(trip.scene(s.look.scene),Modifier.matchParentSize())
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(Night.copy(.98f),Night.copy(.61f),Night.copy(.12f)))))
        val pose = !stop && a.earnedXp > 0 && t >= .22f
        Crossfade(pose, Modifier.align(Alignment.BottomEnd).fillMaxWidth(.56f).height(219.dp),
            tween(if (animate && !skip) 200 else 0),label = "Победа") { victory ->
            HeroSprite(Modifier.fillMaxSize(), female = s.look.female ?: (s.profile.male == false),
                celebrate = victory, outfit = trip.outfit(s.look.outfit))
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color.Transparent,.48f to Color.Transparent,1f to Night)))
        Shimmer(t,Modifier.matchParentSize())
        Column(Modifier.padding(19.dp).fillMaxWidth(),verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Tag("Тренировка завершена",Mint)
            Spacer(Modifier.height(20.dp))
            Text("+${(a.earnedXp*reveal).roundToInt()} XP", color = Color.White,
                fontWeight = FontWeight.Black, fontSize = 39.sp, letterSpacing = (-1).sp)
            Text(if (achieved) "Новый уровень!" else Progress.title(stats.level),
                color = if (achieved) Color(0xFFFFD480) else Mint,fontSize = 17.sp,fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(13.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (leveled) "Ур. ${before.level} → ${stats.level}" else "Уровень ${stats.level}",
                    color = Color.White,fontWeight = FontWeight.Bold,modifier = Modifier.weight(1f))
                if (changes.isNotEmpty() && !stop) Sprite(changes.first().icon,34.dp)
                Text(if (stats.level == 100) "${stats.xp} XP" else "${stats.within} / ${stats.need}",
                    color = Color.White,fontSize = 14.sp)
            }
            Box(Modifier.fillMaxWidth().height(9.dp).clip(CircleShape).background(Color.White.copy(.24f))) {
                Box(Modifier.fillMaxWidth(pct.coerceIn(0f,1f)).fillMaxHeight().clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(Mint,Color(0xFFA8FFE2)))))
            }
        }
    }
}

/** Show unscheduled unlocks, e.g. after a rest check, even when there was no workout. */
@Composable fun BoxScope.UnlockNotice(s: State, stats: Stats, now: Long, visible: Boolean) {
    var old by remember(s.epoch) { mutableStateOf(s) }
    var reward by remember(s.epoch) { mutableStateOf<Win?>(null) }
    val context = LocalContext.current
    LaunchedEffect(s.revision,visible) {
        val prev = old
        old = s
        if (!visible) { reward = null; return@LaunchedEffect }
        if (prev == s || prev.history != s.history) return@LaunchedEffect
        val before = journey(prev,now)
        val trip = journey(s,now)
        val newItem = trip.discoveries.find { d -> d.unlocked && before.discoveries.none { it.unlocked && it.title == d.title } }
        val earlier = Progress.stats(prev,now)
        val perk = stats.perks.find { p -> p.score >= p.required && earlier.perks.none { it.id == p.id && it.score >= p.required } }
        val mark = stats.cards.find { c -> c.active && earlier.cards.none { it.active && it.id == c.id } }
        val unlock = when {
            newItem != null -> Win(newItem.icon,newItem.title,"Открыто · ${newItem.category.lowercase()}")
            perk != null -> Win("star",perk.title,"Новый перк · ${perk.skill}")
            stats.level > earlier.level -> Win("xp","Уровень ${stats.level}",Progress.title(stats.level))
            mark != null -> Win(mark.id,mark.title,if (stats.xp > earlier.xp) "+${stats.xp - earlier.xp} XP" else "Эффект активен")
            else -> null
        }
        if (unlock != null) {
            reward = unlock
            feedback(context,s.settings,true)
        }
    }
    LaunchedEffect(reward) { if (reward != null) { delay(3300);reward = null } }
    val item = reward
    val motion = LocalMotion.current
    AnimatedVisibility(visible = item != null && visible,
        modifier = Modifier.align(Alignment.TopCenter).padding(14.dp),
        enter = if (motion) fadeIn() + slideInVertically { -it } else EnterTransition.None,
        exit = if (motion) fadeOut() else ExitTransition.None) {
        if (item != null) Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(23.dp),Night,14.dp)
            .clickable { reward = null }.padding(16.dp),verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Sprite(item.icon,48.dp)
            Column(Modifier.weight(1f)) {
                Text(item.title,color = Color.White,fontWeight = FontWeight.ExtraBold,fontSize = 19.sp)
                Text(item.detail,color = Mint)
            }
            Icon(Icons.Default.Close,"Скрыть",tint = Color.White)
        }
    }
}
