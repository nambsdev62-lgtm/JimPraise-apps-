package mg.jimpraise.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import mg.jimpraise.core.*

data class Stanza(val label: String, val text: String, val chorus: Boolean)

private val LABEL = Regex("^(fiverenana|chorus|refrain|ref\\.?|verse|couplet|andininy\\s*\\d*|\\d+[.)]?)\\s*:?$", RegexOption.IGNORE_CASE)
private val CHORUS = Regex("^(fiverenana|chorus|refrain|ref\\.?)", RegexOption.IGNORE_CASE)

fun parseStanzas(content: String): List<Stanza> {
    var n = 0
    return content.trim().replace("\r", "").split(Regex("\n\\s*\n")).filter { it.isNotBlank() }.map { block ->
        val lines = block.trim().lines()
        val first = lines.first().trim()
        if (lines.size > 1 && LABEL.matches(first)) {
            val chorus = CHORUS.containsMatchIn(first)
            if (!chorus) n++
            Stanza(first.trimEnd(':'), lines.drop(1).joinToString("\n").trim(), chorus)
        } else { n++; Stanza("$n", block.trim(), false) }
    }
}

@Composable
fun ParoleListScreen(vm: AppVM, nav: NavHostController, s: S, album0: String) {
    val c = vm.catalog
    var q by remember { mutableStateOf("") }
    var album by remember(album0) { mutableStateOf(album0) }
    val x = extra(vm.lang)
    fun isOther(p: Parole) = p.album.isBlank() || c.albums.none { it.id == p.album }
    val shown = c.paroles.sortedBy { it.title.lowercase() }.filter { p ->
        (q.isBlank() || p.title.contains(q, true) || p.content.contains(q, true) || p.author.contains(q, true)) &&
            (album.isEmpty() || (album == "-" && isOther(p)) || p.album == album)
    }
    val albums = c.albums.filter { a -> a.type == "parole" && c.paroles.any { it.album == a.id } }
    Column(Modifier.fillMaxSize()) {
        TopTitle(s.lyrics)
        SearchField(q, { q = it }, s.search)
        if (albums.isNotEmpty() || c.paroles.any { isOther(it) }) LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { AlbumChip(x.allAlbums, album.isEmpty()) { album = "" } }
            items(albums) { a -> AlbumChip(a.title, album == a.id) { album = a.id } }
            if (albums.isNotEmpty() && c.paroles.any { isOther(it) }) item { AlbumChip(s.other, album == "-") { album = "-" } }
        }
        LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (shown.isEmpty()) item { EmptyState(s) }
            items(shown, key = { it.id }) { p ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0x1FFFFFFF))
                        .border(1.dp, Color.White.copy(0.12f), RoundedCornerShape(18.dp)).clickable { nav.go("lyrics/${p.id}") }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Cover("", seedOf(p.id), Modifier.size(62.dp), RoundedCornerShape(14.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.title, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val sub = listOf(p.author, c.albumTitle(p.album, "")).filter { it.isNotBlank() }.joinToString(" • ")
                        if (sub.isNotBlank()) Text(sub, fontSize = 12.sp, color = GoldL, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(p.content.trim().lines().firstOrNull() ?: "", fontSize = 13.sp, color = Color.White.copy(0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (p.id in vm.favs) Icon(Icons.Default.Favorite, null, tint = Gold, modifier = Modifier.size(18.dp))
                    Icon(Icons.Default.ChevronRight, null, tint = Color.White.copy(0.6f))
                }
            }
        }
    }
}

@Composable
fun LyricsScreen(vm: AppVM, nav: NavHostController, s: S, id: String) {
    val p = vm.catalog.paroles.firstOrNull { it.id == id }
    if (p == null) { LaunchedEffect(Unit) { nav.popBackStack() }; return }
    val ctx = LocalContext.current
    var size by remember { mutableFloatStateOf(19f) }
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    val stanzas = remember(p.content) { parseStanzas(p.content) }
    val song = vm.catalog.audios.firstOrNull { it.title.trim().equals(p.title.trim(), true) }
    val album = vm.catalog.albumTitle(p.album, "")
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 30.dp)) {
        item {
            Box(Modifier.fillMaxWidth().height(230.dp)) {
                ArtBackground(seedOf(p.id), Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x66050B22), Color(0xFF050B22)))))
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ nav.popBackStack() }) { Icon(Icons.Default.ArrowBack, null) }
                    Spacer(Modifier.weight(1f))
                    IconButton({ size = (size - 2f).coerceAtLeast(14f) }) { Icon(Icons.Default.TextDecrease, null) }
                    IconButton({ size = (size + 2f).coerceAtMost(40f) }) { Icon(Icons.Default.TextIncrease, null) }
                    IconButton({
                        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(p.title, "${p.title}\n\n${p.content}"))
                        Toast.makeText(ctx, s.copied, Toast.LENGTH_SHORT).show()
                    }) { Icon(Icons.Default.ContentCopy, null) }
                    IconButton({ shareText(ctx, "${p.title}\n\n${p.content}\n\nJIM Praise") }) { Icon(Icons.Default.Share, null) }
                    IconButton({ vm.toggleFav(p.id) }) { Icon(if (p.id in vm.favs) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null, tint = Gold) }
                }
                Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp, vertical = 14.dp)) {
                    if (album.isNotBlank()) Text(album.uppercase(), fontSize = 11.sp, color = Gold, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                    Text(p.title, fontSize = 30.sp, fontWeight = FontWeight.Black, lineHeight = 34.sp)
                    val sub = listOf(p.author, p.info).filter { it.isNotBlank() }.joinToString(" • ")
                    if (sub.isNotBlank()) Text(sub, fontSize = 13.sp, color = GoldL)
                }
            }
        }
        if (song != null) item {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(24.dp)).background(Gold)
                    .clickable { openItem(vm, nav, Kind.AUDIO, song, vm.catalog.audios.sortedByDescending { it.date }) }.padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) { Icon(Icons.Default.Headphones, null, tint = Color(0xFF1B1400)); Spacer(Modifier.width(8.dp)); Text(s.listen, color = Color(0xFF1B1400), fontWeight = FontWeight.Bold) }
        }
        items(stanzas) { st ->
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp))
                    .background(if (st.chorus) Color(0x33F2B640) else Color(0x1FFFFFFF)).height(IntrinsicSize.Min)
            ) {
                Box(Modifier.width(5.dp).fillMaxHeight().background(if (st.chorus) Gold else Color.White.copy(0.25f)))
                Column(Modifier.padding(16.dp)) {
                    Text(st.label.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (st.chorus) Gold else GoldL, letterSpacing = 1.5.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(st.text, fontSize = size.sp, lineHeight = (size * 1.55f).sp, fontWeight = if (st.chorus) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
    }
}
