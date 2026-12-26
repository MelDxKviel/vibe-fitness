package fitness.vibe

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.*
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.*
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


val Coral = Color(0xFFFF805F)
val Mint = Color(0xFF5BE7C9)
val Night = Color(0xFF141226)
val Violet = Color(0xFFAB98FF)
val ink: Color @Composable get() = MaterialTheme.colorScheme.onSurface
val accent: Color @Composable get() = MaterialTheme.colorScheme.primary
val lagoon: Color @Composable get() = MaterialTheme.colorScheme.secondary
val LocalMotion = compositionLocalOf { true }

@Composable fun VibeTheme(settings: Settings, content: @Composable () -> Unit) {
    val dark = settings.theme == 2 || settings.theme == 0 && isSystemInDarkTheme()
    val scheme = if (dark) darkColorScheme(
        background = Color(0xFF100F1E), surface = Color(0xFF1F1D32), onSurface = Color(0xFFF9F7FF),
        onBackground = Color(0xFFF9F7FF), surfaceVariant = Color(0xFF302D46), onSurfaceVariant = Color(0xFFC9C6DE),
        primary = Coral, onPrimary = Night, secondary = Mint, onSecondary = Night,
        secondaryContainer = Color(0xFF184B49), onSecondaryContainer = Mint,
        surfaceContainer = Color(0xFF1B192D), outline = Color(0xFF9993AF)
    ) else lightColorScheme(
        background = Color(0xFFF5F3FA), surface = Color.White, onSurface = Night, onBackground = Night,
        surfaceVariant = Color(0xFFECE8F5), onSurfaceVariant = Color(0xFF58556B),
        primary = Color(0xFFAF3616), onPrimary = Color.White, secondary = Color(0xFF006958),
        secondaryContainer = Color(0xFFC5F6EA), onSecondaryContainer = Color(0xFF005545),
        surfaceContainer = Color.White, outline = Color(0xFF777188)
    )
    CompositionLocalProvider(LocalMotion provides settings.motion) { MaterialTheme(colorScheme = scheme, content = content) }
}

@Composable fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}
@Composable fun Heading(text: String) {
    Text(text, fontSize = 21.sp, letterSpacing = (-0.5).sp, lineHeight = 26.sp, fontWeight = FontWeight.ExtraBold)
}
@Composable fun Title(text: String) {
    Text(text, fontSize = 32.sp, lineHeight = 35.sp, letterSpacing = (-1).sp, fontWeight = FontWeight.Black)
}
@Composable fun Hint(text: String) {
    Text(text, fontSize = 14.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
@Composable fun Tag(text: String, color: Color = lagoon) {
    Text(text.uppercase(), fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp, color = color)
}
@Composable fun Primary(text: String, enabled: Boolean = true, click: () -> Unit) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .965f else 1f,
        if (LocalMotion.current) spring(stiffness = 750f) else snap(),label = "Нажатие")
    val gradient = if (enabled) listOf(Color(0xFFFFB473),Color(0xFFFF8968),Color(0xFFFF7690))
        else listOf(ink.copy(.13f),ink.copy(.13f))
    Row(Modifier.fillMaxWidth().graphicsLayer { scaleX = scale;scaleY = scale }
        .shadow(if (enabled) 9.dp else 0.dp,CircleShape,ambientColor = Coral,spotColor = Color(0xFFDE4373))
        .clip(CircleShape).background(Brush.horizontalGradient(gradient))
        .background(Brush.verticalGradient(0f to Color.White.copy(.36f),.22f to Color.Transparent,1f to Color.Transparent))
        .border(1.dp,Brush.verticalGradient(listOf(Color.White.copy(.7f),Color.Transparent,Color.White.copy(.38f))),CircleShape)
        .clickable(interactionSource = interaction,indication = LocalIndication.current,enabled = enabled,role = Role.Button,onClick = click)
        .heightIn(min = 59.dp).padding(horizontal = 16.dp,vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,verticalAlignment = Alignment.CenterVertically) {
        if (text == "Начать тренировку") { Icon(Icons.Default.PlayArrow,null,tint = Night); Spacer(Modifier.width(6.dp)) }
        Text(text,color = if (enabled) Night else ink.copy(.55f),fontWeight = FontWeight.ExtraBold,
            fontSize = 17.sp,textAlign = TextAlign.Center)
    }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable fun ChipRow(options: List<String>, selected: Int, choose: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        options.forEachIndexed { i, label -> FilterChip(selected == i, onClick = { choose(i) }, label = { Text(label) }) }
    }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable fun <T> Many(items: List<T>, selected: Set<T>, label: (T) -> String, set: (Set<T>) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        items.forEach { item ->
            FilterChip(item in selected, onClick = { set(if (item in selected) selected - item else selected + item) },
                label = { Text(label(item)) }, leadingIcon = if (item in selected) {
                    { Icon(Icons.Default.Check, null, Modifier.size(16.dp)) }
                } else null)
        }
    }
}
@Composable fun Confirm(title: String, detail: String, close: () -> Unit, accept: () -> Unit) {
    AlertDialog(onDismissRequest = close, title = { Heading(title) }, text = { Text(detail) },
        dismissButton = { TextButton(onClick = close) { Text("Отмена") } },
        confirmButton = { TextButton(onClick = { close(); accept() }) { Text("Подтвердить") } })
}
@Composable fun Field(label: String, value: String, numeric: Boolean = false, change: (String) -> Unit) {
    OutlinedTextField(value, onValueChange = { v ->
        if (v.length <= 90 && (!numeric || v.matches(Regex("[0-9]*[.,]?[0-9]*")))) change(v.replaceIfNumber(numeric))
    }, label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(15.dp),
        modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType =
            if (numeric) KeyboardType.Decimal else KeyboardType.Text))
}
private fun String.replaceIfNumber(number: Boolean) = if (number) replace(',', '.') else this

@Composable fun Toggle(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { change(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onCheckedChange = change)
    }
}
@Composable fun Link(label: String, icon: ImageVector, click: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = click)
        .padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(icon, null, tint = lagoon)
        Text(label, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = ink.copy(alpha = .6f))
    }
}
@Composable fun Meter(fraction: Float, color: Color = lagoon, track: Color = ink.copy(.12f)) {
    val amount by animateFloatAsState(fraction.coerceIn(0f,1f), tween(if (LocalMotion.current) 420 else 0), label = "Прогресс")
    Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(track)) {
        Box(Modifier.fillMaxWidth(amount).fillMaxHeight().clip(CircleShape).background(color))
    }
}
fun Double.pretty() = if (this % 1.0 == 0.0) toInt().toString() else "%.2f".format(java.util.Locale.US, this).trimEnd('0').trimEnd('.')
fun Long.clock() = "%02d:%02d".format(this / 60, this % 60)

/** A layered waterfront at sunset. All geometry is in a 360 × 200 design space. */
@Composable fun Coast(modifier: Modifier) {
    Canvas(modifier.clip(RoundedCornerShape(26.dp))) {
        scale(size.width / 360f, size.height / 200f, Offset.Zero) {
            fun rect(c: Color, x: Float, y: Float, w: Float, h: Float) = drawRect(c, Offset(x,y), Size(w,h))
            drawRect(Brush.verticalGradient(listOf(Color(0xFF3A2868), Color(0xFFAD427D),
                Color(0xFFFF775C), Color(0xFFFFC071)), endY = 133f), size = Size(360f,200f))
            val sun = Offset(259f, 93f)
            drawCircle(Brush.radialGradient(listOf(Color(0x66FFBC71),Color.Transparent), sun, 86f), 86f, sun)
            drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFEDAB), Color(0xFFFF9E68)), 44f, 134f), 48f, sun)
            repeat(6) { rect(Color(0xFFFC805F), 209f, 88f + it*7, 101f, 1f + it*.42f) }
            repeat(2) { row ->
                val c = if (row == 0) Color(0xFF87426C) else Color(0xFF493061)
                repeat(34) { i ->
                    val x = i * 12f - 9 + row * 5
                    val h = 6f + (i*37 + row*41)%29 + if (i in 13..17 || i > 24) 23 else 0
                    rect(c,x,136-h,11f,h)
                    if (i % 4 == 0) rect(c,x+3,130-h,4f,9f)
                    repeat(3) { j -> if (i%3 != 0 && h > 23) rect(Color(0xAAFFB784),x+2,141-h+j*6,5f,1f) }
                }
            }
            drawRect(Brush.verticalGradient(listOf(Color(0xFFA14D7C),Color(0xFF271F48)),136f,200f),
                Offset(0f,136f),Size(360f,64f))
            repeat(22) { i -> rect(Color(0x99FFA36A), 221f + i*31%49, 137f+i*2.7f, 6f+(i*17%32), 1.3f) }
            val shade = Color(0xFF201934)
            fun palm(x: Float, y: Float, k: Float) = withTransform({ translate(x,y); scale(k,k,Offset.Zero) }) {
                drawPath(Path().apply {
                    moveTo(0f,0f); quadraticTo(24f,44f,13f,149f); lineTo(27f,149f)
                    quadraticTo(31f,51f,3f,-2f); close()
                },shade)
                listOf(-35f, 1f, 34f, 80f, 131f, 169f, 205f, 240f).forEachIndexed { i, a ->
                    rotate(a, Offset.Zero) {
                        val w = 43f + (i*17%26)
                        drawPath(Path().apply {
                            moveTo(0f,0f); quadraticTo(w*.46f,-26f,w,11f)
                            lineTo(w*.74f,2f); lineTo(w*.68f,-4f); lineTo(w*.70f,1f)
                            lineTo(w*.48f,-2f); lineTo(w*.38f,-7f); lineTo(w*.41f,-2f); close()
                        },shade)
                    }
                }
            }
            palm(321f,57f,1.11f); palm(290f,103f,.68f)
            drawRect(Brush.horizontalGradient(listOf(Color(0xFF201837), Color(0xC4271B42), Color.Transparent), endX = 270f),
                size = Size(360f,200f))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF211931)),104f,200f),size = Size(360f,200f))
        }
    }
}
