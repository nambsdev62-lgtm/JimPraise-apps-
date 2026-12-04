package mg.jimpraise.admin

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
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

    fun refresh() = task { status = "Chargement…"; catalog = gh.loadCatalog().first }

    private fun task(onDone: () -> Unit = {}, block: suspend () -> Unit) {
        viewModelScope.launch {
            busy = true; progress = -1f; err = null
            var ok = false
            try { block(); ok = true } catch (e: Exception) { err = e.message ?: "Erreur" }
            busy = false; status = ""; progress = -1f
            if (ok) onDone()
        }
    }

    /** album : "" = Album hafa, id existant, ou "new:Nom" pour créer. */
    fun addMedia(kind: Kind, title: String, album: String, artist: String, file: Uri, cover: Uri?, featured: Boolean, onDone: () -> Unit) =
        task(onDone) {
            val g = gh; val id = newId()
            val (src, path, coverFile) = withContext(Dispatchers.IO) {
                status = "Préparation du fichier…"
                val name = Files.displayName(ctx, file)
                val ext = Files.ext(name, if (kind == Kind.AUDIO) "mp3" else "mp4")
                val f = Files.copyToCache(ctx, file, "$id.$ext")
                val cf = File(ctx.cacheDir, "cover_$id.jpg")
                val cv: File? = when {
                    cover != null -> Files.downscale(ctx, cover, 1080, cf)
                    kind == Kind.AUDIO -> Files.embeddedArt(ctx, file, cf)
                    else -> Files.videoThumb(ctx, file, cf)
                }
                Triple(f, "media/${kind.dir}/$id.$ext", cv)
            }
            if (src.length() > MAX_BYTES) { error("Fichier trop gros (${fmtSize(src.length())}). Limite : ~1,9 Go.") }
            status = "Envoi du fichier…"
            val finalPath = if (src.length() > REPO_MAX) g.uploadAsset(src, path.substringAfterLast('/')) { progress = it } else { g.put(path, src, "Ajout ${kind.dir} : $title") { progress = it }; path }
            var coverPath = ""
            if (coverFile != null) {
                status = "Envoi de l'image…"; progress = -1f
                coverPath = "media/covers/$id.jpg"; g.put(coverPath, coverFile, "Image : $title")
            }
            status = "Mise à jour du catalogue…"
            val newAlbum = if (album.startsWith("new:")) Album(newId(), album.removePrefix("new:").trim(), if (kind == Kind.AUDIO) "audio" else "clip") else null
            val m = Media(id, title.trim(), finalPath, newAlbum?.id ?: album, artist.trim(), coverPath, System.currentTimeMillis(), src.length())
            catalog = g.mutate("Catalogue : +$title") { c ->
                var n = c.copy(albums = c.albums + listOfNotNull(newAlbum))
                n = n.withItems(kind, n.items(kind) + m)
                if (featured && kind != Kind.PAROLE) n = n.copy(featured = (listOf(id) + n.featured).distinct().take(6))
                n
            }
            src.delete(); coverFile?.delete()
        }

    fun editMedia(kind: Kind, id: String, title: String, album: String, artist: String, cover: Uri?, featured: Boolean, onDone: () -> Unit) =
        task(onDone) {
            val g = gh
            val old = catalog.items(kind).firstOrNull { it.id == id } ?: error("Introuvable")
            var coverPath = old.cover
            if (cover != null) {
                status = "Envoi de l'image…"
                val f = withContext(Dispatchers.IO) { Files.downscale(ctx, cover, 1080, File(ctx.cacheDir, "cover_$id.jpg")) }
                coverPath = "media/covers/$id-${newId()}.jpg"; g.put(coverPath, f, "Image : $title"); f.delete()
            }
            val newAlbum = if (album.startsWith("new:")) Album(newId(), album.removePrefix("new:").trim(), if (kind == Kind.AUDIO) "audio" else "clip") else null
            status = "Mise à jour…"
            catalog = g.mutate("Modif : $title") { c ->
                var n = c.copy(albums = c.albums + listOfNotNull(newAlbum))
                n = n.withItems(kind, n.items(kind).map { if (it.id == id) it.copy(title = title.trim(), album = newAlbum?.id ?: album, artist = artist.trim(), cover = coverPath) else it })
                n.copy(featured = if (featured) (listOf(id) + n.featured).distinct().take(6) else n.featured - id)
            }
            if (cover != null && old.cover.isNotBlank() && old.cover != coverPath) runCatching { g.delete(old.cover) }
        }

    fun deleteMedia(kind: Kind, id: String) = task {
        val g = gh
        val old = catalog.items(kind).firstOrNull { it.id == id } ?: return@task
        status = "Suppression…"
        catalog = g.mutate("Suppression : ${old.title}") { c -> c.withItems(kind, c.items(kind).filter { it.id != id }).copy(featured = c.featured - id) }
        runCatching { if (old.file.startsWith("http")) g.deleteAsset(old.file) else g.delete(old.file) }
        if (old.cover.isNotBlank()) runCatching { g.delete(old.cover) }
    }

    fun saveParole(id: String?, title: String, content: String, album: String, onDone: () -> Unit) = task(onDone) {
        val g = gh
        catalog = g.mutate("Paroles : $title") { c ->
            if (id == null) c.copy(paroles = c.paroles + Parole(newId(), title.trim(), content.trim(), album, System.currentTimeMillis()))
            else c.copy(paroles = c.paroles.map { if (it.id == id) it.copy(title = title.trim(), content = content.trim(), album = album) else it })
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
        runCatching { if (old.file.startsWith("http")) g.deleteAsset(old.file) else g.delete(old.file) }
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
}
