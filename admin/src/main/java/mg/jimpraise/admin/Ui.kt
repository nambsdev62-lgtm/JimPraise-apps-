package mg.jimpraise.admin

import android.Manifest
import android.content.Intent
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.graphics.asImageBitmap
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.delay
import java.io.File
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import mg.jimpraise.core.*

private val fieldColors @Composable get() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Gold, unfocusedBorderColor = Color.White.copy(0.3f), cursorColor = Gold, focusedLabelColor = Gold
)
private val gold @Composable get() = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color(0xFF1B1400))

private class Editing(val kind: Kind, val id: String?)
private val TABS = listOf("Audio", "Clips", "Témoignages", "Paroles", "Photos", "Albums", "Inbox")
private val TAB_KINDS = listOf(Kind.AUDIO, Kind.CLIP, Kind.TEMOIGNAGE, Kind.PAROLE, Kind.PHOTO, null, null)

@Composable
fun AdminApp(vm: AdminVM) {
    if (vm.token.isBlank()) SetupScreen(vm) else Dashboard(vm)
}

/* ---------------------------------------------------------------- Connexion */
@Composable
fun SetupScreen(vm: AdminVM) {
    var t by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Logo(40.sp)
        Text("Administration", fontSize = 20.sp, color = Gold, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(24.dp))
        Text(
            "Collez votre token GitHub (fine-grained) limité au dépôt ${Config.REPO}, avec la permission « Contents : Read and write ». " +
                "Il est conservé chiffré sur ce téléphone.",
            fontSize = 14.sp, color = Color.White.copy(0.85f)
        )
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(t, { t = it }, label = { Text("Token GitHub") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), colors = fieldColors, modifier = Modifier.fillMaxWidth())
        msg?.let { Text(it, color = Color(0xFFFF8A80), modifier = Modifier.padding(top = 8.dp)) }
        Spacer(Modifier.height(14.dp))
        Button({ msg = null; vm.saveToken(t) { msg = it } }, enabled = t.isNotBlank() && !vm.busy, colors = gold, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            if (vm.busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) else Text("Se connecter", fontWeight = FontWeight.Bold)
        }
        Text("Dépôt : ${Config.OWNER}/${Config.REPO} (${Config.BRANCH})", fontSize = 12.sp, color = Color(0xFF8FA0CF), modifier = Modifier.padding(top = 14.dp))
    }
}

/* ---------------------------------------------------------------- Tableau de bord */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Dashboard(vm: AdminVM) {
    var tab by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<Editing?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showLive by remember { mutableStateOf(false) }
    var albumDialog by remember { mutableStateOf<Album?>(null) }
    var newAlbum by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<(() -> Unit)?>(null) }
    val c = vm.catalog
    LaunchedEffect(tab) { if (tab == 6 && vm.fbUser != null && !vm.inboxLoaded) vm.loadInbox() }

    editing?.let { e ->
        BackHandler { editing = null }
        Editor(vm, e.kind, e.id) { editing = null }
        return
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            Column {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Logo(26.sp); Text("Admin • ${c.audios.size} audios • ${c.clips.size} clips • ${c.temoignages.size} témoignages • ${c.paroles.size} paroles • ${c.photos.size} photos", fontSize = 11.sp, color = Color(0xFF8FA0CF)) }
                    IconButton({ showLive = true }) { Icon(Icons.Default.Sensors, null, tint = if (c.live.active) Color(0xFFFF5252) else Color.White) }
                    IconButton({ vm.refresh() }) { Icon(Icons.Default.Refresh, null) }
                    IconButton({ showSettings = true }) { Icon(Icons.Default.Settings, null) }
                }
                ScrollableTabRow(tab, containerColor = Color.Transparent, contentColor = Gold, edgePadding = 8.dp) {
                    TABS.forEachIndexed { i, t -> Tab(tab == i, { tab = i }, text = { Text(if (i == 6 && vm.inbox.isNotEmpty()) "Inbox (" + vm.inbox.size + ")" else t, fontWeight = FontWeight.SemiBold) }) }
                }
                if (vm.busy) {
                    if (vm.progress >= 0f) LinearProgressIndicator({ vm.progress }, Modifier.fillMaxWidth(), color = Gold) else LinearProgressIndicator(Modifier.fillMaxWidth(), color = Gold)
                    if (vm.status.isNotBlank()) Text(vm.status, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp))
                }
                vm.err?.let { Text(it, color = Color(0xFFFF8A80), fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
            }
        },
        floatingActionButton = {
            if (tab != 6) ExtendedFloatingActionButton(
                onClick = { val k = TAB_KINDS[tab]; if (k == null) newAlbum = true else editing = Editing(k, null) },
                containerColor = Gold, contentColor = Color(0xFF1B1400), icon = { Icon(Icons.Default.Add, null) },
                text = { Text(if (TAB_KINDS[tab] == null) "Album" else "Ajouter", fontWeight = FontWeight.Bold) }
            )
        }
    ) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(bottom = 90.dp)) {
            val kind = TAB_KINDS[tab]
            if (tab == 6) inboxContent(vm) else when (kind) {
                Kind.AUDIO, Kind.CLIP, Kind.TEMOIGNAGE -> {
                    val kind: Kind = kind!!
                    val list = c.items(kind).sortedByDescending { it.date }
                    if (list.isEmpty()) item { Empty() }
                    items(list, key = { it.id }) { m ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Thumb(m.cover, Modifier.size(if (kind == Kind.AUDIO) 56.dp else 100.dp, if (kind == Kind.AUDIO) 56.dp else 58.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (m.id in c.featured) { Icon(Icons.Default.Star, null, tint = Gold, modifier = Modifier.size(15.dp)); Spacer(Modifier.width(3.dp)) }
                                    Text(m.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                Text(listOf(if (kind == Kind.TEMOIGNAGE) "" else c.albumTitle(m.album, "Album hafa"), (if (kind == Kind.TEMOIGNAGE) (if (m.mtype == "text") "Texte" else if (m.mtype == "audio") "Audio" else "Vidéo") else ""), fmtSize(m.size), fmtDate(m.date)).filter { it.isNotBlank() }.joinToString(" • "), fontSize = 12.sp, color = Color(0xFF8FA0CF))
                            }
                            IconButton({ editing = Editing(kind, m.id) }) { Icon(Icons.Default.Edit, null, tint = Gold) }
                            IconButton({ confirm = { vm.deleteMedia(kind, m.id) } }) { Icon(Icons.Default.Delete, null, tint = Color(0xFFFF8A80)) }
                        }
                    }
                }
                Kind.PAROLE -> {
                    val list = c.paroles.sortedByDescending { it.date }
                    if (list.isEmpty()) item { Empty() }
                    items(list, key = { it.id }) { p ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(p.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(listOf(c.albumTitle(p.album, ""), p.author).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { p.content.lines().firstOrNull() ?: "" }, fontSize = 12.sp, color = Color(0xFF8FA0CF), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton({ editing = Editing(Kind.PAROLE, p.id) }) { Icon(Icons.Default.Edit, null, tint = Gold) }
                            IconButton({ confirm = { vm.deleteParole(p.id) } }) { Icon(Icons.Default.Delete, null, tint = Color(0xFFFF8A80)) }
                        }
                    }
                }
                Kind.PHOTO -> {
                    val list = c.photos.sortedByDescending { it.date }
                    if (list.isEmpty()) item { Empty() }
                    items(list, key = { it.id }) { p ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Thumb(p.file, Modifier.size(64.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(p.title, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            IconButton({ editing = Editing(Kind.PHOTO, p.id) }) { Icon(Icons.Default.Edit, null, tint = Gold) }
                            IconButton({ confirm = { vm.deletePhoto(p.id) } }) { Icon(Icons.Default.Delete, null, tint = Color(0xFFFF8A80)) }
                        }
                    }
                }
                null -> {
                    if (c.albums.isEmpty()) item { Empty() }
                    items(c.albums, key = { it.id }) { a ->
                        val n = when (a.type) { "audio" -> c.audios.count { it.album == a.id }; "clip" -> c.clips.count { it.album == a.id }; else -> c.paroles.count { it.album == a.id } }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(when (a.type) { "audio" -> Icons.Default.Headphones; "clip" -> Icons.Default.Movie; else -> Icons.Default.MenuBook }, null, tint = Gold)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) { Text(a.title, fontWeight = FontWeight.SemiBold); Text("${when (a.type) { "audio" -> "Audio"; "clip" -> "Clip"; else -> "Paroles" }} • $n élément(s)", fontSize = 12.sp, color = Color(0xFF8FA0CF)) }
                            IconButton({ albumDialog = a }) { Icon(Icons.Default.Edit, null, tint = Gold) }
                            IconButton({ confirm = { vm.deleteAlbum(a.id) } }) { Icon(Icons.Default.Delete, null, tint = Color(0xFFFF8A80)) }
                        }
                    }
                }
            }
        }
    }

    confirm?.let { act ->
        AlertDialog(
            onDismissRequest = { confirm = null }, title = { Text("Supprimer ?") },
            text = { Text("Cette action est définitive (le fichier est aussi retiré du dépôt).") },
            confirmButton = { TextButton({ act(); confirm = null }) { Text("Supprimer", color = Color(0xFFFF8A80)) } },
            dismissButton = { TextButton({ confirm = null }) { Text("Annuler") } }
        )
    }
    albumDialog?.let { a ->
        var n by remember(a.id) { mutableStateOf(a.title) }
        AlertDialog(
            onDismissRequest = { albumDialog = null }, title = { Text("Renommer l'album") },
            text = { OutlinedTextField(n, { n = it }, singleLine = true, colors = fieldColors) },
            confirmButton = { TextButton({ vm.renameAlbum(a.id, n) { }; albumDialog = null }, enabled = n.isNotBlank()) { Text("OK", color = Gold) } },
            dismissButton = { TextButton({ albumDialog = null }) { Text("Annuler") } }
        )
    }
    if (newAlbum) {
        var n by remember { mutableStateOf("") }
        var type by remember { mutableStateOf("audio") }
        AlertDialog(
            onDismissRequest = { newAlbum = false }, title = { Text("Nouvel album") },
            text = {
                Column {
                    OutlinedTextField(n, { n = it }, singleLine = true, label = { Text("Nom") }, colors = fieldColors)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(type == "audio", { type = "audio" }); Text("Audio")
                        Spacer(Modifier.width(12.dp))
                        RadioButton(type == "clip", { type = "clip" }); Text("Clip")
                        Spacer(Modifier.width(12.dp))
                        RadioButton(type == "parole", { type = "parole" }); Text("Paroles")
                    }
                }
            },
            confirmButton = { TextButton({ vm.addAlbum(n, type) { }; newAlbum = false }, enabled = n.isNotBlank()) { Text("Créer", color = Gold) } },
            dismissButton = { TextButton({ newAlbum = false }) { Text("Annuler") } }
        )
    }
    if (showLive) {
        var lt by remember { mutableStateOf(c.live.title) }
        var lu by remember { mutableStateOf(c.live.url) }
        var la by remember { mutableStateOf(c.live.active) }
        AlertDialog(
            onDismissRequest = { showLive = false }, title = { Text("Live (Facebook / YouTube / TikTok)") },
            text = {
                Column {
                    OutlinedTextField(lt, { lt = it }, singleLine = true, label = { Text("Titre du direct") }, colors = fieldColors)
                    OutlinedTextField(lu, { lu = it }, singleLine = true, label = { Text("Lien du live (https://...)") }, colors = fieldColors, modifier = Modifier.padding(top = 8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                        Switch(la, { la = it }, colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFFFF5252)))
                        Spacer(Modifier.width(10.dp)); Text("Direct en cours (affiche la bannière LIVE)")
                    }
                }
            },
            confirmButton = { TextButton({ vm.saveLive(Live(lt.trim(), lu.trim(), la && lu.isNotBlank())) { }; showLive = false }) { Text("Enregistrer", color = Gold) } },
            dismissButton = { TextButton({ showLive = false }) { Text("Annuler") } }
        )
    }
    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false }, title = { Text("Paramètres") },
            text = { Text("Dépôt : ${Config.OWNER}/${Config.REPO}\nBranche : ${Config.BRANCH}\n\nSe déconnecter supprime le token de ce téléphone.") },
            confirmButton = { TextButton({ showSettings = false; vm.logout() }) { Text("Se déconnecter", color = Color(0xFFFF8A80)) } },
            dismissButton = { TextButton({ showSettings = false }) { Text("Fermer") } }
        )
    }
}

@Composable
private fun Empty() { Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { Text("Rien pour le moment — touchez « Ajouter »", color = Color.White.copy(0.6f)) } }

@Composable
private fun Thumb(path: String, mod: Modifier) {
    Box(mod.clip(RoundedCornerShape(12.dp)).background(CardBg), contentAlignment = Alignment.Center) {
        if (path.isNotBlank()) AsyncImage(Config.url(path), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(Icons.Default.MusicNote, null, tint = Gold.copy(0.7f))
    }
}

/* ---------------------------------------------------------------- Formulaire */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Editor(vm: AdminVM, kind: Kind, editId: String?, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val c = vm.catalog
    val mOld = remember(editId) { editId?.let { id -> c.items(kind).firstOrNull { it.id == id } } }
    val pOld = remember(editId) { if (kind == Kind.PAROLE) c.paroles.firstOrNull { it.id == editId } else null }
    val phOld = remember(editId) { if (kind == Kind.PHOTO) c.photos.firstOrNull { it.id == editId } else null }
    var title by remember { mutableStateOf(mOld?.title ?: pOld?.title ?: phOld?.title ?: "") }
    var artist by remember { mutableStateOf(mOld?.artist ?: "") }
    var content by remember { mutableStateOf(pOld?.content ?: mOld?.text ?: "") }
    var author by remember { mutableStateOf(pOld?.author ?: "") }
    var info by remember { mutableStateOf(pOld?.info ?: "") }
    var tType by remember { mutableStateOf(mOld?.let { if (it.mtype.isBlank()) "video" else it.mtype } ?: "video") }
    var albumSel by remember { mutableStateOf(mOld?.album ?: pOld?.album ?: "") }
    var newAlbum by remember { mutableStateOf("") }
    var file by remember { mutableStateOf<Uri?>(null) }
    var cover by remember { mutableStateOf<Uri?>(null) }
    var photos by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var featured by remember { mutableStateOf(editId != null && editId in c.featured) }
    var menu by remember { mutableStateOf(false) }

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u ->
        if (u != null) { file = u; if (title.isBlank()) title = Files.displayName(ctx, u).substringBeforeLast('.') }
    }
    val pickCover = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u -> if (u != null) cover = u }
    val pickPhotos = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { l -> if (l.isNotEmpty()) photos = l }
    var pendingPhoto by remember { mutableStateOf<Uri?>(null) }
    var pendingVideo by remember { mutableStateOf<Uri?>(null) }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = pendingPhoto
        if (ok && u != null) { if (kind == Kind.PHOTO) photos = photos + u else cover = u }
    }
    val takeVideo = rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { ok ->
        val u = pendingVideo
        if (ok && u != null) { file = u; if (title.isBlank()) title = "Vidéo " + fmtDate(System.currentTimeMillis()) }
    }
    fun newCapUri(ext: String): Uri =
        FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", File(ctx.cacheDir, "cap_" + System.nanoTime() + "." + ext))

    val isMedia = kind == Kind.AUDIO || kind == Kind.CLIP || kind == Kind.TEMOIGNAGE
    val tText = kind == Kind.TEMOIGNAGE && tType == "text"
    val wantsAudio = kind == Kind.AUDIO || (kind == Kind.TEMOIGNAGE && tType == "audio")
    val hasAlbum = kind == Kind.AUDIO || kind == Kind.CLIP || kind == Kind.PAROLE
    val albumTypeKey = when (kind) { Kind.CLIP -> "clip"; Kind.PAROLE -> "parole"; else -> "audio" }
    val albums = c.albums.filter { it.type == albumTypeKey }
    val albumLabel = when { albumSel == "__new" -> "+ Nouvel album"; albumSel.isBlank() -> "Album hafa (aucun)"; else -> c.albumTitle(albumSel, "Album hafa") }
    val albumValue = if (albumSel == "__new") "new:${newAlbum.trim()}" else albumSel
    val label = when (kind) { Kind.AUDIO -> "audio"; Kind.CLIP -> "clip"; Kind.TEMOIGNAGE -> "témoignage"; Kind.PAROLE -> "paroles"; else -> "photo" }
    val albumOk = albumSel != "__new" || newAlbum.isNotBlank()
    val valid = !vm.busy && when {
        kind == Kind.PHOTO -> if (editId == null) photos.isNotEmpty() else title.isNotBlank()
        kind == Kind.PAROLE -> title.isNotBlank() && content.isNotBlank() && albumOk
        tText -> title.isNotBlank() && content.isNotBlank()
        else -> title.isNotBlank() && (editId != null || file != null) && albumOk
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClose) { Icon(Icons.Default.ArrowBack, null) }
            Text(if (editId == null) "Ajouter : $label" else "Modifier : $label", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))

        if (kind == Kind.TEMOIGNAGE && editId == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("video" to "Vidéo", "audio" to "Audio", "text" to "Texte").forEach { (k, t) ->
                    FilterChip(tType == k, { tType = k; file = null }, label = { Text(t) })
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        if (isMedia && editId == null && !tText) {
            OutlinedButton({ pickFile.launch(if (wantsAudio) "audio/*" else "video/*") }, Modifier.fillMaxWidth().height(56.dp)) {
                Icon(Icons.Default.UploadFile, null, tint = Gold); Spacer(Modifier.width(8.dp))
                Text(file?.let { Files.displayName(ctx, it) } ?: "Choisir le fichier ${if (wantsAudio) "audio" else "vidéo"}", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(10.dp))
        }
        if (isMedia && editId == null && !tText) {
            if (wantsAudio) RecorderBox(ctx) { u -> file = u; if (title.isBlank()) title = "Audio " + fmtDate(System.currentTimeMillis()) }
            else OutlinedButton({ val u = newCapUri("mp4"); pendingVideo = u; takeVideo.launch(u) }, Modifier.fillMaxWidth().height(52.dp)) {
                Icon(Icons.Default.Videocam, null, tint = Gold); Spacer(Modifier.width(8.dp)); Text("Filmer maintenant (caméra)")
            }
            Spacer(Modifier.height(10.dp))
        }
        if (kind == Kind.PHOTO && editId == null) {
            OutlinedButton({ pickPhotos.launch("image/*") }, Modifier.fillMaxWidth().height(56.dp)) {
                Icon(Icons.Default.AddPhotoAlternate, null, tint = Gold); Spacer(Modifier.width(8.dp))
                Text(if (photos.isEmpty()) "Choisir des photos (plusieurs possibles)" else "${photos.size} photo(s) choisie(s)")
            }
            OutlinedButton({ val u = newCapUri("jpg"); pendingPhoto = u; takePhoto.launch(u) }, Modifier.fillMaxWidth().height(52.dp).padding(top = 8.dp)) {
                Icon(Icons.Default.PhotoCamera, null, tint = Gold); Spacer(Modifier.width(8.dp)); Text("Prendre une photo maintenant")
            }
            Spacer(Modifier.height(10.dp))
        }

        OutlinedTextField(title, { title = it }, label = { Text(if (kind == Kind.PHOTO) "Titre (facultatif)" else "Titre") }, singleLine = kind != Kind.PAROLE, colors = fieldColors, modifier = Modifier.fillMaxWidth())

        if (isMedia) {
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(artist, { artist = it }, label = { Text(if (kind == Kind.TEMOIGNAGE) "Intervenant (facultatif)" else "Artiste / chorale (facultatif)") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
        }
        if (kind == Kind.PAROLE) {
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(author, { author = it }, label = { Text("Auteur / compositeur (facultatif)") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(info, { info = it }, label = { Text("Date / source / numéro (facultatif)") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
        }
        if (hasAlbum) {
            Spacer(Modifier.height(10.dp))
            ExposedDropdownMenuBox(menu, { menu = it }) {
                OutlinedTextField(albumLabel, {}, readOnly = true, label = { Text("Album") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(menu) }, colors = fieldColors, modifier = Modifier.menuAnchor().fillMaxWidth())
                ExposedDropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("Album hafa (aucun)") }, { albumSel = ""; menu = false })
                    albums.forEach { a -> DropdownMenuItem({ Text(a.title) }, { albumSel = a.id; menu = false }) }
                    DropdownMenuItem({ Text("+ Nouvel album", color = Gold) }, { albumSel = "__new"; menu = false })
                }
            }
            if (albumSel == "__new") OutlinedTextField(newAlbum, { newAlbum = it }, label = { Text("Nom du nouvel album") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        }
        if (kind == Kind.PAROLE || kind == Kind.TEMOIGNAGE) {
            Spacer(Modifier.height(10.dp))
            val lbl = when { kind == Kind.PAROLE -> "Contenu (paroles) — séparez les couplets par une ligne vide ; « Fiverenana » en 1re ligne d'un bloc = refrain"; tText -> "Texte du témoignage"; else -> "Légende / description (facultatif)" }
            OutlinedTextField(content, { content = it }, label = { Text(lbl) }, colors = fieldColors, modifier = Modifier.fillMaxWidth().heightIn(min = if (kind == Kind.PAROLE) 300.dp else if (tText) 220.dp else 90.dp))
        }
        if (tText) {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ pickCover.launch("image/*") }, Modifier.weight(1f).height(52.dp)) {
                    Icon(Icons.Default.Image, null, tint = Gold); Spacer(Modifier.width(6.dp)); Text("Image (galerie)", maxLines = 1)
                }
                OutlinedButton({ val u = newCapUri("jpg"); pendingPhoto = u; takePhoto.launch(u) }, Modifier.weight(1f).height(52.dp)) {
                    Icon(Icons.Default.PhotoCamera, null, tint = Gold); Spacer(Modifier.width(6.dp)); Text("Prendre photo", maxLines = 1)
                }
            }
            if (cover != null) Text("✓ Image ajoutée : " + Files.displayName(ctx, cover!!), color = GoldL, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
        }
        if (isMedia && !tText) {
            Spacer(Modifier.height(12.dp))
            OutlinedButton({ pickCover.launch("image/*") }, Modifier.fillMaxWidth().height(52.dp)) {
                Icon(Icons.Default.Image, null, tint = Gold); Spacer(Modifier.width(8.dp))
                Text(
                    when {
                        cover != null -> "Image : ${Files.displayName(ctx, cover!!)}"
                        wantsAudio -> "Image de fond (facultatif — sinon automatique)"
                        else -> "Miniature (facultatif — sinon générée de la vidéo)"
                    }, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (isMedia) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            Switch(featured, { featured = it }, colors = SwitchDefaults.colors(checkedTrackColor = Gold, checkedThumbColor = Color(0xFF1B1400)))
            Spacer(Modifier.width(10.dp)); Text("Mettre « À la une » sur l'accueil")
        }

        if (vm.busy) {
            Spacer(Modifier.height(12.dp))
            if (vm.progress >= 0f) LinearProgressIndicator({ vm.progress }, Modifier.fillMaxWidth(), color = Gold) else LinearProgressIndicator(Modifier.fillMaxWidth(), color = Gold)
            Text(vm.status, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        }
        vm.err?.let { Text(it, color = Color(0xFFFF8A80), modifier = Modifier.padding(top = 10.dp)) }
        Spacer(Modifier.height(18.dp))
        Button(
            {
                when {
                    kind == Kind.PHOTO && editId == null -> vm.addPhotos(photos, title, onClose)
                    kind == Kind.PHOTO -> vm.editPhoto(editId!!, title, onClose)
                    kind == Kind.PAROLE -> vm.saveParole(editId, title, content, albumValue, author, info, onClose)
                    editId == null -> vm.addMedia(kind, title, albumValue, artist, file, cover, featured, if (kind == Kind.TEMOIGNAGE) tType else "", if (kind == Kind.TEMOIGNAGE) content else "", onClose)
                    else -> vm.editMedia(kind, editId, title, albumValue, artist, cover, featured, if (kind == Kind.TEMOIGNAGE) content else "", onClose)
                }
            },
            enabled = valid, colors = gold, modifier = Modifier.fillMaxWidth().height(54.dp)
        ) { Icon(Icons.Default.CloudUpload, null); Spacer(Modifier.width(8.dp)); Text(if (editId == null) "Envoyer" else "Enregistrer", fontWeight = FontWeight.Bold, fontSize = 17.sp) }
        Spacer(Modifier.height(30.dp))
    }
}


/* ---------------------------------------------------------------- Enregistreur audio direct */
@Composable
private fun RecorderBox(ctx: Context, onSaved: (Uri) -> Unit) {
    var rec by remember { mutableStateOf<MediaRecorder?>(null) }
    var out by remember { mutableStateOf<File?>(null) }
    var secs by remember { mutableIntStateOf(0) }
    var err by remember { mutableStateOf<String?>(null) }

    fun start() {
        try {
            val f = File(ctx.cacheDir, "rec_" + System.currentTimeMillis() + ".m4a")
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else @Suppress("DEPRECATION") MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(96000)
            r.setAudioSamplingRate(44100)
            r.setOutputFile(f.absolutePath)
            r.prepare(); r.start()
            out = f; secs = 0; rec = r; err = null
        } catch (e: Exception) { err = "Micro indisponible : " + (e.message ?: "") }
    }
    fun stop() {
        val r = rec
        try { r?.stop() } catch (_: Exception) {}
        try { r?.release() } catch (_: Exception) {}
        rec = null
        out?.let { if (it.length() > 1000) onSaved(Uri.fromFile(it)) }
    }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) start() else err = "Permission micro refusée" }
    LaunchedEffect(rec) { while (rec != null) { delay(1000); secs++ } }
    DisposableEffect(Unit) { onDispose { try { rec?.release() } catch (_: Exception) {} } }

    Column {
        if (rec == null) OutlinedButton(
            {
                if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start()
                else perm.launch(Manifest.permission.RECORD_AUDIO)
            }, Modifier.fillMaxWidth().height(52.dp)
        ) { Icon(Icons.Default.Mic, null, tint = Gold); Spacer(Modifier.width(8.dp)); Text("Enregistrer maintenant (micro)") }
        else Button(
            { stop() }, Modifier.fillMaxWidth().height(52.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F), contentColor = Color.White)
        ) { Icon(Icons.Default.Stop, null); Spacer(Modifier.width(8.dp)); Text("Arrêter • %d:%02d".format(secs / 60, secs % 60), fontWeight = FontWeight.Bold) }
        err?.let { Text(it, color = Color(0xFFFF8A80), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)) }
    }
}


/* ---------------------------------------------------------------- Inbox (témoignages envoyés par les utilisateurs) */
private fun LazyListScope.inboxContent(vm: AdminVM) {
    if (vm.fbUser == null) { item { InboxLogin(vm) }; return }
    item {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Connecté : " + vm.fbUser, fontSize = 12.sp, color = Color(0xFF8FA0CF), modifier = Modifier.weight(1f))
            TextButton({ vm.loadInbox() }) { Text("Actualiser", color = Gold) }
            TextButton({ vm.fbLogout() }) { Text("Quitter", color = Color(0xFFFF8A80)) }
        }
    }
    if (vm.inbox.isEmpty()) item { Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { Text("Aucun témoignage en attente", color = Color.White.copy(0.6f)) } }
    items(vm.inbox, key = { it.id }) { InboxCard(vm, it) }
}

@Composable
private fun InboxLogin(vm: AdminVM) {
    var email by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Text("Connexion Firebase (compte admin)", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        Text("Nécessaire pour lire l'inbox et envoyer les mises à jour immédiates aux utilisateurs.", fontSize = 12.sp, color = Color(0xFF8FA0CF), modifier = Modifier.padding(vertical = 6.dp))
        OutlinedTextField(email, { email = it }, singleLine = true, label = { Text("E-mail") }, colors = fieldColors, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(pw, { pw = it }, singleLine = true, label = { Text("Mot de passe") }, visualTransformation = PasswordVisualTransformation(), colors = fieldColors, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        msg?.let { Text(it, color = Color(0xFFFF8A80), modifier = Modifier.padding(top = 6.dp)) }
        Button({ msg = null; vm.fbLogin(email, pw) { msg = it } }, enabled = email.isNotBlank() && pw.isNotBlank() && !vm.busy, colors = gold, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(50.dp)) {
            Text("Se connecter", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun InboxCard(vm: AdminVM, item: InboxItem) {
    val ctx = LocalContext.current
    var approve by remember(item.id) { mutableStateOf(false) }
    var delete by remember(item.id) { mutableStateOf(false) }
    var title by remember(item.id) { mutableStateOf(item.title) }
    val bmp = remember(item.photo) {
        runCatching { val b = Base64.decode(item.photo, Base64.NO_WRAP); BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap() }.getOrNull()
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(18.dp)).background(Color(0x1FFFFFFF)).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(when (item.type) { "audio" -> Icons.Default.Mic; "video" -> Icons.Default.Videocam; else -> Icons.Default.FormatQuote }, null, tint = Gold)
            Spacer(Modifier.width(10.dp))
            Text(item.title, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
        }
        Text(
            listOf(item.name.ifBlank { "Tsy fantatra" }, fmtDate(item.at), fmtSize(item.size)).filter { it.isNotBlank() }.joinToString(" • "),
            fontSize = 12.sp, color = Color(0xFF8FA0CF), modifier = Modifier.padding(top = 2.dp)
        )
        if (item.text.isNotBlank()) Text(item.text, fontSize = 14.sp, maxLines = 8, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        bmp?.let { Image(it, null, Modifier.fillMaxWidth().heightIn(max = 220.dp).padding(top = 8.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop) }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (item.type != "text") OutlinedButton({
                vm.previewInbox(item) { uri, mime ->
                    try { ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) } catch (_: Exception) {}
                }
            }, enabled = !vm.busy) { Text("Aperçu") }
            Button({ approve = true }, enabled = !vm.busy, colors = gold) { Text("Approuver", fontWeight = FontWeight.Bold) }
            OutlinedButton({ delete = true }, enabled = !vm.busy) { Text("Rejeter", color = Color(0xFFFF8A80)) }
        }
    }
    if (approve) AlertDialog(
        onDismissRequest = { approve = false }, title = { Text("Publier ce témoignage ?") },
        text = { OutlinedTextField(title, { title = it }, singleLine = true, label = { Text("Titre publié") }, colors = fieldColors) },
        confirmButton = { TextButton({ approve = false; vm.approveInbox(item, title) { } }, enabled = title.isNotBlank()) { Text("Publier", color = Gold) } },
        dismissButton = { TextButton({ approve = false }) { Text("Annuler") } }
    )
    if (delete) AlertDialog(
        onDismissRequest = { delete = false }, title = { Text("Rejeter et supprimer ?") },
        text = { Text("Le témoignage et ses fichiers seront supprimés de l'inbox.") },
        confirmButton = { TextButton({ delete = false; vm.rejectInbox(item) }) { Text("Supprimer", color = Color(0xFFFF8A80)) } },
        dismissButton = { TextButton({ delete = false }) { Text("Annuler") } }
    )
}
