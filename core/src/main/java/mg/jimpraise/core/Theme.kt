package mg.jimpraise.core

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Navy = Color(0xFF081334)
val Navy2 = Color(0xFF10245C)
val Navy3 = Color(0xFF050B22)
val CardBg = Color(0xFF13285F)
val Gold = Color(0xFFF2B640)
val GoldL = Color(0xFFFFDE91)
val BgBrush = Brush.verticalGradient(listOf(Color(0xFF0D2260), Navy, Navy3))
val GoldBrush = Brush.horizontalGradient(listOf(Color(0xFFFFDE91), Color(0xFFEFA81C)))

private val JimTypography = Typography(
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 26.sp, letterSpacing = 0.2.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = 0.2.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 17.sp, letterSpacing = 0.2.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp, letterSpacing = 0.2.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.2.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, letterSpacing = 0.4.sp)
)

@Composable
fun JimTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Gold, onPrimary = Color(0xFF1B1400), secondary = GoldL, background = Navy, onBackground = Color.White,
            surface = CardBg, onSurface = Color.White, surfaceVariant = Navy2, onSurfaceVariant = Color(0xFFC9D3F0),
            outline = Color(0x55FFFFFF), surfaceContainerHigh = Navy2, surfaceContainer = Navy2
        ),
        typography = JimTypography,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(28.dp)
        )
    ) {
        CompositionLocalProvider(LocalContentColor provides Color.White) { content() }
    }
}

@Composable
fun Logo(size: TextUnit = 34.sp) {
    val h = size.value.dp
    Column(Modifier.width(IntrinsicSize.Max)) {
        Box(Modifier.fillMaxWidth().height(h * 0.95f)) {
            Canvas(Modifier.fillMaxSize()) {
                val w = this.size.width; val ht = this.size.height
                for (i in 0 until 5) {
                    val y = ht * 0.55f + i * ht * 0.06f
                    val p = Path().apply { moveTo(0f, y + ht * 0.25f); quadraticBezierTo(w * 0.5f, y - ht * 0.75f, w, y + ht * 0.15f) }
                    drawPath(p, Gold.copy(alpha = 0.55f), style = Stroke(width = 1.3.dp.toPx()))
                }
            }
            Icon(Icons.Default.MusicNote, null, tint = Gold, modifier = Modifier.align(Alignment.TopCenter).size(h * 0.95f))
            Text("♪", color = GoldL, fontSize = size * 0.7f, modifier = Modifier.align(Alignment.TopStart).padding(start = h * 1.1f, top = h * 0.25f))
            Text("♫", color = GoldL, fontSize = size * 0.6f, modifier = Modifier.align(Alignment.TopEnd).padding(end = h * 0.9f, top = h * 0.05f))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("JIM", fontWeight = FontWeight.Black, fontSize = size * 1.15f, color = Color.White)
            Spacer(Modifier.width(6.dp))
            Text("Praise", fontFamily = FontFamily.Cursive, fontStyle = FontStyle.Italic, fontSize = size * 1.4f, color = Gold)
        }
        Canvas(Modifier.fillMaxWidth().height(10.dp)) {
            val p = Path().apply { moveTo(0f, this@Canvas.size.height * 0.9f); quadraticBezierTo(this@Canvas.size.width * 0.5f, -this@Canvas.size.height * 0.6f, this@Canvas.size.width, this@Canvas.size.height * 0.5f) }
            drawPath(p, GoldBrush, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}
