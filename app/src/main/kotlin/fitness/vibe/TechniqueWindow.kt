package fitness.vibe

import android.widget.Toast
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val LocalGuide = staticCompositionLocalOf<(Exercise) -> Unit> { error("GuideHost is missing") }

// Keep the guide outside the workout/rest key. A rest expiring must not dismiss the guide.
@Composable fun GuideHost(s: State, now: Long, content: @Composable () -> Unit) {
    val slot = s.active?.current
    val current = rememberSaveable(s.epoch, slot?.id) { mutableStateOf<String?>(null) }
    val focus = LocalFocusManager.current
    val show = remember(slot?.id,s.epoch,focus) { { e: Exercise -> focus.clearFocus(); current.value = e.id } }
    CompositionLocalProvider(LocalGuide provides show, content = content)
    val id = current.value ?: return
    val e = slot?.exercise?.takeIf { it.id == id } ?: (Coach.catalog + s.custom).find { it.id == id } ?: return
    val timer = s.active?.let {
        when {
            it.pausedAt != 0L -> "Пауза"
            it.restUntil > now -> "Отдых  " + ((it.restUntil - now + 999)/1000).clock()
            it.timerUntil > 0 -> "Таймер  " + it.timerLeft(now).clock()
            else -> it.duration(now).clock()
        }
    }
    key(id) { TechniqueWindow(e, timer) { current.value = null } }
}

@Composable private fun Book(tint: Color) {
    Canvas(Modifier.size(22.dp)) {
        scale(size.width/24f, size.height/24f, Offset.Zero) {
            val p = Path().apply {
                moveTo(12f,6f); quadraticTo(7f,3f,2f,4.5f); lineTo(2f,19f)
                quadraticTo(7f,17.5f,12f,20.5f); quadraticTo(17f,17.5f,22f,19f)
                lineTo(22f,4.5f); quadraticTo(17f,3f,12f,6f); lineTo(12f,20f)
            }
            drawPath(p, tint, style = Stroke(1.9f,cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawLine(tint, Offset(15.5f,9f),Offset(18.5f,8.5f),1.6f,StrokeCap.Round)
            drawLine(tint, Offset(15.5f,12.5f),Offset(18.5f,12f),1.6f,StrokeCap.Round)
        }
    }
}

@Composable fun GuideButton(e: Exercise, compact: Boolean = false) {
    val open = LocalGuide.current
    val color = MaterialTheme.colorScheme.onSecondaryContainer
    Row(Modifier.glass(tint = MaterialTheme.colorScheme.secondaryContainer,lift = 3.dp)
        .clickable(role = Role.Button, onClickLabel = "Открыть технику") { open(e) }
        .semantics { contentDescription = "Техника · ${e.name}" }
        .heightIn(min = 48.dp).padding(horizontal = 13.dp,vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),verticalAlignment = Alignment.CenterVertically) {
        Book(color)
        if (!compact) Text("Техника",color = color,fontWeight = FontWeight.Bold,fontSize = 14.sp)
    }
}

private val stageBrush = Brush.linearGradient(listOf(Color(0xFF32254E),Color(0xFF171D36),Color(0xFF0F3F49)))

@Composable fun GuideThumbnail(e: Exercise, size: Dp = 60.dp) {
    val open = LocalGuide.current
    val code = e.guideKey()
    Box(Modifier.size(size).clip(RoundedCornerShape(17.dp)).background(stageBrush)
        .clickable(role = Role.Button) { open(e) }
        .semantics { contentDescription = "Иллюстрация · ${e.name}" },contentAlignment = Alignment.Center) {
        if (code == null) Book(Mint)
        else {
            // The whole catalog is scrollable. Decode its previews at 150 px instead of 600 px.
            val resources = LocalContext.current.resources
            val preview = remember(code,resources) {
                val options = android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }
                android.graphics.BitmapFactory.decodeResource(resources,guideFrame(code,true),options).asImageBitmap()
            }
            Image(preview,null,Modifier.fillMaxSize())
        }
    }
}

@Composable private fun Plate(code: String, phase: Int, modifier: Modifier, large: Boolean, click: () -> Unit) {
    val title = if (phase == 0) "Старт" else "Движение"
    val ink = if (phase == 0) Mint else Color(0xFFFFBC81)
    Column(modifier.clip(RoundedCornerShape(23.dp)).background(stageBrush)
        .border(1.dp,ink.copy(.34f),RoundedCornerShape(23.dp)).clickable(
            role = Role.Button, onClickLabel = if (large) "Следующий кадр" else "Увеличить",onClick = click)
        .semantics { contentDescription = if (large) "Сменить фазу" else "Увеличить · $title" }) {
        Row(Modifier.fillMaxWidth().padding(start = 13.dp,top = 12.dp,end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(21.dp).background(ink,CircleShape),contentAlignment = Alignment.Center) {
                Text((phase + 1).toString(),fontSize = 13.sp,lineHeight = 16.sp,color = Night,fontWeight = FontWeight.Black)
            }
            Text(title,color = Color.White,fontWeight = FontWeight.Bold,fontSize = 14.sp,modifier = Modifier.weight(1f))
            if (!large) Canvas(Modifier.size(15.dp)) {
                val r = size.width
                val white = Color.White.copy(.8f)
                drawLine(white,Offset(0f,r),Offset(r,r*0f),1.6.dp.toPx())
                drawPath(Path().apply {
                    moveTo(0f,r*.6f);lineTo(0f,r);lineTo(.4f*r,r)
                    moveTo(.6f*r,0f);lineTo(r,0f);lineTo(r,.4f*r)
                },white,style = Stroke(1.65.dp.toPx(),cap = StrokeCap.Round))
            }
        }
        Crossfade(phase, animationSpec = tween(if (LocalMotion.current) 160 else 0),label = "Положение") { step ->
            Image(painterResource(guideFrame(code,step==1)), null, Modifier.fillMaxWidth().aspectRatio(1f))
        }
    }
}

@Composable private fun Instruction(index: Int, text: String) {
    val color = when(index) { 0 -> Mint; 1 -> Color(0xFFFFBA83); else -> Color(0xFFD3BAFF) }
    Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        Box(Modifier.size(25.dp).background(color,CircleShape),contentAlignment = Alignment.Center) {
            Text(listOf("1","2","↩")[index], color = Night, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Text(text,Modifier.weight(1f),fontSize = 15.sp,lineHeight = 20.sp)
    }
}

@Composable private fun SourceLinks(items: List<GuideSource>) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val handler = LocalUriHandler.current
    val context = LocalContext.current
    Column {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { expanded = !expanded }
            .heightIn(min = 48.dp).padding(horizontal = 9.dp),verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Book(lagoon)
            Text("Источники", Modifier.weight(1f),fontWeight = FontWeight.SemiBold)
            Text(items.size.toString(),color = lagoon)
            Icon(if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown, null)
        }
        if (expanded) items.forEachIndexed { index,ref ->
            if (index == 0) Tag("Руководства")
            if (ref.url.contains("pubmed.ncbi.nlm.nih.gov") &&
                items.getOrNull(index-1)?.url?.contains("pubmed.ncbi.nlm.nih.gov") != true) {
                Tag("Исследования по теме")
            }
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) {
                runCatching { handler.openUri(ref.url) }.onFailure {
                    Toast.makeText(context,"Не удалось открыть ссылку",Toast.LENGTH_SHORT).show()
                }
            }.heightIn(min = 48.dp).padding(10.dp),verticalAlignment = Alignment.CenterVertically) {
                Text(ref.label,Modifier.weight(1f),fontSize = 14.sp,color = lagoon)
                Text("↗",color = lagoon,fontSize = 18.sp)
            }
        }
    }
}

@Composable private fun TechniqueWindow(e: Exercise, timer: String?, close: () -> Unit) {
    val original = e.guideKey()
    val bookend = original == "warm" || original == "cool"
    val custom = !bookend && Coach.catalog.none { it.id == e.id }
    var selected by rememberSaveable { mutableStateOf(original) }
    val code = selected
    val guide = code?.let { techniqueGuides[it] }
    var phase by rememberSaveable { mutableIntStateOf(-1) }
    val scroll = rememberScrollState()
    LaunchedEffect(phase >= 0, code) { scroll.scrollTo(0) }
    val up = { if (phase >= 0) phase = -1 else close() }
    Dialog(onDismissRequest = up, properties = DialogProperties(usePlatformDefaultWidth = false,decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize().testTag("guide-window"),color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().widthIn(max = 680.dp).padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),verticalAlignment = Alignment.CenterVertically) {
                    SunsetMark(29.dp)
                    Tag("Техника")
                    Spacer(Modifier.weight(1f))
                    if (timer != null) Text(timer,color = lagoon,fontWeight = FontWeight.Bold,fontSize = 14.sp)
                    GlassButton(Icons.Default.Close,"Закрыть технику",close)
                }
                Column(Modifier.widthIn(max = 600.dp).fillMaxWidth().verticalScroll(scroll).padding(bottom = 26.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(e.name, fontSize = 27.sp,lineHeight = 30.sp,fontWeight = FontWeight.Black,letterSpacing = (-.7).sp)
                        if (!bookend) Hint(listOfNotNull(e.muscle.title,e.gear.title,
                            "Вес на руку".takeIf { e.perHand }).joinToString("   ·   "))
                    }
                    if (custom) {
                        var list by rememberSaveable { mutableStateOf(false) }
                        Panel {
                            Text(e.cue)
                            Box {
                                OutlinedButton(onClick = { list = true }) {
                                    val name = Coach.catalog.firstOrNull { it.id == code }?.name
                                    Text(if (name == null) "Посмотреть пример" else "Пример · $name")
                                }
                                DropdownMenu(list,{ list = false },Modifier.heightIn(max = 320.dp)) {
                                    Coach.catalog.forEach { item ->
                                        DropdownMenuItem(text = { Text(item.name) },onClick = {
                                            selected = item.id; phase = -1; list = false
                                        })
                                    }
                                }
                            }
                        }
                    }
                    if (guide != null) {
                        if (phase == -1) {
                            Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                Plate(code,0,Modifier.weight(1f),false) { phase = 0 }
                                Plate(code,1,Modifier.weight(1f),false) { phase = 1 }
                            }
                            Panel {
                                Instruction(0,guide.setup)
                                Instruction(1,guide.move)
                                Instruction(2,guide.reset)
                            }
                        } else {
                            Plate(code,phase,Modifier.align(Alignment.CenterHorizontally).widthIn(max = 420.dp).fillMaxWidth(),true) { phase = 1-phase }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { phase = -1 }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Оба кадра") }
                                FilledTonalButton(onClick = { phase = 1-phase }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                                    Text(if (phase == 0) "Движение" else "Старт")
                                }
                            }
                            Instruction(phase, if (phase == 0) guide.setup else guide.move)
                            if (phase == 1) Instruction(2,guide.reset)
                        }
                        Panel {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Default.Check, "Проверь",tint = lagoon,modifier = Modifier.size(24.dp))
                                Text(guide.check,fontSize = 15.sp,lineHeight = 20.sp)
                            }
                            HorizontalDivider()
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Default.Info, "Важно",tint = accent,modifier = Modifier.size(24.dp))
                                Text(guide.avoid,fontSize = 15.sp,lineHeight = 20.sp)
                            }
                        }
                        if (!bookend) Hint("При боли остановись. Не задерживай дыхание.")
                        SourceLinks(guide.sources)
                    }
                }
            }
        }
    }
}
