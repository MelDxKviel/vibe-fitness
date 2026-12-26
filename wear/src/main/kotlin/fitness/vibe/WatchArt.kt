package fitness.vibe

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import kotlin.math.*

/** A 220 × 64 landscape, cropped to the upper arc of the display. */
@Composable internal fun Horizon(modifier: Modifier, reveal: Float = 1f, celebrate: Boolean = false) {
    Canvas(modifier) {
        val factor = size.width / 220f
        val h = size.height / 64f
        withTransform({ scale(factor, h, Offset.Zero) }) {
            val violet = Color(0xFF1F112D)
            val dusk = Color(0xFF110F20)
            val sun = Offset(110f, 35f + (1f - reveal) * 10f)
            drawRect(Brush.verticalGradient(listOf(Color(0xFF573287), Color(0xFFD04B89),
                Color(0xFFFF986E), violet, dusk), endY = 62f),
                size = androidx.compose.ui.geometry.Size(220f, 64f))
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFCE6B), Color.Transparent), sun, 57f), 57f, sun)
            clipRect(0f, 0f, 220f, 46f) {
                drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFF1AD), Color(0xFFFF8969)), 10f, 46f), 24f, sun)
            }
            drawLine(Color(0xFFFFBD80), Offset(48f, 46f), Offset(172f, 46f), .7f)
            for (i in 0..5) {
                val x = 110f + 3f * sin(i * 2f)
                val y = 48f + i * 2.4f
                drawLine(Color(0xFFFFB583).copy(alpha = .8f - i * .12f),
                    Offset(x - 20 + i * 3, y), Offset(x + 20 - i * 3, y), 1.2f, StrokeCap.Round)
            }
            fun palm(x: Float, y: Float, span: Float) = translate(x, y) {
                scale(span, span, Offset.Zero) {
                    drawPath(Path().apply {
                        moveTo(0f, 0f); quadraticTo(10f, 16f, 16f, 38f)
                        lineTo(11f, 38f); quadraticTo(8f, 17f, 0f, 0f)
                    }, dusk)
                    for (i in -3..3) {
                        rotate(i * 31f, Offset.Zero) {
                            drawPath(Path().apply {
                                moveTo(0f, 0f); quadraticTo(-6f, -13f, 9f, -20f)
                                quadraticTo(3f, -14f, 4f, -8f); lineTo(2f, -10f)
                                quadraticTo(3f, -7f, 0f, 0f)
                            }, dusk)
                        }
                    }
                }
            }
            palm(162f, 25f, .98f)
            scale(-1f, 1f, Offset(110f, 0f)) { palm(166f, 32f, .8f) }
            val mark = Path().apply {
                moveTo(94f, 22f); lineTo(102f, 22f); lineTo(109f, 36f); lineTo(106f, 43f); close()
                moveTo(106f, 43f); lineTo(117f, 22f); lineTo(126f, 22f); lineTo(114f, 43f); close()
            }
            drawPath(mark, violet)
            drawPath(Path().apply {
                moveTo(104f, 20f); lineTo(116f, 20f); lineTo(114f, 24f); lineTo(106f, 24f); close()
            }, Color.White)
            if (celebrate) for (i in 0..9) {
                val angle = (i - 4.5f) * .28f
                val distance = 25f + reveal * (14f + i % 3 * 4f)
                val p = Offset(110f + sin(angle) * distance, 49f - cos(angle) * distance)
                val r = 1.1f + sin(reveal * PI.toFloat()) * 2.5f
                drawLine(Color.White, p - Offset(r, 0f), p + Offset(r, 0f), 1.2f)
                drawLine(Color.White, p - Offset(0f, r), p + Offset(0f, r), 1.2f)
            }
        }
    }
}
