package mg.jimpraise.app

import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.navigation.NavHostController
import mg.jimpraise.core.*

/** Témoignages en format « reel » : défilement vertical plein écran, vidéo / audio / texte. */
@Composable
fun ReelsScreen(vm: AppVM, nav: NavHostController, s: S) {
    val list = vm.catalog.temoignages.sortedByDescending { it.date }
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { vm.refreshIfStale() }
    if (list.isEmpty()) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            TopTitle(s.testimony); EmptyState(s)
            Button({ nav.go("submit") }, colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color(0xFF1B1400))) { Text(ys(vm.lang).title, fontWeight = FontWeight.Bold) }
        }
        return
    }
    val pager = rememberPagerState { list.size }
    val exo = remember { ExoPlayer.Builder(ctx).build().apply { repeatMode = Player.REPEAT_MODE_ONE } }
    var paused by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.audio.controller?.pause() }
    DisposableEffect(Unit) { onDispose { exo.release() } }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) exo.pause() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(pager.currentPage, list.size) {
        val m = list[pager.currentPage.coerceIn(0, list.size - 1)]
        paused = false
        if (m.file.isBlank()) { exo.stop(); exo.clearMediaItems() }
        else { exo.setMediaItem(MediaItem.fromUri(Config.url(m.file))); exo.prepare(); exo.playWhenReady = true }
    }
    LaunchedEffect(muted) { exo.volume = if (muted) 0f else 1f }
    LaunchedEffect(paused) { exo.playWhenReady = !paused }

    Box(Modifier.fillMaxSize()) {
        VerticalPager(pager, Modifier.fillMaxSize()) { i ->
            ReelPage(list[i], i == pager.currentPage, exo, paused, { paused = !paused }, muted, { muted = !muted }, vm, s)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(s.testimony, fontSize = 22.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.weight(1f))
            Text("${pager.currentPage + 1}/${list.size}", fontSize = 12.sp, color = Color.White.copy(0.8f))
            Spacer(Modifier.width(10.dp))
            Row(
                Modifier.clip(RoundedCornerShape(20.dp)).background(Gold).clickable { nav.go("submit") }.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) { Icon(Icons.Default.Add, null, tint = Color(0xFF1B1400), modifier = Modifier.size(18.dp)); Text(ys(vm.lang).title, color = Color(0xFF1B1400), fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1) }
        }
    }
}

@Composable
private fun RailButton(icon: ImageVector, label: String, tint: Color = Color.White, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 8.dp).clickable(onClick = onClick)) {
        Box(Modifier.size(46.dp).clip(CircleShape).background(Color(0x66000000)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(26.dp))
        }
        if (label.isNotBlank()) Text(label, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun ReelPage(
    m: Media, cur: Boolean, exo: ExoPlayer, paused: Boolean, onTap: () -> Unit,
    muted: Boolean, onMute: () -> Unit, vm: AppVM, s: S
) {
    val ctx = LocalContext.current
    val isText = m.file.isBlank()
    val isAudio = m.mtype == "audio"
    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onTap() }
    ) {
        when {
            isText -> {
                if (m.cover.isNotBlank()) Cover(m.cover, seedOf(m.id), Modifier.fillMaxSize(), androidx.compose.ui.graphics.RectangleShape)
                else ArtBackground(seedOf(m.id), Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Color(if (m.cover.isNotBlank()) 0xAA050B22 else 0x99050B22)))
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 80.dp, top = 80.dp, bottom = 170.dp), verticalArrangement = Arrangement.Center) {
                    Icon(Icons.Default.FormatQuote, null, tint = Gold, modifier = Modifier.size(46.dp))
                    Text(
                        m.text, fontSize = if (m.text.length > 280) 18.sp else 25.sp, lineHeight = if (m.text.length > 280) 27.sp else 36.sp,
                        fontWeight = if (m.text.length > 280) FontWeight.Normal else FontWeight.SemiBold
                    )
                }
            }
            isAudio -> {
                if (m.cover.isNotBlank()) Cover(m.cover, seedOf(m.id), Modifier.fillMaxSize(), androidx.compose.ui.graphics.RectangleShape)
                else ArtBackground(seedOf(m.id), Modifier.fillMaxSize(), animated = cur)
                Box(Modifier.fillMaxSize().background(Color(0x55000000)))
                Icon(Icons.Default.Headphones, null, tint = Color.White.copy(0.85f), modifier = Modifier.align(Alignment.Center).size(96.dp))
            }
            else -> {
                Cover(m.cover, seedOf(m.id), Modifier.fillMaxSize(), androidx.compose.ui.graphics.RectangleShape)
                if (cur) AndroidView(
                    factory = { c ->
                        PlayerView(c).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            player = exo
                        }
                    },
                    update = { it.player = exo }, modifier = Modifier.fillMaxSize()
                )
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(260.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xDD050B22)))))
        if (cur && paused && !isText) Icon(Icons.Default.PlayArrow, null, tint = Color.White.copy(0.9f), modifier = Modifier.align(Alignment.Center).size(84.dp))

        Column(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 84.dp, bottom = 22.dp)) {
            Text(m.title, fontSize = 19.sp, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (m.artist.isNotBlank()) Text(m.artist, fontSize = 13.sp, color = GoldL)
            if (!isText && m.text.isNotBlank()) Text(m.text, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        }
        Column(Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val fav = m.id in vm.favs
            RailButton(if (fav) Icons.Default.Favorite else Icons.Default.FavoriteBorder, s.fav, if (fav) Color(0xFFFF4D6D) else Color.White) { vm.toggleFav(m.id) }
            RailButton(Icons.Default.Share, s.shareIt) {
                if (isText) shareText(ctx, "${m.title}\n\n${m.text}\n\nJIM Praise") else shareMedia(ctx, m)
            }
            if (!isText) RailButton(Icons.Default.Download, s.download) { downloadFile(ctx, m.title, m.file); Toast.makeText(ctx, s.dl, Toast.LENGTH_SHORT).show() }
            if (!isText) RailButton(if (muted) Icons.Default.VolumeOff else Icons.Default.VolumeUp, "") { onMute() }
        }
    }
}
