package mg.jimpraise.admin

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.tasks.await
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mg.jimpraise.core.*
import java.io.File

data class InboxItem(
    val id: String, val title: String, val name: String, val type: String, val text: String,
    val photo: String, val chunks: Int, val size: Long, val at: Long
)

const val MAX_BYTES = 1900L * 1024 * 1024
const val REPO_MAX = 20L * 1024 * 1024

class AdminVM(app: Application) : AndroidViewModel(app) {
    private val ctx: Context = app.applicationContext
    private val sp: SharedPreferences = try {
        EncryptedSharedPreferences.create(
            ctx, "admin_secure", MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV, EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (e: Exception) { ctx.getSharedPreferences("admin_plain", Context.MODE_PRIVATE) }

    var token by mutableStateOf(sp.getString("token", "") ?: "")
    var catalog by mutableStateOf(Catalog())
    var busy by mutableStateOf(false)
    var progress by mutableFloatStateOf(-1f)
    var status by mutableStateOf("")
    var err by mutableStateOf<String?>(null)

    private val gh get() = GitHub(token, ctx.cacheDir)

    init { if (token.isNotBlank()) refresh() }

    fun saveToken(t: String, onDone: (String?) -> Unit) {
        viewModelScope.launch {
            busy = true
            val err = GitHub(t.trim(), ctx.cacheDir).check()
            if (err == null) { token = t.trim(); sp.edit().putString("token", token).apply(); refresh() }
            busy = false
            onDone(err)
        }
    }
    fun logout() { sp.edit().remove("token").apply(); token = ""; catalog = Catalog() }

    fun refresh() = task { noPing = true; status = "Chargement…"; catalog = gh.loadCatalog().first }

    private var noPing = false

    /** Signale aux applis utilisateur ouvertes qu'il y a du nouveau (mise à jour immédiate). Sans effet si l'admin n'est pas connecté à Firebase. */
    private suspend fun pingUsers() {
        try {
            val u = FirebaseAuth.getInstance().currentUser
            if (u != null && !u.isAnonymous)
                FirebaseFirestore.getInstance().collection("meta").document("catalog").set(mapOf("updated" to System.currentTimeMillis())).await()
        } catch (_: Exception) {}
    }

    private fun task(onDone: () -> Unit = {}, block: suspend () -> Unit) {
        viewModelScope.launch {
            busy = true; progress = -1f; err = null
            var ok = false
            noPing = false
            val before = catalog.updated
            try { block(); ok = true } catch (e: Exception) { err = (if (status.isNotBlank()) "[$status] " else "") + (e.message ?: "Erreur") }
            busy = false; status = ""; progress = -1f
            if (ok && !noPing && catalog.updated != before) pingUsers()
            if (ok) onDone()
        }
    }

    private fun albumType(k: Kind) = when (k) { Kind.CLIP -> "clip"; Kind.PAROLE -> "parole"; else -> "audio" }
    private fun newAlbumOf(kind: Kind, album: String): Album? =
        if (album.startsWith("new:")) Album(newId(), album.removePrefix("new:").trim(), albumType(kind)) else null

    /** album : "" = Album hafa, id existant, ou "new:Nom" pour créer. file == null → témoignage texte. */
    fun addMedia(
        kind: Kind, title: String, album: String, artist: String, file: Uri?, cover: Uri?, featured: Boolean,
        mtype: String, text: String, onDone: () -> Unit
    ) = task(onDone) { doAddMedia(kind, title, album, artist, file, cover, featured, mtype, text) }

    private suspend fun doAddMedia(
        kind: Kind, title: String, album: String, artist: String, file: Uri?, cover: Uri?, featured: Boolean,
        mtype: String, text: String
    ) {
        val g = gh; val id = newId()
        var src: File? = null; var path = ""; var coverFile: File? = null
        if (file != null) {
            val r = withContext(Dispatchers.IO) {
                status = "Préparation du fichier…"
                val name = Files.displayName(ctx, file)
                val isAudio = kind == Kind.AUDIO || mtype == "audio"
                val ext = Files.ext(name, if (isAudio) "mp3" else "mp4")
                val f = Files.copyToCache(ctx, file, "$id.$ext")
                val cf = File(ctx.cacheDir, "cover_$id.jpg")
                val cv: File? = when {
                    cover != null -> Files.downscale(ctx, cover, 1080, cf)
                    isAudio -> Files.embeddedArt(ctx, file, cf)
                    else -> Files.videoThumb(ctx, file, cf)
                }
                Triple(f, "media/${kind.dir}/$id.$ext", cv)
            }
            src = r.first; path = r.second; coverFile = r.third
        } else if (cover != null) {
            coverFile = withContext(Dispatchers.IO) { Files.downscale(ctx, cover, 1080, File(ctx.cacheDir, "cover_$id.jpg")) }
        }
        val srcF = src
        val sz = srcF?.length() ?: 0L
        if (sz > MAX_BYTES) error("Fichier trop gros (${fmtSize(sz)}). Limite : ~1,9 Go.")
        var finalPath = ""
        if (srcF != null) {
            status = "Envoi du fichier…"
            finalPath = if (sz > REPO_MAX) g.uploadAsset(srcF, path.substringAfterLast('/')) { progress = it }
            else { g.put(path, srcF, "Ajout ${kind.dir} : $title") { progress = it }; path }
        }
        var coverPath = ""
        val cf2 = coverFile
        if (cf2 != null) {
            status = "Envoi de l'image…"; progress = -1f
            coverPath = "media/covers/$id.jpg"; g.put(coverPath, cf2, "Image : $title")
        }
        status = "Mise à jour du catalogue…"
        val newAlbum = newAlbumOf(kind, album)
        val m = Media(id, title.trim(), finalPath, newAlbum?.id ?: album, artist.trim(), coverPath, System.currentTimeMillis(), sz, mtype, text.trim())
        catalog = g.mutate("Catalogue : +$title") { c ->
            var n = c.copy(albums = c.albums + listOfNotNull(newAlbum))
            n = n.withItems(kind, n.items(kind) + m)
            if (featured) n = n.copy(featured = (listOf(id) + n.featured).distinct().take(6))
            n
        }
        srcF?.delete(); cf2?.delete()
    }

    fun editMedia(kind: Kind, id: String, title: String, album: String, artist: String, cover: Uri?, featured: Boolean, text: String, onDone: () -> Unit) =
        task(onDone) {
            val g = gh
            val old = catalog.items(kind).firstOrNull { it.id == id } ?: error("Introuvable")
            var coverPath = old.cover
            if (cover != null) {
                status = "Envoi de l'image…"
                val f = withContext(Dispatchers.IO) { Files.downscale(ctx, cover, 1080, File(ctx.cacheDir, "cover_$id.jpg")) }
                coverPath = "media/covers/$id-${newId()}.jpg"; g.put(coverPath, f, "Image : $title"); f.delete()
            }
            val newAlbum = newAlbumOf(kind, album)
            status = "Mise à jour…"
            catalog = g.mutate("Modif : $title") { c ->
                var n = c.copy(albums = c.albums + listOfNotNull(newAlbum))
                n = n.withItems(kind, n.items(kind).map {
                    if (it.id == id) it.copy(title = title.trim(), album = newAlbum?.id ?: album, artist = artist.trim(), cover = coverPath, text = text.trim()) else it
                })
                n.copy(featured = if (featured) (listOf(id) + n.featured).distinct().take(6) else n.featured - id)
            }
            if (cover != null && old.cover.isNotBlank() && old.cover != coverPath) runCatching { g.delete(old.cover) }
        }

    fun saveLive(live: Live, onDone: () -> Unit) = task(onDone) {
        catalog = gh.mutate("Live") { c -> c.copy(live = live) }
    }

    fun deleteMedia(kind: Kind, id: String) = task {
        val g = gh
        val old = catalog.items(kind).firstOrNull { it.id == id } ?: return@task
        status = "Suppression…"
        catalog = g.mutate("Suppression : ${old.title}") { c -> c.withItems(kind, c.items(kind).filter { it.id != id }).copy(featured = c.featured - id) }
        if (old.file.isNotBlank()) runCatching { if (old.file.startsWith("http")) g.deleteAsset(old.file) else g.delete(old.file) }
        if (old.cover.isNotBlank()) runCatching { g.delete(old.cover) }
    }

    fun saveParole(id: String?, title: String, content: String, album: String, author: String, info: String, onDone: () -> Unit) = task(onDone) {
        val newAlbum = newAlbumOf(Kind.PAROLE, album)
        val alb = newAlbum?.id ?: album
        catalog = gh.mutate("Paroles : $title") { c ->
            val base = c.copy(albums = c.albums + listOfNotNull(newAlbum))
            if (id == null) base.copy(paroles = base.paroles + Parole(newId(), title.trim(), content.trim(), alb, System.currentTimeMillis(), author.trim(), info.trim()))
            else base.copy(paroles = base.paroles.map { if (it.id == id) it.copy(title = title.trim(), content = content.trim(), album = alb, author = author.trim(), info = info.trim()) else it })
        }
    }
    fun deleteParole(id: String) = task { catalog = gh.mutate("Suppression paroles") { c -> c.copy(paroles = c.paroles.filter { it.id != id }) } }

    fun addPhotos(uris: List<Uri>, title: String, onDone: () -> Unit) = task(onDone) {
        val g = gh
        val added = mutableListOf<Photo>()
        uris.forEachIndexed { i, u ->
            status = "Photo ${i + 1}/${uris.size}…"; progress = i.toFloat() / uris.size
            val id = newId()
            val f = withContext(Dispatchers.IO) { Files.downscale(ctx, u, 1920, File(ctx.cacheDir, "ph_$id.jpg")) }
            val path = "media/photos/$id.jpg"
            g.put(path, f, "Photo : $id"); f.delete()
            val t = when {
                title.isBlank() -> Files.displayName(ctx, u).substringBeforeLast('.')
                uris.size > 1 -> "${title.trim()} ${i + 1}"
                else -> title.trim()
            }
            added += Photo(id, t, path, System.currentTimeMillis() + i)
        }
        catalog = g.mutate("Catalogue : +${added.size} photo(s)") { c -> c.copy(photos = c.photos + added) }
    }
    fun editPhoto(id: String, title: String, onDone: () -> Unit) = task(onDone) {
        catalog = gh.mutate("Photo : $title") { c -> c.copy(photos = c.photos.map { if (it.id == id) it.copy(title = title.trim()) else it }) }
    }
    fun deletePhoto(id: String) = task {
        val g = gh; val old = catalog.photos.firstOrNull { it.id == id } ?: return@task
        catalog = g.mutate("Suppression photo") { c -> c.copy(photos = c.photos.filter { it.id != id }) }
        if (old.file.isNotBlank()) runCatching { if (old.file.startsWith("http")) g.deleteAsset(old.file) else g.delete(old.file) }
    }

    fun addAlbum(title: String, type: String, onDone: () -> Unit) = task(onDone) {
        catalog = gh.mutate("Album : $title") { c -> c.copy(albums = c.albums + Album(newId(), title.trim(), type)) }
    }
    fun renameAlbum(id: String, title: String, onDone: () -> Unit) = task(onDone) {
        catalog = gh.mutate("Album : $title") { c -> c.copy(albums = c.albums.map { if (it.id == id) it.copy(title = title.trim()) else it }) }
    }
    fun deleteAlbum(id: String) = task {
        catalog = gh.mutate("Suppression album") { c ->
            c.copy(
                albums = c.albums.filter { it.id != id },
                audios = c.audios.map { if (it.album == id) it.copy(album = "") else it },
                clips = c.clips.map { if (it.album == id) it.copy(album = "") else it },
                paroles = c.paroles.map { if (it.album == id) it.copy(album = "") else it }
            )
        }
    }

    /* ---------------------------------------------------------------- Inbox Firebase */
    var fbUser by mutableStateOf(FirebaseAuth.getInstance().currentUser?.takeIf { !it.isAnonymous }?.email)
    var inbox by mutableStateOf<List<InboxItem>>(emptyList())
    var inboxLoaded by mutableStateOf(false)

    fun fbLogin(email: String, pw: String, onDone: (String?) -> Unit) {
        viewModelScope.launch {
            busy = true
            try {
                FirebaseAuth.getInstance().signInWithEmailAndPassword(email.trim(), pw).await()
                fbUser = FirebaseAuth.getInstance().currentUser?.email
                inbox = fetchInbox(); inboxLoaded = true
                onDone(null)
            } catch (e: Exception) { onDone(e.message ?: "Erreur") }
            busy = false
        }
    }
    fun fbLogout() { FirebaseAuth.getInstance().signOut(); fbUser = null; inbox = emptyList(); inboxLoaded = false }

    private suspend fun fetchInbox(): List<InboxItem> {
        val snap = FirebaseFirestore.getInstance().collection("inbox").orderBy("createdAt", Query.Direction.DESCENDING).get().await()
        return snap.documents.map { d ->
            InboxItem(
                d.id, d.getString("title") ?: "", d.getString("name") ?: "", d.getString("type") ?: "text", d.getString("text") ?: "",
                d.getString("photo") ?: "", (d.getLong("chunks") ?: 0L).toInt(), d.getLong("size") ?: 0L,
                d.getTimestamp("createdAt")?.toDate()?.time ?: 0L
            )
        }
    }
    fun loadInbox() = task { noPing = true; status = "Chargement de l'inbox…"; inbox = fetchInbox(); inboxLoaded = true }

    private suspend fun assemble(item: InboxItem): Pair<File?, File?> {
        var media: File? = null
        if (item.type != "text" && item.chunks > 0) {
            val snap = FirebaseFirestore.getInstance().collection("inbox").document(item.id).collection("chunks").get().await()
            val parts = snap.documents.sortedBy { it.getLong("i") ?: 0L }.map { it.getString("d") ?: "" }
            val f = File(ctx.cacheDir, "inbox_" + item.id + (if (item.type == "audio") ".m4a" else ".mp4"))
            withContext(Dispatchers.IO) { f.outputStream().use { o -> parts.forEach { o.write(Base64.decode(it, Base64.NO_WRAP)) } } }
            media = f
        }
        var photo: File? = null
        if (item.photo.isNotBlank()) {
            val pf = File(ctx.cacheDir, "inbox_" + item.id + ".jpg")
            withContext(Dispatchers.IO) { pf.writeBytes(Base64.decode(item.photo, Base64.NO_WRAP)) }
            photo = pf
        }
        return media to photo
    }

    private suspend fun deleteInboxDoc(id: String) {
        val doc = FirebaseFirestore.getInstance().collection("inbox").document(id)
        val chunks = doc.collection("chunks").get().await()
        for (d in chunks.documents) d.reference.delete().await()
        doc.delete().await()
    }

    fun previewInbox(item: InboxItem, onReady: (Uri, String) -> Unit) = task {
        status = "Préparation de l'aperçu…"
        val (m, _) = assemble(item)
        if (m != null) onReady(FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", m), if (item.type == "audio") "audio/*" else "video/*")
    }

    /** Publie le témoignage dans le catalogue GitHub puis supprime l'élément de la boîte. */
    fun approveInbox(item: InboxItem, title: String, onDone: () -> Unit) = task(onDone) {
        status = "Récupération du média…"
        val (m, p) = assemble(item)
        doAddMedia(Kind.TEMOIGNAGE, title, "", item.name, m?.let { Uri.fromFile(it) }, p?.let { Uri.fromFile(it) }, false, item.type, item.text)
        status = "Nettoyage de l'inbox…"
        deleteInboxDoc(item.id)
        inbox = inbox.filter { it.id != item.id }
        m?.delete(); p?.delete()
    }

    fun rejectInbox(item: InboxItem) = task {
        status = "Suppression…"
        deleteInboxDoc(item.id)
        inbox = inbox.filter { it.id != item.id }
    }
}
