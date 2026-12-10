package mg.jimpraise.core

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

private val palettes = listOf(
    listOf(Color(0xFF1B1464), Color(0xFFB5367A), Color(0xFFFF9A3C)),
    listOf(Color(0xFF0B1F5C), Color(0xFF2F6FDB), Color(0xFFFFC857)),
    listOf(Color(0xFF0F3D2E), Color(0xFF3E8E5A), Color(0xFFFFE08A)),
    listOf(Color(0xFF2A0F55), Color(0xFF8E2DE2), Color(0xFFFF6FD8)),
    listOf(Color(0xFF3A0F0F), Color(0xFFD2452B), Color(0xFFFFD27A)),
    listOf(Color(0xFF04283A), Color(0xFF1E88A8), Color(0xFFBFF0FF))
)
private fun fr(x: Float): Float = x - floor(x)

/**
 * Fond artistique : si des photos bg_N existent dans les ressources elles sont utilisées (effet zoom lent),
 * sinon une scène (lever de soleil, rayons, montagnes, croix, lumières) est dessinée, différente pour chaque seed.
 */
@Composable
fun ArtBackground(seed: Int, modifier: Modifier = Modifier.fillMaxSize(), animated: Boolean = false) {
    val ctx = LocalContext.current
    val bgs = remember { findBgs(ctx) }
    val t: Float = if (animated) {
        val tr = rememberInfiniteTransition(label = "art")
        tr.animateFloat(0f, 1f, infiniteRepeatable(tween(16000, easing = LinearEasing)), label = "t").value
    } else 0.25f
    val pick = if (bgs.isEmpty()) -1 else Math.floorMod(seed, bgs.size + 1)
    if (pick in bgs.indices) {
        Image(
            painterResource(bgs[pick]), null,
            modifier.graphicsLayer { val z = 1f + 0.12f * t; scaleX = z; scaleY = z },
            contentScale = ContentScale.Crop
        )
    } else {
        val p = palettes[Math.floorMod(seed, palettes.size)]
        Canvas(modifier) {
            val w = size.width; val h = size.height
            drawRect(Brush.verticalGradient(listOf(p[0], p[1], p[2]), startY = 0f, endY = h))
            val sx = w * (0.28f + 0.44f * fr(seed * 0.0137f)); val sy = h * 0.66f
            val r = min(w, h) * 0.6f * (1f + 0.06f * sin(t * 2f * PI.toFloat()))
            drawCircle(
                Brush.radialGradient(listOf(Color.White.copy(0.95f), p[2].copy(0.55f), Color.Transparent), Offset(sx, sy), r),
                radius = r, center = Offset(sx, sy)
            )
            for (i in 0 until 9) {
                val a = (i * 40f + t * 40f) * (PI.toFloat() / 180f); val len = h * 1.3f; val sp = 0.05f
                val path = Path().apply {
                    moveTo(sx, sy)
                    lineTo(sx + cos(a - sp) * len, sy + sin(a - sp) * len)
                    lineTo(sx + cos(a + sp) * len, sy + sin(a + sp) * len)
                    close()
                }
                drawPath(path, Color.White.copy(alpha = 0.055f))
            }
            if (seed % 2 == 0) {
                val cx = w * 0.8f; val cy = h * 0.76f
                drawRect(Color.Black.copy(0.85f), Offset(cx - w * 0.006f, cy - h * 0.1f), Size(w * 0.012f, h * 0.1f))
                drawRect(Color.Black.copy(0.85f), Offset(cx - w * 0.03f, cy - h * 0.085f), Size(w * 0.06f, h * 0.012f))
            }
            fun ridge(base: Float, amp: Float, col: Color, k: Int) {
                val path = Path(); path.moveTo(0f, h)
                val n = 12
                for (i in 0..n) path.lineTo(w * i / n, base - amp * (0.5f + 0.5f * sin(i * 1.3f + k * 2f + (seed % 7))))
                path.lineTo(w, h); path.close(); drawPath(path, col)
            }
            ridge(h * 0.74f, h * 0.08f, Color.Black.copy(0.35f), 1)
            ridge(h * 0.82f, h * 0.07f, Color.Black.copy(0.55f), 2)
            ridge(h * 0.91f, h * 0.05f, Color.Black.copy(0.78f), 3)
            for (i in 0 until 16) {
                val x = w * fr(i * 0.173f + fr(seed * 0.01f))
                val y = h * (1f - fr(i * 0.311f + t * (1 + i % 3)))
                val rr = w * (0.012f + 0.03f * fr(i * 0.37f))
                drawCircle(Color.White.copy(alpha = 0.06f + 0.12f * fr(i * 0.53f)), rr, Offset(x, y))
            }
        }
    }
}

/** Fond général de l'appli : la photo bg_1 (si présente) assombrie par un dégradé, sinon le dégradé bleu nuit. */
@Composable
fun AppBackdrop(modifier: Modifier = Modifier.fillMaxSize()) {
    val ctx = LocalContext.current
    val bgs = remember { findBgs(ctx) }
    androidx.compose.foundation.layout.Box(modifier) {
        if (bgs.isNotEmpty()) {
            Image(painterResource(bgs[0]), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = androidx.compose.ui.Alignment.TopCenter)
            androidx.compose.foundation.layout.Box(
                Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x99081334), Color(0xCC081334), Color(0xF2050B22))))
            )
        } else {
            androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(BgBrush))
        }
    }
}
