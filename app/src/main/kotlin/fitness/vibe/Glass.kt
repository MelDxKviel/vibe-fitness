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


import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.res.imageResource
import fitness.vibe.app.R

private val items = listOf("strength","energy","flex","star","water","meal","rest","heart",
    "xp","medal","bag","shoe","lock","calendar","shield","trophy")
private val LocalIcons = staticCompositionLocalOf<ImageBitmap> { error("icons") }
private val LocalPortraits = staticCompositionLocalOf<ImageBitmap> { error("art") }
private val LocalOutfits = staticCompositionLocalOf<ImageBitmap> { error("outfits") }
private val LocalVistas = staticCompositionLocalOf<ImageBitmap> { error("vistas") }

@Composable fun Art(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val resources = context.resources
    val sheet = remember { ImageBitmap.imageResource(resources, R.drawable.rewards) }
    val heroes = remember { ImageBitmap.imageResource(resources, R.drawable.athletes) }
    val outfits = remember { ImageBitmap.imageResource(resources, R.drawable.outfits) }
    val vistas = remember { ImageBitmap.imageResource(resources, R.drawable.vistas) }
    CompositionLocalProvider(LocalIcons provides sheet, LocalPortraits provides heroes,
        LocalOutfits provides outfits, LocalVistas provides vistas, content = content)
}

@Composable fun Sprite(id: String, size: Dp = 36.dp) {
    val source = LocalIcons.current
    val i = items.indexOf(id).let { if (it < 0) 3 else it }
    Canvas(Modifier.size(size)) {
        val x = i%4 * source.width/4
        val y = i/4 * source.height/4
        drawImage(source,srcOffset = IntOffset(x,y),srcSize = IntSize(source.width/4,source.height/4),
            dstSize = IntSize(this.size.width.roundToInt(),this.size.height.roundToInt()),filterQuality = FilterQuality.Medium)
    }
}

@Composable fun Vista(index: Int, modifier: Modifier) {
    val art = LocalVistas.current
    Canvas(modifier) {
        val w = art.width / 2
        val h = art.height / 2
        val ratio = max(size.width/(w-4),size.height/(h-4))
        val width = (size.width / ratio).roundToInt().coerceIn(1,w-4)
        val height = (size.height / ratio).roundToInt().coerceIn(1,h-4)
        val src = IntOffset(index % 2 * w + (w-width)/2, index/2 * h + (h-height)/2)
        drawImage(art,srcOffset = src,srcSize = IntSize(width,height),
            dstSize = IntSize(size.width.roundToInt(),size.height.roundToInt()),filterQuality = FilterQuality.Medium)
    }
}

@Composable fun HeroSprite(modifier: Modifier, female: Boolean = false, celebrate: Boolean = false, outfit: Int = 0) {
    val regular = if (outfit == 0) LocalPortraits.current else LocalOutfits.current
    val resources = LocalContext.current.resources
    val source = if (celebrate) remember { ImageBitmap.imageResource(resources, R.drawable.victory) } else regular
    Canvas(modifier) {
        val split = if (celebrate) (source.width*.51f).roundToInt() else source.width/2
        val w = if (female) source.width - split else split
        val rows = when { celebrate -> 3; outfit > 0 -> 2; else -> 1 }
        val row = when { celebrate -> outfit; outfit == 2 -> 1; else -> 0 }
        val stride = source.height / rows
        val h = stride - if (rows > 1) 3 else 0
        val factor = min(size.width/w, size.height/h)
        drawImage(source,srcOffset = IntOffset(if (female) split else 0,row*stride),srcSize = IntSize(w,h),
            dstOffset = IntOffset(((size.width-w*factor)/2).roundToInt(),(size.height-h*factor).roundToInt()),
            dstSize = IntSize((w*factor).roundToInt(),(h*factor).roundToInt()),filterQuality = FilterQuality.Medium)
    }
}

@Composable fun Modifier.glass(shape: Shape = CircleShape, tint: Color? = null, lift: Dp = 10.dp): Modifier {
    val dark = ink.luminance() > .5f
    val base = tint ?: if (dark) Color(0xED29273F) else Color(0xEEFCFAFF)
    val gleam = if (dark) .15f else .68f
    return shadow(lift,shape,clip = false,ambientColor = Color(0xFF42335E),spotColor = Color(0xFF432763))
        .clip(shape).background(base)
        .background(Brush.linearGradient(listOf(Color.White.copy(gleam*.6f),Color.Transparent,
            Violet.copy(.09f),Color.White.copy(gleam*.35f))))
        .border(1.dp,Brush.linearGradient(listOf(Color.White.copy(.8f),Color.White.copy(.12f),
            Violet.copy(.16f),Color.White.copy(.55f))),shape)
}

@Composable fun GlassButton(image: ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).glass(lift = 5.dp).clickable(onClick = onClick),
        contentAlignment = Alignment.Center) { Icon(image,label,Modifier.size(23.dp),tint = ink) }
}

@Composable fun BoxScope.Dock(nav: List<Pair<String,ImageVector>>,route: String, choose: (String) -> Unit) {
    val dark = ink.luminance() > .5f
    val tint = MaterialTheme.colorScheme.background
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(100.dp)
        .background(Brush.verticalGradient(listOf(Color.Transparent, tint.copy(.75f),tint.copy(.94f)))))
    BoxWithConstraints(Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp,vertical = 12.dp)
        .widthIn(max = 480.dp).fillMaxWidth().glass(lift = 15.dp).padding(6.dp)) {
        val slot = maxWidth/nav.size
        val active = nav.indexOfFirst { it.first == route }.coerceAtLeast(0)
        val offset by animateDpAsState(slot*active, if (LocalMotion.current)
            spring(dampingRatio = .8f,stiffness = 460f) else snap(),label = "Вкладка")
        Box(Modifier.matchParentSize().offset { IntOffset(offset.roundToPx(),0) }.wrapContentWidth(Alignment.Start).width(slot)
            .glass(tint = if (dark) Color(0xFF176058) else Color(0xFFB7F6E5),lift = 2.dp))
        Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
            nav.forEach { (name, image) ->
                val selected = name == route
                val color = if (selected) (if (dark) Color.White else Color(0xFF034F45)) else ink.copy(.72f)
                Column(Modifier.weight(1f).clip(CircleShape)
                    .selectable(selected, role = Role.Tab) { choose(name) }.heightIn(min = 60.dp).padding(vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,verticalArrangement = Arrangement.Center) {
                    Icon(image,null,Modifier.size(24.dp),tint = color)
                    Text(name, maxLines = 1,fontSize = 12.sp,lineHeight = 17.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,color = color)
                }
            }
        }
    }
}

@Composable fun StatTiles(stats: Stats, click: () -> Unit) {
    val symbols = listOf("strength","energy","flex")
    Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        stats.skills.forEachIndexed { index, skill ->
            val color = listOf(Coral,Mint,Violet)[index]
            Column(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surface)
                .background(Brush.verticalGradient(listOf(color.copy(.17f),Color.Transparent)))
                .clickable(onClick = click).padding(horizontal = 7.dp,vertical = 13.dp),
                horizontalAlignment = Alignment.CenterHorizontally,verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Sprite(symbols[index],46.dp)
                Text(skill.title,fontSize = 12.sp,lineHeight = 15.sp,letterSpacing = (-.3).sp,
                    fontWeight = FontWeight.SemiBold,textAlign = TextAlign.Center)
                Text(skill.score?.toString() ?: "—",fontWeight = FontWeight.Black,fontSize = 23.sp)
                Box(Modifier.fillMaxWidth(.77f)) { Meter((skill.score ?: 0)/100f,color) }
            }
        }
    }
}
