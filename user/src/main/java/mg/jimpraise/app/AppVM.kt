package mg.jimpraise.app

import android.app.Application
import android.app.DownloadManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import mg.jimpraise.core.*

class Store(ctx: Context) {
    private val sp = ctx.getSharedPreferences("jimpraise", Context.MODE_PRIVATE)
    var lang: String
        get() = sp.getString("lang", "") ?: ""
        set(v) { sp.edit().putString("lang", v).apply() }
    var favs: Set<String>
        get() = sp.getStringSet("favs", emptySet())?.toSet() ?: emptySet()
        set(v) { sp.edit().putStringSet("favs", v.toSet()).apply() }
    var lastSeen: Long
        get() = sp.getLong("seen", 0L)
        set(v) { sp.edit().putLong("seen", v).apply() }
    var lastNotified: Long
        get() = sp.getLong("notified", 0L)
        set(v) { sp.edit().putLong("notified", v).apply() }
    var bibleTr: Int
        get() = sp.getInt("bibleTr", 1)
        set(x) { sp.edit().putInt("bibleTr", x).apply() }
    var bibleBook: Int
        get() = sp.getInt("bibleBook", 400)
        set(x) { sp.edit().putInt("bibleBook", x).apply() }
    var bibleChap: Int
        get() = sp.getInt("bibleChap", 1)
        set(x) { sp.edit().putInt("bibleChap", x).apply() }
    var lastBible: String
        get() = sp.getString("lastBible", "") ?: ""
        set(v) { sp.edit().putString("lastBible", v).apply() }
    var cached: String?
        get() = sp.getString("catalog", null)
        set(v) { sp.edit().putString("catalog", v).apply() }
}

class AudioCtl(private val ctx: Context) {
    var controller by mutableStateOf<MediaController?>(null)
    var queue by mutableStateOf<List<Media>>(emptyList())
    var index by mutableIntStateOf(0)
    var playing by mutableStateOf(false)
    var shuffle by mutableStateOf(false)
    var repeat by mutableIntStateOf(Player.REPEAT_MODE_OFF)
    var speed by mutableFloatStateOf(1f)
    var sleepAt by mutableLongStateOf(0L)
    val fallbacks = mutableMapOf<String, String>()
    private var pending: (() -> Unit)? = null
    private val handler = Handler(Looper.getMainLooper())
    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) { index = controller?.currentMediaItemIndex ?: 0 }
        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            val c = controller ?: return
            val cur = c.currentMediaItem ?: return
            val alt = fallbacks.remove(cur.mediaId) ?: return
            c.replaceMediaItem(c.currentMediaItemIndex, cur.buildUpon().setUri(alt).build())
            c.prepare(); c.play()
        }
    }

    init {
        val token = SessionToken(ctx, ComponentName(ctx, PlaybackService::class.java))
        val f = MediaController.Builder(ctx, token).buildAsync()
        f.addListener({
            try {
                val c = f.get(); c.addListener(listener); controller = c
                pending?.invoke(); pending = null
            } catch (_: Exception) {}
        }, ContextCompat.getMainExecutor(ctx))
    }

    val current: Media? get() = queue.getOrNull(index)

    private fun item(m: Media): MediaItem = MediaItem.Builder().setMediaId(m.id).setUri(Config.url(m.file))
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle(m.title).setArtist(m.artist.ifBlank { "JIM Praise" })
                .apply { if (m.cover.isNotBlank()) setArtworkUri(Uri.parse(Config.url(m.cover))) }.build()
        ).build()

    fun play(list: List<Media>, i: Int, alt: Map<String, String> = emptyMap()) {
        queue = list; index = i
        fallbacks.clear(); fallbacks.putAll(alt)
        val go: () -> Unit = {
            val c = controller!!
            c.setMediaItems(list.map { item(it) }, i, 0L); c.prepare(); c.play()
        }
        if (controller != null) go() else pending = go
    }
    fun toggle() { controller?.let { if (it.isPlaying) it.pause() else it.play() } }
    fun next() { controller?.seekToNextMediaItem() }
    fun prev() { controller?.let { if (it.currentPosition > 3000) it.seekTo(0) else it.seekToPreviousMediaItem() } }
    fun toggleShuffle() { shuffle = !shuffle; controller?.shuffleModeEnabled = shuffle }
    fun cycleRepeat() {
        repeat = when (repeat) { Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL; Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE; else -> Player.REPEAT_MODE_OFF }
        controller?.repeatMode = repeat
    }
    fun cycleSpeed() {
        speed = when (speed) { 1f -> 1.25f; 1.25f -> 1.5f; 1.5f -> 0.75f; else -> 1f }
        controller?.setPlaybackSpeed(speed)
    }
    fun sleepIn(min: Int) {
        handler.removeCallbacksAndMessages(null)
        if (min <= 0) { sleepAt = 0L; return }
        sleepAt = System.currentTimeMillis() + min * 60_000L
        handler.postDelayed({ controller?.pause(); sleepAt = 0L }, min * 60_000L)
    }
    fun close() { controller?.stop(); controller?.clearMediaItems(); queue = emptyList() }
}

class AppVM(app: Application) : AndroidViewModel(app) {
    val store = Store(app)
    val audio = AudioCtl(app)
    val bible = BibleStore(app, viewModelScope)
    var catalog by mutableStateOf(Catalog())
    var loading by mutableStateOf(true)
    var error by mutableStateOf<String?>(null)
    var lang by mutableStateOf(store.lang)
    var favs by mutableStateOf(store.favs)
    var seen by mutableLongStateOf(store.lastSeen)
    var foreground = true

    private var pingReg: ListenerRegistration? = null
    private var lastPing = 0L

    /** Écoute en temps réel le « ping » de l'admin : dès qu'il publie, le catalogue est rechargé immédiatement. */
    private fun listenPing() {
        viewModelScope.launch {
            try {
                val auth = FirebaseAuth.getInstance()
                if (auth.currentUser == null) auth.signInAnonymously().await()
                pingReg = FirebaseFirestore.getInstance().collection("meta").document("catalog").addSnapshotListener { snap, _ ->
                    val u = snap?.getLong("updated") ?: return@addSnapshotListener
                    if (lastPing != 0L && u != lastPing) refresh()
                    lastPing = u
                }
            } catch (_: Exception) {}
        }
    }

    override fun onCleared() { pingReg?.remove(); super.onCleared() }

    init {
        store.cached?.let { try { catalog = Net.decode(it) } catch (_: Exception) {} }
        refresh()
        listenPing()
    }

    private var lastRefresh = 0L
    fun refreshIfStale() { if (System.currentTimeMillis() - lastRefresh > 15_000L) refresh() }

    fun refresh() {
        lastRefresh = System.currentTimeMillis()
        viewModelScope.launch {
            loading = true
            try {
                val c = Net.fetchCatalog(); catalog = c; store.cached = Net.encode(c); error = null
                Notifier.check(getApplication<Application>(), c, store, foreground)
            } catch (e: Exception) { error = e.message ?: "Erreur réseau" }
            loading = false
        }
    }
    fun setLanguage(l: String) { lang = l; store.lang = l }
    fun toggleFav(id: String) { favs = if (id in favs) favs - id else favs + id; store.favs = favs }
    fun markSeen() { seen = System.currentTimeMillis(); store.lastSeen = seen }
    val hasNews: Boolean get() = catalog.latestDate() > seen

    fun playBibleChapter(tr: Int, book: Int, ch: Int) {
        val chs = bible.audioChapters(tr, book)
        if (chs.isEmpty()) return
        val i = chs.indexOfFirst { it.ch == ch }.coerceAtLeast(0)
        val name = bible.bookName(tr, book)
        val alt = chs.filter { !bible.has(it) && it.url2.isNotBlank() }.associate { bible.idOf(it) to it.url2 }
        audio.play(chs.map { bible.mediaOf(it, name) }, i, alt)
    }

    fun find(id: String): Item? = catalog.allMedia().firstOrNull { it.m.id == id }
}

fun downloadFile(ctx: Context, title: String, path: String) {
    val ext = path.substringAfterLast('.', "bin")
    val name = title.replace(Regex("[^A-Za-z0-9À-ÿ _-]"), "").trim().ifBlank { "jimpraise" } + "." + ext
    val req = DownloadManager.Request(Uri.parse(Config.url(path)))
        .setTitle(title).setDescription("JIM Praise")
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "JimPraise/$name")
    (ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
}

fun shareText(ctx: Context, text: String) {
    val i = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
    ctx.startActivity(Intent.createChooser(i, null))
}
fun shareMedia(ctx: Context, m: Media) = shareText(ctx, "${m.title}\n${Config.url(m.file)}\n\nJIM Praise")
