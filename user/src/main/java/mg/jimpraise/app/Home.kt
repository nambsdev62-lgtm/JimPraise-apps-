package mg.jimpraise.app

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import kotlinx.coroutines.delay
import mg.jimpraise.core.*

private fun featuredItems(c: Catalog): List<Item> {
    val all = c.allMedia()
    val byId = c.featured.mapNotNull { id -> all.firstOrNull { it.m.id == id } }
    if (byId.isNotEmpty()) return byId
    return listOfNotNull(
        c.audios.maxByOrNull { it.date }?.let { Item(Kind.AUDIO, it) },
        c.clips.maxByOrNull { it.date }?.let { Item(Kind.CLIP, it) },
        c.temoignages.maxByOrNull { it.date }?.let { Item(Kind.TEMOIGNAGE, it) }
    )
}

@Composable
fun HomeScreen(vm: AppVM, nav: NavHostController, s: S) {
    val c = vm.catalog
    val ctx = LocalContext.current
    val x = extra(vm.lang)
    val featured = remember(c) { featuredItems(c) }
    LazyColumn(contentPadding = PaddingValues(bottom = 12.dp)) {
        item {
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Logo(34.sp)
                    Spacer(Modifier.weight(1f))
                    IconButton({ vm.refresh() }) { if (vm.loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Gold) else Icon(Icons.Default.Refresh, null) }
                    IconButton({ nav.go("lang") }) { Icon(Icons.Default.Language, null) }
                    IconButton({ nav.go("favs") }) { Icon(Icons.Default.FavoriteBorder, null) }
                    IconButton({ vm.markSeen(); nav.go("news") }) {
                        Box {
                            Icon(Icons.Default.Notifications, null)
                            if (vm.hasNews) Box(Modifier.size(9.dp).align(Alignment.TopEnd).clip(CircleShape).background(Color.Red))
                        }
                    }
                }
                Text("Louange • Adoration • Partage • Témoignage", fontSize = 12.sp, color = Color.White.copy(0.9f))
            }
        }
        if (c.live.active && c.live.url.isNotBlank()) item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).clip(RoundedCornerShape(18.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFFC62828), Color(0xFF7F1010)))).border(1.dp, Color.White.copy(0.35f), RoundedCornerShape(18.dp))
                    .clickable { try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(c.live.url))) } catch (_: Exception) {} }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Sensors, null, modifier = Modifier.size(30.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(x.live, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                    Text(c.live.title.ifBlank { x.liveOpen }, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.Default.ChevronRight, null)
            }
        }
        if (vm.loading && c.latestDate() == 0L) item { Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Gold) } }
        if (vm.error != null && c.latestDate() == 0L) item {
            Column(Modifier.fillMaxWidth().padding(30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(vm.error ?: "", color = Color.White.copy(0.7f))
                Button({ vm.refresh() }, colors = ButtonDefaults.buttonColors(containerColor = Gold)) { Text(s.retry) }
            }
        }
        if (featured.isNotEmpty()) item { Featured(featured, vm, nav, s) }
        item { QuickRow(nav, s, x.baiboly) }

        // Audio
        item { SectionTitle(Icons.Default.Headphones, s.audio, s.seeAll) { nav.go("list/audio") } }
        item { AlbumTiles(Kind.AUDIO, vm, nav, s) }
        // Clips
        item { SectionTitle(Icons.Default.Movie, s.clip, s.seeAll) { nav.go("list/clip") } }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(c.clips.sortedByDescending { it.date }.take(8)) { m ->
                    Box(Modifier.size(150.dp, 94.dp).clickable { nav.go("video/${m.id}") }, contentAlignment = Alignment.Center) {
                        Cover(m.cover, seedOf(m.id), Modifier.fillMaxSize()); PlayBadge()
                    }
                }
            }
        }
        // Témoignages + Partage
        item {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PromoCard(Modifier.weight(1f), s.testimony, s.testimoniesDesc, listOf(Color(0xFFB4541A), Color(0xFF5B2A12)), Icons.Default.FormatQuote) { nav.go("list/temoignage") }
                PromoCard(Modifier.weight(1f), s.share, s.shareDesc, listOf(Color(0xFF127A5B), Color(0xFF0A3B33)), Icons.Default.Share) { nav.go("share") }
            }
        }
        // Paroles
        item { SectionTitle(Icons.Default.MenuBook, s.lyrics, s.seeAll) { nav.go("list/parole") } }
        c.paroles.maxByOrNull { it.date }?.let { p ->
            item {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(18.dp)).background(Navy2.copy(0.7f))
                        .border(1.5.dp, Gold, RoundedCornerShape(18.dp)).clickable { nav.go("lyrics/${p.id}") }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Cover("", seedOf(p.id), Modifier.size(78.dp, 64.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.title, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1)
                        Text(c.albumTitle(p.album, ""), fontSize = 11.sp, color = Color.White.copy(0.7f))
                        Text(p.content, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(s.viewLyrics, color = Color(0xFF1B1400), fontWeight = FontWeight.Bold, fontSize = 12.sp,
                        modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Gold).padding(horizontal = 10.dp, vertical = 8.dp))
                }
            }
        }
        // Photos
        item { SectionTitle(Icons.Default.PhotoLibrary, s.photos, s.seeAll) { nav.go("photos") } }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(c.photos.sortedByDescending { it.date }.take(10)) { p ->
                    Cover(p.file, seedOf(p.id), Modifier.size(96.dp, 84.dp).clickable { nav.go("photos") })
                }
            }
        }
    }
}

@Composable
private fun Featured(list: List<Item>, vm: AppVM, nav: NavHostController, s: S) {
    val pager = rememberPagerState { list.size }
    LaunchedEffect(list.size) {
        while (list.size > 1) { delay(5000); pager.animateScrollToPage((pager.currentPage + 1) % list.size) }
    }
    Column(Modifier.padding(top = 14.dp)) {
        HorizontalPager(pager, contentPadding = PaddingValues(horizontal = 16.dp), pageSpacing = 10.dp) { i ->
            val it = list[i]; val m = it.m
            val queue = vm.catalog.items(it.kind)
            Box(
                Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(22.dp)).border(1.dp, Gold.copy(0.5f), RoundedCornerShape(22.dp))
            ) {
                Cover(m.cover, seedOf(m.id), Modifier.fillMaxSize(), RoundedCornerShape(0.dp))
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xE6071641), Color(0x00071641)))))
                Column(Modifier.padding(18.dp).align(Alignment.CenterStart).fillMaxWidth(0.7f)) {
                    Row(
                        Modifier.clip(RoundedCornerShape(14.dp)).border(1.dp, Gold, RoundedCornerShape(14.dp)).padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) { Icon(Icons.Default.Star, null, tint = Gold, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(4.dp)); Text(s.featured, fontSize = 12.sp) }
                    Spacer(Modifier.height(8.dp))
                    Text(m.title, fontSize = 24.sp, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 28.sp)
                    Text(vm.catalog.albumTitle(m.album, s.other), fontSize = 13.sp, color = Color.White.copy(0.85f))
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.clip(RoundedCornerShape(20.dp)).background(Gold).clickable { openItem(vm, nav, it.kind, m, queue) }
                            .padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.PlayArrow, null, tint = Color(0xFF1B1400))
                        Text(if (it.kind == Kind.AUDIO) s.listenNow else s.watchNow, color = Color(0xFF1B1400), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
        if (list.size > 1) Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.Center) {
            repeat(list.size) { Box(Modifier.padding(3.dp).size(8.dp).clip(CircleShape).background(if (it == pager.currentPage) Gold else Color.White.copy(0.35f))) }
        }
    }
}

@Composable
private fun QuickRow(nav: NavHostController, s: S, bible: String) {
    val q = listOf(
        Triple(bible, Icons.Default.AutoStories, "baiboly"),
        Triple(s.audio, Icons.Default.Headphones, "list/audio"), Triple(s.clip, Icons.Default.Movie, "list/clip"),
        Triple(s.share, Icons.Default.Share, "share"), Triple(s.testimony, Icons.Default.ChatBubble, "list/temoignage"),
        Triple(s.photos, Icons.Default.PhotoLibrary, "photos"), Triple(s.lyrics, Icons.Default.MenuBook, "list/parole")
    )
    val cols = listOf(Color(0xFFB8860B), Color(0xFF1B6FD6), Color(0xFF7A3BD1), Color(0xFF17935F), Color(0xFFE5822A), Color(0xFFD6457E), Color(0xFF3A3F8F))
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 14.dp)) {
        items(q.size) { i ->
            val (label, icon, route) = q[i]
            Column(
                Modifier.size(78.dp, 74.dp).clip(RoundedCornerShape(16.dp))
                    .background(Brush.verticalGradient(listOf(cols[i], cols[i].copy(0.55f)))).clickable { nav.go(route) },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
            ) { Icon(icon, null, modifier = Modifier.size(28.dp)); Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
        }
    }
}

@Composable
private fun AlbumTiles(kind: Kind, vm: AppVM, nav: NavHostController, s: S) {
    val c = vm.catalog
    val list = c.items(kind)
    data class Tile(val title: String, val cover: String, val seed: String, val album: String)
    val tiles = mutableListOf<Tile>()
    c.albums.filter { it.type == kind.dir }.forEach { a ->
        val first = list.filter { it.album == a.id }.maxByOrNull { it.date }
        if (first != null) tiles += Tile(a.title, first.cover, a.id, a.id)
    }
    val others = list.filter { m -> m.album.isBlank() || c.albums.none { it.id == m.album } }
    if (others.isNotEmpty()) tiles += Tile(s.other, others.maxByOrNull { it.date }?.cover ?: "", "other", "-")
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(tiles) { t ->
            Box(Modifier.size(128.dp, 96.dp).clickable { nav.go("list/${kind.dir}?album=${t.album}") }, contentAlignment = Alignment.BottomCenter) {
                Cover(t.cover, seedOf(t.seed), Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xAA000000)))))
                Box(Modifier.align(Alignment.Center)) { PlayBadge() }
                Text(t.title, Modifier.padding(6.dp), fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun PromoCard(mod: Modifier, title: String, desc: String, cols: List<Color>, icon: ImageVector, onClick: () -> Unit) {
    Column(
        mod.height(112.dp).clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(cols)).clickable(onClick = onClick).padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = GoldL); Spacer(Modifier.width(6.dp))
            Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1)
        }
        Spacer(Modifier.height(6.dp))
        Text(desc, fontSize = 12.sp, color = Color.White.copy(0.9f), maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}
