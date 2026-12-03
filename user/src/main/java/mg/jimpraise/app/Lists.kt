package mg.jimpraise.app

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import mg.jimpraise.core.*

@Composable
fun ParoleRow(p: Parole, vm: AppVM, s: S, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover("", seedOf(p.id), Modifier.size(58.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(p.title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(p.content.trim().lines().firstOrNull() ?: "", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (p.id in vm.favs) Icon(Icons.Default.Favorite, null, tint = Gold, modifier = Modifier.size(18.dp))
        Icon(Icons.Default.ChevronRight, null, tint = Color.White.copy(0.7f))
    }
}

@Composable
fun EmptyState(s: S) {
    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { Text(s.empty, color = Color.White.copy(0.6f)) }
}

@Composable
fun ListScreen(vm: AppVM, nav: NavHostController, s: S, kindKey: String, album0: String) {
    val c = vm.catalog
    var q by remember { mutableStateOf("") }
    var album by remember(album0) { mutableStateOf(album0) } // "" = tous, "-" = album hafa
    var sheet by remember { mutableStateOf<Item?>(null) }

    if (kindKey == "parole") {
        val list = c.paroles.sortedBy { it.title.lowercase() }.filter { q.isBlank() || it.title.contains(q, true) || it.content.contains(q, true) }
        Column(Modifier.fillMaxSize()) {
            TopTitle(s.lyrics)
            SearchField(q, { q = it }, s.search)
            LazyColumn {
                if (list.isEmpty()) item { EmptyState(s) }
                items(list, key = { it.id }) { p -> ParoleRow(p, vm, s) { nav.go("lyrics/${p.id}") } }
            }
        }
        return
    }

    val kind = when (kindKey) { "clip" -> Kind.CLIP; "temoignage" -> Kind.TEMOIGNAGE; else -> Kind.AUDIO }
    val all = c.items(kind).sortedByDescending { it.date }
    fun isOther(m: Media) = m.album.isBlank() || c.albums.none { it.id == m.album }
    val shown = all.filter { m ->
        (q.isBlank() || m.title.contains(q, true) || m.artist.contains(q, true)) &&
            (album.isEmpty() || (album == "-" && isOther(m)) || m.album == album)
    }
    val albums = c.albums.filter { a -> a.type == kind.dir && all.any { it.album == a.id } }
    val title = when (kind) { Kind.AUDIO -> s.audio; Kind.CLIP -> s.clip; else -> s.testimony }

    Column(Modifier.fillMaxSize()) {
        TopTitle(title)
        SearchField(q, { q = it }, s.search)
        if (kind != Kind.TEMOIGNAGE) LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { AlbumChip(s.all, album.isEmpty()) { album = "" } }
            items(albums) { a -> AlbumChip(a.title, album == a.id) { album = a.id } }
            if (all.any { isOther(it) }) item { AlbumChip(s.other, album == "-") { album = "-" } }
        }
        if (kind == Kind.AUDIO && shown.isNotEmpty()) Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Button(
                { openItem(vm, nav, kind, shown.first(), shown) },
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color(0xFF1B1400))
            ) { Icon(Icons.Default.PlayArrow, null); Text(s.listenNow, fontWeight = FontWeight.Bold) }
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 8.dp)) {
            if (shown.isEmpty()) item { EmptyState(s) }
            items(shown, key = { it.id }) { m -> MediaRow(Item(kind, m), vm, s) { sheet = Item(kind, m) } }
        }
    }
    sheet?.let { ActionSheet(it, shown, vm, nav, s) { sheet = null } }
}

@Composable
fun AlbumChip(label: String, on: Boolean, onClick: () -> Unit) {
    Text(
        label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color(0xFF1B1400) else Color.White,
        modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(if (on) Gold else Navy2).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp)
    )
}

/** Favoris ou nouveautés : liste mixte. */
@Composable
fun FeedScreen(vm: AppVM, nav: NavHostController, s: S, title: String, favs: Boolean) {
    val c = vm.catalog
    var sheet by remember { mutableStateOf<Item?>(null) }
    val media = c.allMedia().filter { !favs || it.m.id in vm.favs }.sortedByDescending { it.m.date }.let { if (favs) it else it.take(30) }
    val paroles = c.paroles.filter { !favs || it.id in vm.favs }.sortedByDescending { it.date }.let { if (favs) it else it.take(10) }
    Column(Modifier.fillMaxSize()) {
        TopTitle(title) { nav.popBackStack() }
        LazyColumn {
            if (media.isEmpty() && paroles.isEmpty()) item { EmptyState(s) }
            items(media, key = { it.m.id }) { it -> MediaRow(it, vm, s) { sheet = it } }
            items(paroles, key = { it.id }) { p -> ParoleRow(p, vm, s) { nav.go("lyrics/${p.id}") } }
        }
    }
    sheet?.let { sh -> ActionSheet(sh, c.items(sh.kind), vm, nav, s) { sheet = null } }
}

@Composable
fun ShareScreen(vm: AppVM, nav: NavHostController, s: S) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val items = vm.catalog.allMedia().sortedByDescending { it.m.date }
    Column(Modifier.fillMaxSize()) {
        TopTitle(s.share)
        Column(
            Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(20.dp))
                .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF127A5B), Color(0xFF0A3B33)))).padding(18.dp)
        ) {
            Text(s.shareDesc, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(s.shareHint, fontSize = 12.sp, color = Color.White.copy(0.8f), modifier = Modifier.padding(vertical = 6.dp))
            Button(
                { shareText(ctx, "${s.shareAppText}\n${Config.APP_LINK}") },
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color(0xFF1B1400))
            ) { Icon(Icons.Default.Share, null); Spacer(Modifier.width(8.dp)); Text(s.shareApp, fontWeight = FontWeight.Bold) }
        }
        LazyColumn {
            items(items, key = { it.m.id }) { it ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Cover(it.m.cover, seedOf(it.m.id), Modifier.size(50.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(it.m.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                        Text(when (it.kind) { Kind.AUDIO -> s.audio; Kind.CLIP -> s.clip; else -> s.testimony }, fontSize = 12.sp, color = Color(0xFF8FA0CF))
                    }
                    IconButton({ shareMedia(ctx, it.m) }) { Icon(Icons.Default.Share, null, tint = Gold) }
                }
            }
        }
    }
}
