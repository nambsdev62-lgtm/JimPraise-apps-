package mg.jimpraise.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import mg.jimpraise.core.*
import okhttp3.Request
import java.io.File

data class Tr(val id: Int, val short: String, val name: String, val rtl: Boolean)
data class Bk(val num: Int, val chapters: Int, val old: Boolean)
data class Verse(val n: Int, val text: String, val heading: String?, val note: String?)
data class Hit(val book: Int, val chapter: Int, val verse: Int, val text: String)
data class AChap(val tr: Int, val book: Int, val ch: Int, val url: String, val url2: String)

/** Bible : texte (6 traductions, base SQLite embarquée) + audio (liens) avec téléchargement hors ligne. */
class BibleStore(private val ctx: Context, private val scope: CoroutineScope) {
    private val dbFile = File(ctx.filesDir, "bible_v1.db")
    private var db: SQLiteDatabase? = null
    private val lock = Mutex()
    var ready by mutableStateOf(false)
    var trs by mutableStateOf<List<Tr>>(emptyList())
    var books by mutableStateOf<List<Bk>>(emptyList())
    private var names: Map<Int, Map<Int, String>> = emptyMap()
    private var audioAll: List<AChap> = emptyList()

    suspend fun init() {
        if (ready) return
        lock.withLock {
            if (ready) return
            withContext(Dispatchers.IO) {
                if (!dbFile.exists() || dbFile.length() < 1_000_000L) {
                    val tmp = File(ctx.filesDir, "bible_tmp.db")
                    ctx.assets.open("bible.db").use { i -> tmp.outputStream().use { o -> i.copyTo(o, 64 * 1024) } }
                    tmp.renameTo(dbFile)
                }
                val d = SQLiteDatabase.openDatabase(dbFile.path, null, SQLiteDatabase.OPEN_READONLY)
                db = d
                val t = ArrayList<Tr>()
                d.rawQuery("select id,short,name,rtl from bible_tr order by ord", null).use { c ->
                    while (c.moveToNext()) t.add(Tr(c.getInt(0), c.getString(1) ?: "", c.getString(2) ?: "", c.getInt(3) == 1))
                }
                val b = ArrayList<Bk>()
                d.rawQuery("select book,chapters from bible_books order by ord", null).use { c ->
                    while (c.moveToNext()) b.add(Bk(c.getInt(0), c.getInt(1), c.getInt(0) <= 390))
                }
                val nm = HashMap<Int, MutableMap<Int, String>>()
                d.rawQuery("select tr,book,name from bible_book_names", null).use { c ->
                    while (c.moveToNext()) nm.getOrPut(c.getInt(0)) { HashMap() }[c.getInt(1)] = c.getString(2) ?: ""
                }
                val a = ArrayList<AChap>()
                d.rawQuery("select tr,book,chapter,url,url2 from bible_audio order by tr,book,chapter", null).use { c ->
                    while (c.moveToNext()) a.add(AChap(c.getInt(0), c.getInt(1), c.getInt(2), c.getString(3) ?: "", c.getString(4) ?: ""))
                }
                names = nm; audioAll = a; trs = t; books = b
            }
            ready = true
        }
    }

    fun bookName(tr: Int, book: Int): String = names[tr]?.get(book) ?: names[1]?.get(book) ?: "Boky $book"

    fun verses(tr: Int, book: Int, ch: Int): List<Verse> {
        val d = db ?: return emptyList()
        val out = ArrayList<Verse>()
        d.rawQuery(
            "select verse,text,heading,note from bible_verses where tr=? and book=? and chapter=? order by verse",
            arrayOf(tr.toString(), book.toString(), ch.toString())
        ).use { c -> while (c.moveToNext()) out.add(Verse(c.getInt(0), c.getString(1) ?: "", c.getString(2), c.getString(3))) }
        return out
    }

    fun search(tr: Int, q: String, limit: Int = 100): List<Hit> {
        val d = db ?: return emptyList()
        val out = ArrayList<Hit>()
        d.rawQuery(
            "select book,chapter,verse,text from bible_verses where tr=? and text like ? order by book,chapter,verse limit ?",
            arrayOf(tr.toString(), "%$q%", limit.toString())
        ).use { c -> while (c.moveToNext()) out.add(Hit(c.getInt(0), c.getInt(1), c.getInt(2), c.getString(3) ?: "")) }
        return out
    }

    fun hasAudio(tr: Int): Boolean = audioAll.any { it.tr == tr }
    fun audioChapters(tr: Int, book: Int): List<AChap> = audioAll.filter { it.tr == tr && it.book == book }

    /* ---- hors ligne ---- */
    private val dir = File(ctx.filesDir, "baiboly/audio").also { it.mkdirs() }
    var tick by mutableIntStateOf(0)
    var busy by mutableStateOf(false)
    var done by mutableIntStateOf(0)
    var total by mutableIntStateOf(0)
    var failed by mutableIntStateOf(0)
    var label by mutableStateOf("")
    private var job: Job? = null

    fun idOf(a: AChap) = "bible-${a.tr}-${a.book}-${a.ch}"
    fun file(a: AChap) = File(dir, "${a.tr}_${a.book}_${a.ch}.mp3")
    fun has(a: AChap): Boolean { if (tick < 0) return false; return file(a).length() > 10_000 }
    fun trShort(tr: Int): String = trs.firstOrNull { it.id == tr }?.short ?: ""
    fun mediaOf(a: AChap, bookName: String): Media = Media(
        id = idOf(a), title = "$bookName ${a.ch}",
        file = if (has(a)) Uri.fromFile(file(a)).toString() else a.url, artist = "Baiboly " + trShort(a.tr)
    )

    private suspend fun fetch(a: AChap): Boolean = withContext(Dispatchers.IO) {
        for (u in listOf(a.url, a.url2).filter { it.isNotBlank() }) {
            val tmp = File(dir, "${a.tr}_${a.book}_${a.ch}.part")
            try {
                Net.http.newCall(Request.Builder().url(u).build()).execute().use { r ->
                    val ct = r.header("Content-Type") ?: ""
                    if (r.isSuccessful && !ct.contains("html")) {
                        r.body!!.byteStream().use { i -> tmp.outputStream().use { o -> i.copyTo(o, 64 * 1024) } }
                        if (tmp.length() > 10_000) { tmp.renameTo(file(a)); return@withContext true }
                    }
                }
            } catch (e: CancellationException) { tmp.delete(); throw e } catch (e: Exception) { }
            tmp.delete()
        }
        false
    }

    fun download(list: List<AChap>, name: String) {
        if (busy) return
        val todo = list.filter { !has(it) }
        if (todo.isEmpty()) return
        busy = true; total = todo.size; done = 0; failed = 0; label = name
        job = scope.launch {
            try {
                for (a in todo) { if (fetch(a)) tick++ else failed++; done++ }
            } finally { busy = false }
        }
    }
    fun cancel() { job?.cancel(); busy = false }
    fun remove(list: List<AChap>) { list.forEach { file(it).delete() }; tick++ }
}

private val VERSE_BLUE = Color(0xFF4DA3FF)
private val CYAN = Brush.horizontalGradient(listOf(Color(0xFF5CE1E6), Color(0xFF22B8CF)))

@Composable
private fun RoundBtn(icon: ImageVector, active: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(46.dp).clip(RoundedCornerShape(16.dp)).background(if (active) Gold else Color(0x99081334))
            .border(1.dp, Color.White.copy(0.18f), RoundedCornerShape(16.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, tint = if (active) Color(0xFF1B1400) else Color.White) }
}

@Composable
fun BaibolyScreen(vm: AppVM, nav: NavHostController, s: S) {
    val b = vm.bible
    val x = extra(vm.lang)
    LaunchedEffect(Unit) { b.init() }
    if (!b.ready) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Gold) }; return }
    var tr by remember { mutableIntStateOf(if (b.trs.any { it.id == vm.store.bibleTr }) vm.store.bibleTr else 1) }
    var book by remember { mutableIntStateOf(if (b.books.any { it.num == vm.store.bibleBook }) vm.store.bibleBook else 400) }
    var chap by remember { mutableIntStateOf(vm.store.bibleChap.coerceAtLeast(1)) }
    var screen by remember { mutableIntStateOf(0) }
    var pickBook by remember { mutableIntStateOf(book) }
    var compare by remember { mutableStateOf(false) }
    var cmpTr by remember { mutableIntStateOf(if (tr == 3) 1 else 3) }
    fun open(t: Int, bk: Int, c: Int) {
        tr = t; book = bk; chap = c; screen = 0
        vm.store.bibleTr = t; vm.store.bibleBook = bk; vm.store.bibleChap = c
    }
    BackHandler(screen != 0) { screen = if (screen == 2) 1 else 0 }
    when (screen) {
        0 -> ReadView(
            vm, nav, x, tr, book, chap, compare, cmpTr,
            onTr = { open(it, book, chap) }, onCmp = { cmpTr = it }, onToggleCompare = { compare = !compare },
            onPick = { screen = 1 }, onSearch = { screen = 3 }, onOpen = { t, bk, c -> open(t, bk, c) }
        )
        1 -> BookPicker(vm, x, tr, onBack = { screen = 0 }, onBook = { pickBook = it; screen = 2 })
        2 -> ChapterPicker(vm, nav, x, tr, pickBook, onBack = { screen = 1 }, onChapter = { c -> open(tr, pickBook, c) })
        else -> SearchView(vm, x, s, tr, onBack = { screen = 0 }, onHit = { h -> open(tr, h.book, h.chapter) })
    }
}

@Composable
private fun ReadView(
    vm: AppVM, nav: NavHostController, x: X, tr: Int, book: Int, chap: Int, compare: Boolean, cmpTr: Int,
    onTr: (Int) -> Unit, onCmp: (Int) -> Unit, onToggleCompare: () -> Unit, onPick: () -> Unit, onSearch: () -> Unit,
    onOpen: (Int, Int, Int) -> Unit
) {
    val b = vm.bible
    val ctx = LocalContext.current
    val clipboard: ClipboardManager = LocalClipboardManager.current
    val trInfo = b.trs.firstOrNull { it.id == tr } ?: b.trs.first()
    var verses by remember { mutableStateOf<List<Verse>>(emptyList()) }
    var cmp by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }
    var fs by remember { mutableFloatStateOf(19f) }
    var sel by remember { mutableStateOf<Verse?>(null) }
    LaunchedEffect(tr, book, chap) { verses = withContext(Dispatchers.IO) { b.verses(tr, book, chap) } }
    LaunchedEffect(compare, cmpTr, book, chap) {
        cmp = if (compare) withContext(Dispatchers.IO) { b.verses(cmpTr, book, chap).associate { it.n to it.text } } else emptyMap()
    }
    val listState = rememberLazyListState()
    LaunchedEffect(tr, book, chap) { listState.scrollToItem(0) }
    val maxCh = b.books.firstOrNull { it.num == book }?.chapters ?: 1
    val bookName = b.bookName(tr, book)
    fun step(d: Int) {
        val bi = b.books.indexOfFirst { it.num == book }
        var nb = book; var nc = chap + d
        if (nc < 1) { if (bi > 0) { nb = b.books[bi - 1].num; nc = b.books[bi - 1].chapters } else nc = 1 }
        else if (nc > maxCh) { if (bi < b.books.size - 1) { nb = b.books[bi + 1].num; nc = 1 } else nc = maxCh }
        onOpen(tr, nb, nc)
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(215.dp).clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))) {
            ArtBackground(book / 10 + tr * 3, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x55081334), Color(0xEE081334)))))
            Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundBtn(Icons.Default.Menu) { onPick() }
                Spacer(Modifier.weight(1f))
                if (b.hasAudio(tr)) RoundBtn(Icons.Default.PlayArrow) { vm.playBibleChapter(tr, book, chap); nav.go("player") }
                RoundBtn(Icons.Default.TextFields) { fs = when { fs < 18f -> 19f; fs < 20f -> 22f; fs < 23f -> 26f; else -> 16f } }
                RoundBtn(Icons.Default.ViewColumn, compare) { onToggleCompare() }
                RoundBtn(Icons.Default.Search) { onSearch() }
            }
            Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 20.dp, vertical = 14.dp)) {
                Row(Modifier.clickable { onPick() }, verticalAlignment = Alignment.CenterVertically) {
                    Text("$bookName $chap", fontSize = 38.sp, fontWeight = FontWeight.Black)
                    Icon(Icons.Default.ArrowDropDown, null, modifier = Modifier.size(38.dp))
                }
                Text(trInfo.name, fontSize = 14.sp, color = Color.White.copy(0.9f))
                Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(3.dp).clip(CircleShape).background(Brush.horizontalGradient(listOf(Gold, Color(0xFF22B8CF)))))
            }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(b.trs) { t ->
                val on = t.id == tr
                Row(
                    Modifier.clip(RoundedCornerShape(24.dp)).then(if (on) Modifier.background(CYAN) else Modifier.background(Color(0xCC0E2A5C)).border(1.dp, Color(0x5522B8CF), RoundedCornerShape(24.dp)))
                        .clickable { onTr(t.id) }.padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (on) { Icon(Icons.Default.Check, null, tint = Color(0xFF062B33), modifier = Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)) }
                    Text(t.short, fontWeight = FontWeight.Bold, color = if (on) Color(0xFF062B33) else Color.White)
                }
            }
        }
        if (compare) LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 6.dp)) {
            item { Text(x.compareWith, fontSize = 12.sp, color = GoldL, modifier = Modifier.padding(end = 4.dp, top = 8.dp)) }
            items(b.trs.filter { it.id != tr }) { t ->
                AlbumChip(t.short, t.id == cmpTr) { onCmp(t.id) }
            }
        }
        CompositionLocalProvider(LocalLayoutDirection provides if (trInfo.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
            LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 20.dp)) {
                items(verses, key = { it.n }) { v ->
                    Column(Modifier.fillMaxWidth().clickable { sel = v }.padding(horizontal = 18.dp, vertical = 7.dp)) {
                        if (!v.heading.isNullOrBlank()) Text(v.heading, color = VERSE_BLUE, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                        Row {
                            Text("${v.n}", color = Gold, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(30.dp).padding(top = 5.dp))
                            Column(Modifier.weight(1f)) {
                                Text(v.text, fontSize = fs.sp, lineHeight = (fs * 1.65f).sp, fontFamily = FontFamily.Serif, textAlign = TextAlign.Justify)
                                if (!v.note.isNullOrBlank()) Text(v.note, fontSize = 12.sp, fontStyle = FontStyle.Italic, color = Color(0xFF9DB0D8), modifier = Modifier.padding(top = 3.dp))
                                val other = cmp[v.n]
                                if (compare && other != null) Text(other, fontSize = (fs - 3f).sp, lineHeight = ((fs - 3f) * 1.5f).sp, color = GoldL, modifier = Modifier.padding(top = 6.dp))
                            }
                        }
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton({ step(-1) }, Modifier.weight(1f)) { Icon(Icons.Default.ChevronLeft, null); Text("−") }
                        Button({ step(1) }, Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color(0xFF1B1400))) {
                            Text("+", fontWeight = FontWeight.Bold); Icon(Icons.Default.ChevronRight, null)
                        }
                    }
                }
            }
        }
    }
    sel?.let { v ->
        val ref = "$bookName $chap:${v.n}"
        val full = "$ref\n${v.text}\n— ${trInfo.short}"
        ModalBottomSheet(onDismissRequest = { sel = null }, containerColor = Navy2) {
            Column(Modifier.padding(horizontal = 22.dp, vertical = 6.dp)) {
                Text(ref, color = Gold, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(v.text, fontFamily = FontFamily.Serif, fontSize = 16.sp, modifier = Modifier.padding(top = 6.dp), maxLines = 6, overflow = TextOverflow.Ellipsis)
            }
            HorizontalDivider(Modifier.padding(vertical = 10.dp), color = Color.White.copy(0.12f))
            SheetRow(Icons.Default.ContentCopy, "Copier") { clipboard.setText(AnnotatedString(full)); sel = null }
            SheetRow(Icons.Default.Share, "Partager") { shareText(ctx, full + "\nJIM Praise"); sel = null }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun BookPicker(vm: AppVM, x: X, tr: Int, onBack: () -> Unit, onBook: (Int) -> Unit) {
    val b = vm.bible
    var old by remember { mutableStateOf(true) }
    LazyVerticalGrid(GridCells.Fixed(3), contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item(span = { GridItemSpan(3) }) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 10.dp)) {
                    IconButton(onBack) { Icon(Icons.Default.ArrowBack, null) }
                    Text(x.baiboly, fontSize = 28.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.width(10.dp))
                    Text(b.trShort(tr), color = Gold, fontWeight = FontWeight.Bold)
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
            val ac = b.audioChapters(tr, bi.num)
            val have = ac.count { b.has(it) }
            Column(
                Modifier.aspectRatio(1.05f).clip(RoundedCornerShape(18.dp))
                    .background(Brush.linearGradient(if (bi.old) listOf(Color(0xFF1A3A8F), Color(0xFF0B1B4D)) else listOf(Color(0xFF5B2A9C), Color(0xFF241046))))
                    .border(1.dp, Gold.copy(0.35f), RoundedCornerShape(18.dp)).clickable { onBook(bi.num) }.padding(10.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(b.bookName(tr, bi.num), fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Column {
                    Text("${bi.chapters} ${x.chapters}", fontSize = 11.sp, color = Color.White.copy(0.75f))
                    if (have > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, null, tint = Gold, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(3.dp)); Text("$have/${ac.size}", fontSize = 11.sp, color = GoldL)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChapterPicker(vm: AppVM, nav: NavHostController, x: X, tr: Int, book: Int, onBack: () -> Unit, onChapter: (Int) -> Unit) {
    val b = vm.bible
    val bk = b.books.firstOrNull { it.num == book } ?: return
    val ac = b.audioChapters(tr, book)
    val have = ac.count { b.has(it) }
    val name = b.bookName(tr, book)
    val playingId = vm.audio.current?.id
    val failTxt = if (b.failed > 0) " (!" + b.failed + ")" else ""
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.Default.ArrowBack, null) }
            Column {
                Text(name, fontSize = 26.sp, fontWeight = FontWeight.Black)
                Text("${bk.chapters} ${x.chapters} • ${if (bk.old) x.oldT else x.newT} • ${b.trShort(tr)}", fontSize = 12.sp, color = GoldL)
            }
        }
        if (ac.isNotEmpty()) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    { vm.playBibleChapter(tr, book, 1); nav.go("player") }, Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color(0xFF1B1400))
                ) { Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.width(4.dp)); Text(x.listenBook, fontWeight = FontWeight.Bold, maxLines = 1, fontSize = 13.sp) }
                if (have == ac.size) OutlinedButton({ b.remove(ac) }, Modifier.weight(1f)) {
                    Icon(Icons.Default.DeleteOutline, null, tint = Gold); Spacer(Modifier.width(4.dp)); Text(x.removeOff, maxLines = 1, fontSize = 12.sp)
                } else OutlinedButton({ b.download(ac, name) }, Modifier.weight(1f), enabled = !b.busy) {
                    Icon(Icons.Default.Download, null, tint = Gold); Spacer(Modifier.width(4.dp)); Text("${x.dlBook} ($have/${ac.size})", maxLines = 1, fontSize = 12.sp)
                }
            }
            if (have == ac.size) Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CheckCircle, null, tint = Gold, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text(x.offline, fontSize = 12.sp, color = GoldL)
            }
        }
        if (b.busy) Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${x.downloading} ${b.label} • ${b.done}/${b.total}$failTxt", fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text(x.cancel, color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { b.cancel() })
            }
            LinearProgressIndicator({ b.done.toFloat() / b.total.coerceAtLeast(1) }, Modifier.fillMaxWidth().padding(top = 4.dp), color = Gold)
        }
        LazyVerticalGrid(GridCells.Fixed(5), contentPadding = PaddingValues(14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items((1..bk.chapters).toList()) { c ->
                val a = ac.firstOrNull { it.ch == c }
                val on = a != null && playingId == b.idOf(a)
                val off = a != null && b.has(a)
                Box(
                    Modifier.aspectRatio(1f).clip(RoundedCornerShape(14.dp))
                        .background(if (on) Gold else Color(0x33FFFFFF))
                        .border(1.dp, if (off) Gold else Color.White.copy(0.15f), RoundedCornerShape(14.dp))
                        .clickable { onChapter(c) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("$c", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = if (on) Color(0xFF1B1400) else Color.White)
                    if (off) Icon(Icons.Default.CheckCircle, null, tint = if (on) Color(0xFF1B1400) else Gold, modifier = Modifier.align(Alignment.BottomEnd).padding(3.dp).size(11.dp))
                }
            }
        }
    }
}

@Composable
private fun SearchView(vm: AppVM, x: X, s: S, tr: Int, onBack: () -> Unit, onHit: (Hit) -> Unit) {
    val b = vm.bible
    var q by remember { mutableStateOf("") }
    var res by remember { mutableStateOf<List<Hit>>(emptyList()) }
    LaunchedEffect(q, tr) {
        delay(350)
        res = if (q.trim().length >= 3) withContext(Dispatchers.IO) { b.search(tr, q.trim()) } else emptyList()
    }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            IconButton(onBack) { Icon(Icons.Default.ArrowBack, null) }
            Text(s.search + " • " + b.trShort(tr), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        SearchField(q, { q = it }, x.searchHint)
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
            if (res.isEmpty() && q.trim().length >= 3) item { Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { Text(x.noResult, color = Color.White.copy(0.6f)) } }
            items(res) { h ->
                Column(Modifier.fillMaxWidth().clickable { onHit(h) }.padding(horizontal = 18.dp, vertical = 8.dp)) {
                    Text("${b.bookName(tr, h.book)} ${h.chapter}:${h.verse}", color = Gold, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(h.text, fontFamily = FontFamily.Serif, fontSize = 16.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                HorizontalDivider(color = Color.White.copy(0.08f))
            }
        }
    }
}
