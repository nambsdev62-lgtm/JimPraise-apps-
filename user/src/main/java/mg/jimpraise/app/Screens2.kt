package mg.jimpraise.app

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import mg.jimpraise.core.*

fun Context.findActivity(): Activity? {
    var c: Context = this
    while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
    return null
}

/* ---------------------------------------------------------------- Langue */
@Composable
private fun Flag(code: String) {
    Box(Modifier.size(44.dp).clip(CircleShape).border(1.dp, Color.White.copy(0.5f), CircleShape)) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            when (code) {
                "mg" -> {
                    drawRect(Color.White, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Size(w * 0.33f, h))
                    drawRect(Color(0xFFFC3D32), androidx.compose.ui.geometry.Offset(w * 0.33f, 0f), androidx.compose.ui.geometry.Size(w * 0.67f, h / 2))
                    drawRect(Color(0xFF3FA040), androidx.compose.ui.geometry.Offset(w * 0.33f, h / 2), androidx.compose.ui.geometry.Size(w * 0.67f, h / 2))
                }
                "fr" -> {
                    drawRect(Color(0xFF1F3FA8), androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Size(w / 3, h))
                    drawRect(Color.White, androidx.compose.ui.geometry.Offset(w / 3, 0f), androidx.compose.ui.geometry.Size(w / 3, h))
                    drawRect(Color(0xFFE5262B), androidx.compose.ui.geometry.Offset(w * 2 / 3, 0f), androidx.compose.ui.geometry.Size(w / 3, h))
                }
                else -> {
                    drawRect(Color(0xFF1F3A7A))
                    drawLine(Color.White, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(w, h), 10f)
                    drawLine(Color.White, androidx.compose.ui.geometry.Offset(w, 0f), androidx.compose.ui.geometry.Offset(0f, h), 10f)
                    drawRect(Color.White, androidx.compose.ui.geometry.Offset(w * 0.4f, 0f), androidx.compose.ui.geometry.Size(w * 0.2f, h))
                    drawRect(Color.White, androidx.compose.ui.geometry.Offset(0f, h * 0.4f), androidx.compose.ui.geometry.Size(w, h * 0.2f))
                    drawRect(Color(0xFFE5262B), androidx.compose.ui.geometry.Offset(w * 0.45f, 0f), androidx.compose.ui.geometry.Size(w * 0.1f, h))
                    drawRect(Color(0xFFE5262B), androidx.compose.ui.geometry.Offset(0f, h * 0.45f), androidx.compose.ui.geometry.Size(w, h * 0.1f))
                }
            }
        }
    }
}

@Composable
fun LangScreen(vm: AppVM, nav: NavHostController) {
    var sel by remember { mutableStateOf(vm.lang.ifBlank { "mg" }) }
    val s = strings(sel)
    Box(Modifier.fillMaxSize()) {
        ArtBackground(7, Modifier.fillMaxSize(), animated = true)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x99071641), Color(0xCC071641)))))
        Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Logo(46.sp)
            Text("Louange • Adoration • Partage • Témoignage", fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp, bottom = 28.dp))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color(0x66102A6B)).border(1.dp, Color.White.copy(0.25f), RoundedCornerShape(28.dp)).padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Choisissez votre langue", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("Safidio ny fiteninao  /  Choose your language", fontSize = 13.sp, modifier = Modifier.padding(bottom = 14.dp))
                listOf("mg" to "Malagasy", "fr" to "Français", "en" to "English").forEach { (code, name) ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(30.dp)).background(Color(0xCC0C2155))
                            .border(if (sel == code) 2.dp else 1.dp, if (sel == code) Gold else Color.White.copy(0.25f), RoundedCornerShape(30.dp))
                            .clickable { sel = code }.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Flag(code); Spacer(Modifier.width(14.dp))
                        Text(name, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Icon(Icons.Default.ChevronRight, null, tint = Gold)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    {
                        vm.setLanguage(sel)
                        if (nav.previousBackStackEntry != null) nav.popBackStack()
                        else nav.navigate("home") { popUpTo("lang") { inclusive = true } }
                    },
                    Modifier.fillMaxWidth().height(54.dp), colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color(0xFF1B1400))
                ) { Text(s.cont, fontSize = 19.sp, fontWeight = FontWeight.Bold); Icon(Icons.Default.ChevronRight, null) }
            }
        }
    }
}

/* ---------------------------------------------------------------- Lecteur audio */
@Composable
fun PlayerScreen(vm: AppVM, nav: NavHostController, s: S) {
    val a = vm.audio
    val m = a.current
    val ctx = LocalContext.current
    if (m == null) { LaunchedEffect(Unit) { nav.popBackStack() }; return }
    var pos by remember { mutableLongStateOf(0L) }
    var dur by remember { mutableLongStateOf(0L) }
    var drag by remember { mutableStateOf<Float?>(null) }
    var menu by remember { mutableStateOf(false) }
    LaunchedEffect(a.controller) {
        while (true) {
            a.controller?.let { if (drag == null) { pos = it.currentPosition; dur = it.duration.coerceAtLeast(0L) } }
            delay(400)
        }
    }
    val parole = vm.catalog.paroles.firstOrNull { it.title.trim().equals(m.title.trim(), true) }
    Box(Modifier.fillMaxSize()) {
        Crossfade(m, animationSpec = tween(1000), label = "bg") { mm ->
            if (mm.cover.isNotBlank()) AsyncImage(Config.url(mm.cover), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else ArtBackground(seedOf(mm.id), Modifier.fillMaxSize(), animated = true)
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x88000000), Color.Transparent, Color(0xCC050E2B), Color(0xF2050E2B)))))
        Column(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton({ nav.popBackStack() }) { Icon(Icons.Default.KeyboardArrowDown, null, modifier = Modifier.size(34.dp)) }
                Text(s.nowPlaying, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 13.sp, color = Color.White.copy(0.85f))
                Spacer(Modifier.size(48.dp))
            }
            Spacer(Modifier.weight(1f))
            Text(m.title, fontSize = 28.sp, fontWeight = FontWeight.Black, lineHeight = 32.sp)
            Text(listOf(m.artist, vm.catalog.albumTitle(m.album, s.other)).filter { it.isNotBlank() }.joinToString(" • "), color = GoldL, fontSize = 15.sp)
            Spacer(Modifier.height(14.dp))
            val max = maxOf(dur, 1L).toFloat()
            Slider(
                value = (drag ?: pos.toFloat()).coerceIn(0f, max), valueRange = 0f..max,
                onValueChange = { drag = it },
                onValueChangeFinished = { drag?.let { d -> a.controller?.seekTo(d.toLong()); pos = d.toLong() }; drag = null },
                colors = SliderDefaults.colors(thumbColor = Gold, activeTrackColor = Gold, inactiveTrackColor = Color.White.copy(0.3f))
            )
            Row(Modifier.fillMaxWidth()) {
                Text(fmtTime((drag ?: pos.toFloat()).toLong()), fontSize = 12.sp)
                Spacer(Modifier.weight(1f)); Text(fmtTime(dur), fontSize = 12.sp)
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton({ a.toggleShuffle() }) { Icon(Icons.Default.Shuffle, null, tint = if (a.shuffle) Gold else Color.White) }
                IconButton({ a.prev() }) { Icon(Icons.Default.SkipPrevious, null, modifier = Modifier.size(40.dp)) }
                Box(Modifier.size(74.dp).clip(CircleShape).background(GoldBrush).clickable { a.toggle() }, contentAlignment = Alignment.Center) {
                    Icon(if (a.playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = Color(0xFF1B1400), modifier = Modifier.size(44.dp))
                }
                IconButton({ a.next() }) { Icon(Icons.Default.SkipNext, null, modifier = Modifier.size(40.dp)) }
                IconButton({ a.cycleRepeat() }) {
                    Icon(if (a.repeat == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat, null, tint = if (a.repeat != Player.REPEAT_MODE_OFF) Gold else Color.White)
                }
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                IconButton({ vm.toggleFav(m.id) }) { Icon(if (m.id in vm.favs) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null, tint = Gold) }
                IconButton({ downloadFile(ctx, m.title, m.file); Toast.makeText(ctx, s.dl, Toast.LENGTH_SHORT).show() }) { Icon(Icons.Default.Download, null) }
                IconButton({ shareMedia(ctx, m) }) { Icon(Icons.Default.Share, null) }
                TextButton({ a.cycleSpeed() }) { Text("${a.speed}x", color = if (a.speed != 1f) Gold else Color.White, fontWeight = FontWeight.Bold) }
                Box {
                    IconButton({ menu = true }) { Icon(Icons.Default.Timer, null, tint = if (a.sleepAt > 0) Gold else Color.White) }
                    DropdownMenu(menu, { menu = false }) {
                        listOf(15, 30, 45, 60).forEach { mn -> DropdownMenuItem({ Text("$mn min") }, { a.sleepIn(mn); menu = false }) }
                        DropdownMenuItem({ Text(s.off) }, { a.sleepIn(0); menu = false })
                    }
                }
                if (parole != null) IconButton({ nav.go("lyrics/${parole.id}") }) { Icon(Icons.Default.MenuBook, null) }
            }
        }
    }
}

/* ---------------------------------------------------------------- Vidéo */
@Composable
fun VideoScreen(vm: AppVM, nav: NavHostController, s: S, id: String) {
    val item = vm.find(id)
    if (item == null) { LaunchedEffect(Unit) { nav.popBackStack() }; return }
    val m = item.m
    val ctx = LocalContext.current
    val act = remember { ctx.findActivity() }
    val exo = remember(id) { ExoPlayer.Builder(ctx).build().apply { setMediaItem(MediaItem.fromUri(Config.url(m.file))); prepare(); playWhenReady = true } }
    var fs by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.audio.controller?.pause() }
    BackHandler(fs) { fs = false }
    LaunchedEffect(fs) {
        act?.let {
            it.requestedOrientation = if (fs) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            val c = WindowCompat.getInsetsController(it.window, it.window.decorView)
            if (fs) { c.hide(WindowInsetsCompat.Type.systemBars()); c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE }
            else c.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    DisposableEffect(id) {
        onDispose {
            exo.release()
            act?.let {
                it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                WindowCompat.getInsetsController(it.window, it.window.decorView).show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
    val others = vm.catalog.items(item.kind).filter { it.id != id }.sortedByDescending { it.date }
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Box(if (fs) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(16 / 9f)) {
            AndroidView(
                factory = { c -> PlayerView(c).apply { player = exo; setFullscreenButtonClickListener { isFs -> fs = isFs } } },
                modifier = Modifier.fillMaxSize()
            )
            if (!fs) IconButton({ nav.popBackStack() }, Modifier.align(Alignment.TopStart)) { Icon(Icons.Default.ArrowBack, null) }
        }
        if (!fs) Column(Modifier.fillMaxSize().background(BgBrush)) {
            LazyColumn {
                item {
                    Column(Modifier.padding(16.dp)) {
                        Text(m.title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text(listOf(vm.catalog.albumTitle(m.album, s.other), m.artist, fmtDate(m.date)).filter { it.isNotBlank() }.joinToString(" • "), fontSize = 13.sp, color = Color(0xFF8FA0CF))
                        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton({ downloadFile(ctx, m.title, m.file); Toast.makeText(ctx, s.dl, Toast.LENGTH_SHORT).show() }) { Icon(Icons.Default.Download, null, tint = Gold) }
                            IconButton({ shareMedia(ctx, m) }) { Icon(Icons.Default.Share, null, tint = Gold) }
                            IconButton({ vm.toggleFav(m.id) }) { Icon(if (m.id in vm.favs) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null, tint = Gold) }
                        }
                    }
                }
                items(others, key = { it.id }) { o ->
                    MediaRow(Item(item.kind, o), vm, s) { nav.navigate("video/${o.id}") { popUpTo("video/{id}") { inclusive = true } } }
                }
            }
        }
    }
}

/* ---------------------------------------------------------------- Paroles */
@Composable
fun LyricsScreen(vm: AppVM, nav: NavHostController, s: S, id: String) {
    val p = vm.catalog.paroles.firstOrNull { it.id == id }
    if (p == null) { LaunchedEffect(Unit) { nav.popBackStack() }; return }
    val ctx = LocalContext.current
    var size by remember { mutableFloatStateOf(20f) }
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    val song = vm.catalog.audios.firstOrNull { it.title.trim().equals(p.title.trim(), true) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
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
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
            Text(p.title, fontSize = 28.sp, fontWeight = FontWeight.Black, color = Gold)
            if (song != null) TextButton({ openItem(vm, nav, Kind.AUDIO, song, vm.catalog.audios.sortedByDescending { it.date }) }) {
                Icon(Icons.Default.Headphones, null); Spacer(Modifier.width(6.dp)); Text(s.listen)
            }
            Spacer(Modifier.height(10.dp))
            Text(p.content, fontSize = size.sp, lineHeight = (size * 1.5f).sp)
            Spacer(Modifier.height(40.dp))
        }
    }
}

/* ---------------------------------------------------------------- Photos */
@Composable
fun PhotosScreen(vm: AppVM, nav: NavHostController, s: S) {
    val list = vm.catalog.photos.sortedByDescending { it.date }
    Column(Modifier.fillMaxSize()) {
        TopTitle(s.photos)
        if (list.isEmpty()) EmptyState(s)
        LazyVerticalGrid(GridCells.Fixed(3), contentPadding = PaddingValues(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(list, key = { _, p -> p.id }) { i, p ->
                Cover(p.file, seedOf(p.id), Modifier.aspectRatio(1f).clickable { nav.go("photo/$i") }, RoundedCornerShape(12.dp))
            }
        }
    }
}

@Composable
fun PhotoViewer(vm: AppVM, nav: NavHostController, s: S, idx: Int) {
    val list = vm.catalog.photos.sortedByDescending { it.date }
    if (list.isEmpty()) { LaunchedEffect(Unit) { nav.popBackStack() }; return }
    val ctx = LocalContext.current
    val pager = rememberPagerState(initialPage = idx.coerceIn(0, list.size - 1)) { list.size }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize()) { i ->
            AsyncImage(Config.url(list[i].file), list[i].title, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        }
        Row(Modifier.fillMaxWidth().background(Color(0x66000000)).padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ nav.popBackStack() }) { Icon(Icons.Default.ArrowBack, null) }
            Text(list[pager.currentPage].title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            IconButton({ val p = list[pager.currentPage]; downloadFile(ctx, p.title, p.file); Toast.makeText(ctx, s.dl, Toast.LENGTH_SHORT).show() }) { Icon(Icons.Default.Download, null, tint = Gold) }
            IconButton({ val p = list[pager.currentPage]; shareText(ctx, "${p.title}\n${Config.url(p.file)}\n\nJIM Praise") }) { Icon(Icons.Default.Share, null, tint = Gold) }
        }
    }
}
