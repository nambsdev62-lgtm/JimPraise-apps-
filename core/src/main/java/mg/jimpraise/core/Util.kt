package mg.jimpraise.core

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun newId(): String = java.lang.Long.toString(System.currentTimeMillis(), 36) + (100..999).random().toString(36)
fun seedOf(s: String): Int = s.hashCode()
fun fmtTime(ms: Long): String {
    if (ms <= 0) return "0:00"
    val t = ms / 1000; val h = t / 3600; val m = (t % 3600) / 60; val s = t % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
fun fmtDate(ms: Long): String = if (ms <= 0) "" else SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(ms))
fun fmtSize(b: Long): String = when {
    b <= 0 -> ""
    b < 1_048_576 -> "${b / 1024} Ko"
    else -> "%.1f Mo".format(b / 1048576.0)
}
/** Photos de fond optionnelles : déposez bg_1.jpg, bg_2.jpg ... dans res/drawable-nodpi de l'appli. */
fun findBgs(ctx: Context): List<Int> =
    (1..30).map { ctx.resources.getIdentifier("bg_$it", "drawable", ctx.packageName) }.filter { it != 0 }
