package mg.jimpraise.core

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Navy = Color(0xFF071641)
val Navy2 = Color(0xFF0E2A6B)
val Navy3 = Color(0xFF050E2B)
val CardBg = Color(0xFF12275E)
val Gold = Color(0xFFF7B731)
val GoldL = Color(0xFFFFD97A)
val BgBrush = Brush.verticalGradient(listOf(Color(0xFF0B1F5C), Navy, Navy3))
val GoldBrush = Brush.horizontalGradient(listOf(Color(0xFFFFD97A), Color(0xFFF2A81D)))

@Composable
fun JimTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Gold, onPrimary = Color(0xFF1B1400), secondary = GoldL, background = Navy, onBackground = Color.White,
            surface = CardBg, onSurface = Color.White, surfaceVariant = Navy2, onSurfaceVariant = Color(0xFFC9D3F0),
            surfaceContainerHigh = Navy2, surfaceContainer = Navy2
        ),
        content = content
    )
}

@Composable
fun Logo(size: TextUnit = 34.sp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.MusicNote, null, tint = Gold, modifier = Modifier.size((size.value * 1.05f).dp))
        Text("JIM", fontWeight = FontWeight.Black, fontSize = size, color = Color.White)
        Spacer(Modifier.width(6.dp))
        Text("Praise", fontFamily = FontFamily.Cursive, fontStyle = FontStyle.Italic, fontSize = size * 1.25f, color = Gold)
    }
}
