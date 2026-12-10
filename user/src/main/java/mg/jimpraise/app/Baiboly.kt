package mg.jimpraise.app

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mg.jimpraise.core.*
import okhttp3.Request
import java.io.File

data class Chap(val book: String, val bookNum: Int, val n: Int, val url: String, val url2: String)
data class BookInfo(val name: String, val num: Int, val count: Int, val old: Boolean)

/** Bible audio MG 65 : liste (assets/baiboly_mg65.csv), téléchargement hors ligne dans le stockage de l'appli. */
class BibleStore(private val ctx: Context, private val scope: CoroutineScope) {
    val chapters: List<Chap> = try {
        ctx.assets.open("baiboly_mg65.csv").bufferedReader().readLines().drop(1).mapNotNull { l ->
            val p = l.split(",")
            if (p.size < 5) null else Chap(p[0].trim(), p[4].trim().toIntOrNull() ?: 0, p[1].trim().toIntOrNull() ?: 0, p[2].trim(), p[3].trim())
        }.sortedWith(compareBy({ it.bookNum }, { it.n }))
    } catch (e: Exception) { emptyList() }

    val books: List<BookInfo> = chapters.groupBy { it.bookNum }
        .map { (num, l) -> BookInfo(l.first().book, num, l.size, num <= 390) }.sortedBy { it.num }

    private val dir = File(ctx.filesDir, "baiboly/mg65").also { it.mkdirs() }
    var tick by mutableIntStateOf(0)
    var busy by mutableStateOf(false)
    var done by mutableIntStateOf(0)
    var total by mutableIntStateOf(0)
    var failed by mutableIntStateOf(0)
    var label by mutableStateOf("")
    private var job: Job? = null

    fun file(c: Chap) = File(dir, "${c.bookNum}_${c.n}.mp3")
    fun has(c: Chap): Boolean { if (tick < 0) return false; return file(c).length() > 10_000 }
    fun mediaOf(c: Chap): Media = Media(
        id = "bible-${c.bookNum}-${c.n}", title = "${c.book} ${c.n}",
        file = if (has(c)) Uri.fromFile(file(c)).toString() else c.url, artist = "Baiboly MG 65"
    )

    private suspend fun fetch(c: Chap): Boolean = withContext(Dispatchers.IO) {
        for (u in listOf(c.url, c.url2).filter { it.isNotBlank() }) {
            val tmp = File(dir, "${c.bookNum}_${c.n}.part")
            try {
                Net.http.newCall(Request.Builder().url(u).build()).execute().use { r ->
                    val ct = r.header("Content-Type") ?: ""
                    if (r.isSuccessful && !ct.contains("html")) {
                        r.body!!.byteStream().use { i -> tmp.outputStream().use { o -> i.copyTo(o, 64 * 1024) } }
                        if (tmp.length() > 10_000) { tmp.renameTo(file(c)); return@withContext true }
                    }
                }
            } catch (e: CancellationException) { tmp.delete(); throw e } catch (e: Exception) { }
            tmp.delete()
        }
        false
    }

    fun download(list: List<Chap>, name: String) {
        if (busy) return
        val todo = list.filter { !has(it) }
        if (todo.isEmpty()) return
        busy = true; total = todo.size; done = 0; failed = 0; label = name
        job = scope.launch {
            try {
                for (c in todo) { if (fetch(c)) tick++ else failed++; done++ }
            } finally { busy = false }
        }
    }
    fun cancel() { job?.cancel(); busy = false }
    fun remove(list: List<Chap>) { list.forEach { file(it).delete() }; tick++ }
}

@Composable
fun BaibolyScreen(vm: AppVM, nav: NavHostController, s: S) {
    val x = extra(vm.lang)
    val b = vm.bible
    var bookNum by remember { mutableIntStateOf(0) }
    var old by remember { mutableStateOf(true) }
    BackHandler(bookNum != 0) { bookNum = 0 }
    val book = b.books.firstOrNull { it.num == bookNum }
    if (book != null) { ChaptersView(vm, nav, x, book) { bookNum = 0 }; return }

    val last = vm.store.lastBible.split("|")
    val lastChap = if (last.size == 2) b.chapters.firstOrNull { it.bookNum == last[0].toIntOrNull() && it.n == last[1].toIntOrNull() } else null
    LazyVerticalGrid(GridCells.Fixed(3), contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item(span = { GridItemSpan(3) }) {
            Column {
                Row(Modifier.padding(top = 4.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(54.dp).clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(listOf(Color(0xFFFFDE91), Color(0xFFD08A10)))), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.AutoStories, null, tint = Color(0xFF1B1400), modifier = Modifier.size(32.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(x.baiboly, fontSize = 30.sp, fontWeight = FontWeight.Black)
                        Text(x.bibleSub, fontSize = 13.sp, color = GoldL)
                    }
                }
                if (lastChap != null) Row(
                    Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(18.dp))
                        .background(Brush.horizontalGradient(listOf(Color(0xFF7A5A12), Color(0xFF2A1F06)))).border(1.dp, Gold.copy(0.6f), RoundedCornerShape(18.dp))
                        .clickable {
                            vm.playBible(lastChap.bookNum, b.chapters.filter { it.bookNum == lastChap.bookNum }.indexOfFirst { it.n == lastChap.n }); nav.go("player")
                        }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.PlayCircle, null, tint = Gold, modifier = Modifier.size(38.dp))
                    Spacer(Modifier.width(12.dp))
                    Column { Text(x.resume, fontSize = 12.sp, color = GoldL); Text("${lastChap.book} ${lastChap.n}", fontSize = 19.sp, fontWeight = FontWeight.Bold) }
                }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color(0x33FFFFFF)).padding(4.dp)) {
                    listOf(true to x.oldT, false to x.newT).forEach { (flag, label) ->
                        Text(
                            label, Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(if (old == flag) Gold else Color.Transparent)
                                .clickable { old = flag }.padding(vertical = 9.dp),
                            textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                            color = if (old == flag) Color(0xFF1B1400) else Color.White
                        )
                    }
                }
            }
        }
        items(b.books.filter { it.old == old }, key = { it.num }) { bi ->
            val have = b.chapters.count { it.bookNum == bi.num && b.has(it) }
            Column(
                Modifier.aspectRatio(1.05f).clip(RoundedCornerShape(18.dp))
                    .background(Brush.linearGradient(if (bi.old) listOf(Color(0xFF1A3A8F), Color(0xFF0B1B4D)) else listOf(Color(0xFF5B2A9C), Color(0xFF241046))))
                    .border(1.dp, Gold.copy(0.35f), RoundedCornerShape(18.dp)).clickable { bookNum = bi.num }.padding(10.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(bi.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Column {
                    Text("${bi.count} ${x.chapters}", fontSize = 11.sp, color = Color.White.copy(0.75f))
                    if (have > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, null, tint = Gold, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(3.dp)); Text("$have/${bi.count}", fontSize = 11.sp, color = GoldL)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChaptersView(vm: AppVM, nav: NavHostController, x: X, book: BookInfo, onBack: () -> Unit) {
    val b = vm.bible
    val chs = b.chapters.filter { it.bookNum == book.num }
    val have = chs.count { b.has(it) }
    val playingId = vm.audio.current?.id
    val failTxt = if (b.failed > 0) " (!" + b.failed + ")" else ""
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.Default.ArrowBack, null) }
            Column {
                Text(book.name, fontSize = 26.sp, fontWeight = FontWeight.Black)
                Text("${chs.size} ${x.chapters} • ${if (book.old) x.oldT else x.newT}", fontSize = 12.sp, color = GoldL)
            }
        }
        Row(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                { vm.playBible(book.num, 0); nav.go("player") }, Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color(0xFF1B1400))
            ) { Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.width(4.dp)); Text(x.listenBook, fontWeight = FontWeight.Bold, maxLines = 1, fontSize = 13.sp) }
            if (have == chs.size) OutlinedButton({ b.remove(chs) }, Modifier.weight(1f)) {
                Icon(Icons.Default.DeleteOutline, null, tint = Gold); Spacer(Modifier.width(4.dp)); Text(x.removeOff, maxLines = 1, fontSize = 12.sp)
            } else OutlinedButton({ b.download(chs, book.name) }, Modifier.weight(1f), enabled = !b.busy) {
                Icon(Icons.Default.Download, null, tint = Gold); Spacer(Modifier.width(4.dp)); Text("${x.dlBook} ($have/${chs.size})", maxLines = 1, fontSize = 12.sp)
            }
        }
        if (have == chs.size) Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.CheckCircle, null, tint = Gold, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text(x.offline, fontSize = 12.sp, color = GoldL)
        }
        if (b.busy) Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${x.downloading} ${b.label} • ${b.done}/${b.total}$failTxt", fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text(x.cancel, color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { b.cancel() })
            }
            LinearProgressIndicator({ b.done.toFloat() / b.total.coerceAtLeast(1) }, Modifier.fillMaxWidth().padding(top = 4.dp), color = Gold)
        }
        LazyVerticalGrid(GridCells.Fixed(5), contentPadding = PaddingValues(14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(chs, key = { _, c -> c.n }) { i, c ->
                val on = playingId == "bible-${c.bookNum}-${c.n}"
                val off = b.has(c)
                Box(
                    Modifier.aspectRatio(1f).clip(RoundedCornerShape(14.dp))
                        .background(if (on) Gold else Color(0x33FFFFFF))
                        .border(1.dp, if (off) Gold else Color.White.copy(0.15f), RoundedCornerShape(14.dp))
                        .clickable { vm.playBible(book.num, i); nav.go("player") },
                    contentAlignment = Alignment.Center
                ) {
                    Text("${c.n}", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = if (on) Color(0xFF1B1400) else Color.White)
                    if (off) Icon(Icons.Default.CheckCircle, null, tint = if (on) Color(0xFF1B1400) else Gold, modifier = Modifier.align(Alignment.BottomEnd).padding(3.dp).size(11.dp))
                }
            }
        }
    }
}
