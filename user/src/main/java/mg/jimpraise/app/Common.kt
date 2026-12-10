package mg.jimpraise.app

import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import mg.jimpraise.core.*

@Composable
fun Cover(url: String, seed: Int, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(14.dp)) {
    Box(modifier.clip(shape).background(CardBg)) {
        if (url.isNotBlank()) AsyncImage(Config.url(url), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else ArtBackground(seed, Modifier.fillMaxSize())
    }
}

@Composable
fun SectionTitle(icon: ImageVector, title: String, more: String, onMore: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(8.dp))
        Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).height(2.dp).background(Brush.horizontalGradient(listOf(Gold, Color.Transparent))))
        Spacer(Modifier.width(10.dp))
        Text("$more ›", color = Gold, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable(onClick = onMore))
    }
}

@Composable
fun PlayBadge(size: Int = 34) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(Color(0x66000000)).border(2.dp, Color.White, CircleShape),
        contentAlignment = Alignment.Center
    ) { Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size((size * 0.6f).dp)) }
}

@Composable
fun MediaRow(item: Item, vm: AppVM, s: S, onClick: () -> Unit) {
    val m = item.m
    val playing = item.kind == Kind.AUDIO && vm.audio.current?.id == m.id
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box {
            val mod = if (item.kind == Kind.AUDIO) Modifier.size(58.dp) else Modifier.width(124.dp).height(70.dp)
            Cover(m.cover, seedOf(m.id), mod)
            if (item.kind != Kind.AUDIO) Box(mod, contentAlignment = Alignment.Center) { PlayBadge(30) }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(m.title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, color = if (playing) Gold else Color.White)
            val sub = listOf(vm.catalog.albumTitle(m.album, s.other), m.artist).filter { it.isNotBlank() }.joinToString(" • ")
            Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOf(fmtDate(m.date), fmtSize(m.size)).filter { it.isNotBlank() }.joinToString(" • "), fontSize = 11.sp, color = Color(0xFF8FA0CF))
        }
        if (m.id in vm.favs) Icon(Icons.Default.Favorite, null, tint = Gold, modifier = Modifier.size(18.dp))
        Icon(Icons.Default.MoreVert, null, tint = Color.White.copy(0.7f))
    }
}

fun openItem(vm: AppVM, nav: NavHostController, kind: Kind, m: Media, queue: List<Media>) {
    if (kind == Kind.AUDIO) {
        vm.audio.play(queue, queue.indexOfFirst { it.id == m.id }.coerceAtLeast(0)); nav.go("player")
    } else if (kind == Kind.TEMOIGNAGE) nav.go("list/temoignage") else nav.go("video/${m.id}")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionSheet(item: Item, queue: List<Media>, vm: AppVM, nav: NavHostController, s: S, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val m = item.m
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Navy2) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(m.cover, seedOf(m.id), Modifier.size(54.dp))
            Spacer(Modifier.width(12.dp))
            Text(m.title, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Color.White.copy(0.12f))
        SheetRow(if (item.kind == Kind.AUDIO) Icons.Default.Headphones else Icons.Default.PlayCircle, if (item.kind == Kind.AUDIO) s.listen else s.watch) {
            onDismiss(); openItem(vm, nav, item.kind, m, queue)
        }
        SheetRow(Icons.Default.Download, s.download) {
            downloadFile(ctx, m.title, m.file); Toast.makeText(ctx, s.dl, Toast.LENGTH_SHORT).show(); onDismiss()
        }
        SheetRow(Icons.Default.Share, s.shareIt) { shareMedia(ctx, m); onDismiss() }
        SheetRow(if (m.id in vm.favs) Icons.Default.Favorite else Icons.Default.FavoriteBorder, s.fav) { vm.toggleFav(m.id); onDismiss() }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun SheetRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Gold)
        Spacer(Modifier.width(18.dp))
        Text(label, fontSize = 17.sp)
    }
}

@Composable
fun SearchField(q: String, onChange: (String) -> Unit, hint: String) {
    OutlinedTextField(
        q, onChange, singleLine = true, placeholder = { Text(hint) },
        leadingIcon = { Icon(Icons.Default.Search, null) },
        trailingIcon = { if (q.isNotEmpty()) IconButton({ onChange("") }) { Icon(Icons.Default.Close, null) } },
        shape = RoundedCornerShape(28.dp),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Gold, unfocusedBorderColor = Color.White.copy(0.25f), cursorColor = Gold),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
    )
}

@Composable
fun TopTitle(title: String, onBack: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onBack) { Icon(Icons.Default.ArrowBack, null) } else Spacer(Modifier.width(12.dp))
        Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun MiniPlayer(vm: AppVM, nav: NavHostController) {
    val a = vm.audio; val m = a.current ?: return
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp).clip(RoundedCornerShape(16.dp)).background(Navy2)
            .clickable { nav.go("player") }.padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Cover(m.cover, seedOf(m.id), Modifier.size(42.dp), RoundedCornerShape(10.dp))
        Spacer(Modifier.width(10.dp))
        Text(m.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
        IconButton({ a.toggle() }) { Icon(if (a.playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = Gold) }
        IconButton({ a.close() }) { Icon(Icons.Default.Close, null) }
    }
}

private data class Tab(val key: String, val route: String, val icon: ImageVector)

@Composable
fun BottomBar(nav: NavHostController, sel: String, s: S, bibleLabel: String) {
    val tabs = listOf(
        Triple("home", "home", Icons.Default.Home), Triple("audio", "list/audio", Icons.Default.Headphones),
        Triple("clip", "list/clip", Icons.Default.Movie), Triple("parole", "list/parole", Icons.Default.MenuBook),
        Triple("baiboly", "baiboly", Icons.Default.AutoStories), Triple("temoignage", "list/temoignage", Icons.Default.ChatBubble),
        Triple("photos", "photos", Icons.Default.PhotoLibrary)
    )
    val labels = mapOf("home" to s.home, "audio" to s.audio, "clip" to s.clip, "parole" to s.lyrics, "baiboly" to bibleLabel, "temoignage" to s.testimony, "photos" to s.photos)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp).clip(RoundedCornerShape(26.dp)).background(Navy3)
            .border(1.dp, Gold.copy(0.35f), RoundedCornerShape(26.dp)).padding(horizontal = 4.dp, vertical = 6.dp)
    ) {
        tabs.forEach { (key, route, icon) ->
            val on = key == sel
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(20.dp))
                    .background(if (on) Brush.verticalGradient(listOf(Color(0xFF7A5A12), Color(0xFF3A2C08))) else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent)))
                    .clickable { nav.navigate(route) { popUpTo("home"); launchSingleTop = true } }.padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(icon, null, tint = if (on) Gold else Color.White, modifier = Modifier.size(24.dp))
                Text(labels[key] ?: "", fontSize = 9.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip, color = if (on) Gold else Color.White)
            }
        }
    }
}
