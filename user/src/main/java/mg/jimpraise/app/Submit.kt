package mg.jimpraise.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import androidx.navigation.NavHostController
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import mg.jimpraise.core.*
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max

class Y(
    val title: String, val intro: String, val kText: String, val kAudio: String, val kVideo: String, val name: String,
    val titleLbl: String, val textLbl: String, val gallery: String, val camera: String, val rec: String, val stop: String,
    val film: String, val pick: String, val send: String, val sending: String, val thanks: String, val thanksSub: String,
    val tooBig: String, val needTitle: String, val needText: String, val needMedia: String, val fail: String,
    val photoAdded: String, val mediaAdded: String, val again: String, val limits: String
)
private val YFR = Y(
    title = "Partager un témoignage", intro = "Racontez ce que Dieu a fait pour vous. Un administrateur relira votre témoignage avant de le publier.",
    kText = "Texte", kAudio = "Audio", kVideo = "Vidéo", name = "Votre nom (facultatif)", titleLbl = "Titre du témoignage",
    textLbl = "Votre témoignage", gallery = "Galerie", camera = "Photo", rec = "Enregistrer maintenant", stop = "Arrêter",
    film = "Filmer (30 s max)", pick = "Choisir une vidéo", send = "Envoyer", sending = "Envoi en cours…", thanks = "Merci !",
    thanksSub = "Votre témoignage a été envoyé. Il apparaîtra après validation.", tooBig = "Fichier trop lourd (4 Mo maximum).",
    needTitle = "Ajoutez un titre.", needText = "Écrivez votre témoignage.", needMedia = "Ajoutez un enregistrement.",
    fail = "Échec de l'envoi : ", photoAdded = "✓ Photo ajoutée", mediaAdded = "✓ Enregistrement prêt", again = "Envoyer un autre",
    limits = "Audio ≤ 2 min • Vidéo ≤ 30 s / 4 Mo • Photo facultative"
)
private val YEN = Y(
    title = "Share a testimony", intro = "Tell what God has done for you. An administrator will review it before publishing.",
    kText = "Text", kAudio = "Audio", kVideo = "Video", name = "Your name (optional)", titleLbl = "Testimony title",
    textLbl = "Your testimony", gallery = "Gallery", camera = "Photo", rec = "Record now", stop = "Stop",
    film = "Film (30 s max)", pick = "Choose a video", send = "Send", sending = "Sending…", thanks = "Thank you!",
    thanksSub = "Your testimony was sent. It will appear after approval.", tooBig = "File too large (4 MB max).",
    needTitle = "Add a title.", needText = "Write your testimony.", needMedia = "Add a recording.",
    fail = "Sending failed: ", photoAdded = "✓ Photo added", mediaAdded = "✓ Recording ready", again = "Send another",
    limits = "Audio ≤ 2 min • Video ≤ 30 s / 4 MB • Photo optional"
)
private val YMG = Y(
    title = "Mizara fijoroana", intro = "Ambarao izay nataon'Andriamanitra taminao. Hojerena aloha ny admin vao havoaka.",
    kText = "Soratra", kAudio = "Feo", kVideo = "Video", name = "Anaranao (tsy voatery)", titleLbl = "Lohateny",
    textLbl = "Ny fijoroanao", gallery = "Galerie", camera = "Sary", rec = "Alaina ny feo izao", stop = "Ajanony",
    film = "Alaina video (30 s)", pick = "Misafidia video", send = "Alefa", sending = "Mandefa…", thanks = "Misaotra !",
    thanksSub = "Voalefa ny fijoroanao. Hiseho rehefa voaaiky.", tooBig = "Lehibe loatra ny fichier (4 Mo farafahabetsany).",
    needTitle = "Ampio lohateny.", needText = "Soraty ny fijoroanao.", needMedia = "Ampio ny feo na video.",
    fail = "Tsy lasa : ", photoAdded = "✓ Sary nampiana", mediaAdded = "✓ Vonona ny rakitra", again = "Alefa hafa",
    limits = "Feo ≤ 2 min • Video ≤ 30 s / 4 Mo • Sary tsy voatery"
)
fun ys(lang: String): Y = when (lang) { "mg" -> YMG; "en" -> YEN; else -> YFR }

object Submitter {
    const val CHUNK = 700_000
    const val MAX_MEDIA = 4_000_000L

    private fun rotation(ctx: Context, uri: Uri): Int = try {
        ctx.contentResolver.openInputStream(uri)!!.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        }
    } catch (_: Exception) { 0 }

    /** Photo -> JPEG réduit (≤ ~320 Ko) encodé en base64. */
    fun compressPhoto(ctx: Context, uri: Uri): String {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, o) }
        val rot = rotation(ctx, uri)
        var last = ""
        for ((maxPx, q) in listOf(900 to 72, 720 to 62, 560 to 52, 420 to 45)) {
            var s = 1
            while (max(o.outWidth, o.outHeight) / s > maxPx * 2) s *= 2
            val bmp = ctx.contentResolver.openInputStream(uri)!!.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s })
            } ?: continue
            val ratio = maxPx.toFloat() / max(bmp.width, bmp.height)
            var b2 = if (ratio < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * ratio).toInt(), (bmp.height * ratio).toInt(), true) else bmp
            if (rot != 0) b2 = Bitmap.createBitmap(b2, 0, 0, b2.width, b2.height, Matrix().apply { postRotate(rot.toFloat()) }, true)
            val bos = ByteArrayOutputStream()
            b2.compress(Bitmap.CompressFormat.JPEG, q, bos)
            val arr = bos.toByteArray()
            last = Base64.encodeToString(arr, Base64.NO_WRAP)
            if (arr.size <= 320_000) return last
        }
        return last
    }

    suspend fun send(ctx: Context, type: String, title: String, name: String, text: String, photo: Uri?, media: Uri?, onProgress: (Float) -> Unit) {
        val auth = FirebaseAuth.getInstance()
        if (auth.currentUser == null) auth.signInAnonymously().await()
        val uid = auth.currentUser!!.uid
        val db = FirebaseFirestore.getInstance()
        val photoB64: String? = if (photo != null) withContext(Dispatchers.IO) { compressPhoto(ctx, photo) } else null
        var chunks: List<String> = emptyList()
        var size = 0L
        if (media != null && type != "text") {
            val bytes = withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(media)!!.use { it.readBytes() } }
            if (bytes.size > MAX_MEDIA) throw IllegalStateException("TOO_BIG")
            size = bytes.size.toLong()
            chunks = Base64.encodeToString(bytes, Base64.NO_WRAP).chunked(CHUNK)
        }
        val ref = db.collection("inbox").document()
        val data = hashMapOf<String, Any>(
            "uid" to uid, "title" to title.trim().take(120), "type" to type, "createdAt" to FieldValue.serverTimestamp()
        )
        if (name.isNotBlank()) data["name"] = name.trim().take(60)
        if (text.isNotBlank()) data["text"] = text.trim().take(6000)
        if (photoB64 != null && photoB64.length <= 450_000) data["photo"] = photoB64
        if (chunks.isNotEmpty()) { data["chunks"] = chunks.size; data["size"] = size }
        ref.set(data).await()
        chunks.forEachIndexed { i, d ->
            ref.collection("chunks").document(i.toString()).set(mapOf("i" to i, "d" to d)).await()
            onProgress((i + 1f) / chunks.size)
        }
    }
}

private val fieldColors @Composable get() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Gold, unfocusedBorderColor = Color.White.copy(0.3f), cursorColor = Gold, focusedLabelColor = Gold
)

@Composable
private fun AudioRecorder(ctx: Context, y: Y, onSaved: (Uri) -> Unit) {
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
            r.setAudioChannels(1)
            r.setAudioSamplingRate(22050)
            r.setAudioEncodingBitRate(32000)
            r.setOutputFile(f.absolutePath)
            r.prepare(); r.start()
            out = f; secs = 0; rec = r; err = null
        } catch (e: Exception) { err = e.message ?: "mic" }
    }
    fun stop() {
        val r = rec
        try { r?.stop() } catch (_: Exception) {}
        try { r?.release() } catch (_: Exception) {}
        rec = null
        out?.let { if (it.length() > 1000) onSaved(Uri.fromFile(it)) }
    }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) start() else err = "Permission" }
    LaunchedEffect(rec) { while (rec != null) { delay(1000); secs++; if (secs >= 120) { stop() } } }
    DisposableEffect(Unit) { onDispose { try { rec?.release() } catch (_: Exception) {} } }
    Column {
        if (rec == null) OutlinedButton(
            {
                if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start()
                else perm.launch(Manifest.permission.RECORD_AUDIO)
            }, Modifier.fillMaxWidth().height(52.dp)
        ) { Icon(Icons.Default.Mic, null, tint = Gold); Spacer(Modifier.width(8.dp)); Text(y.rec) }
        else Button(
            { stop() }, Modifier.fillMaxWidth().height(52.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F), contentColor = Color.White)
        ) { Icon(Icons.Default.Stop, null); Spacer(Modifier.width(8.dp)); Text(y.stop + " • %d:%02d".format(secs / 60, secs % 60), fontWeight = FontWeight.Bold) }
        err?.let { Text(it, color = Color(0xFFFF8A80), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)) }
    }
}

@Composable
fun SubmitScreen(vm: AppVM, nav: NavHostController, s: S) {
    val y = ys(vm.lang)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var type by remember { mutableStateOf("text") }
    var name by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<Uri?>(null) }
    var media by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(-1f) }
    var msg by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf(false) }
    var pendingPhoto by remember { mutableStateOf<Uri?>(null) }
    var pendingVideo by remember { mutableStateOf<Uri?>(null) }

    fun newCapUri(ext: String): Uri =
        FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", File(ctx.cacheDir, "cap_" + System.nanoTime() + "." + ext))

    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u -> if (u != null) photo = u }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) photo = pendingPhoto }
    val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u -> if (u != null) media = u }
    val recordVideo = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) media = pendingVideo
    }

    if (done) {
        Column(Modifier.fillMaxSize().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(Icons.Default.CheckCircle, null, tint = Gold, modifier = Modifier.size(84.dp))
            Text(y.thanks, fontSize = 30.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(top = 12.dp))
            Text(y.thanksSub, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(vertical = 10.dp))
            Button(
                { title = ""; text = ""; photo = null; media = null; done = false },
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color(0xFF1B1400))
            ) { Text(y.again, fontWeight = FontWeight.Bold) }
            TextButton({ nav.popBackStack() }) { Text(s.home, color = Gold) }
        }
        return
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ nav.popBackStack() }) { Icon(Icons.Default.ArrowBack, null) }
            Text(y.title, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        Text(y.intro, fontSize = 14.sp, color = Color.White.copy(0.85f), modifier = Modifier.padding(vertical = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("text" to y.kText, "audio" to y.kAudio, "video" to y.kVideo).forEach { (k, l) ->
                FilterChip(type == k, { type = k; media = null; msg = null }, label = { Text(l) })
            }
        }
        Text(y.limits, fontSize = 11.sp, color = Color(0xFF8FA0CF), modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
        OutlinedTextField(name, { name = it }, label = { Text(y.name) }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(title, { title = it }, label = { Text(y.titleLbl) }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            text, { text = it }, label = { Text(y.textLbl) }, colors = fieldColors,
            modifier = Modifier.fillMaxWidth().heightIn(min = if (type == "text") 200.dp else 90.dp)
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ pickPhoto.launch("image/*") }, Modifier.weight(1f).height(50.dp)) { Icon(Icons.Default.Image, null, tint = Gold); Spacer(Modifier.width(6.dp)); Text(y.gallery, maxLines = 1) }
            OutlinedButton({ val u = newCapUri("jpg"); pendingPhoto = u; takePhoto.launch(u) }, Modifier.weight(1f).height(50.dp)) { Icon(Icons.Default.PhotoCamera, null, tint = Gold); Spacer(Modifier.width(6.dp)); Text(y.camera, maxLines = 1) }
        }
        if (photo != null) Text(y.photoAdded, color = GoldL, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(10.dp))
        if (type == "audio") AudioRecorder(ctx, y) { media = it }
        if (type == "video") Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                {
                    val u = newCapUri("mp4"); pendingVideo = u
                    val i = Intent(MediaStore.ACTION_VIDEO_CAPTURE).apply {
                        putExtra(MediaStore.EXTRA_OUTPUT, u)
                        putExtra(MediaStore.EXTRA_VIDEO_QUALITY, 0)
                        putExtra(MediaStore.EXTRA_DURATION_LIMIT, 30)
                        putExtra(MediaStore.EXTRA_SIZE_LIMIT, 4_000_000L)
                        addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    recordVideo.launch(i)
                }, Modifier.weight(1f).height(50.dp)
            ) { Icon(Icons.Default.Videocam, null, tint = Gold); Spacer(Modifier.width(6.dp)); Text(y.film, maxLines = 1, fontSize = 13.sp) }
            OutlinedButton({ pickVideo.launch("video/*") }, Modifier.weight(1f).height(50.dp)) { Icon(Icons.Default.VideoLibrary, null, tint = Gold); Spacer(Modifier.width(6.dp)); Text(y.pick, maxLines = 1, fontSize = 13.sp) }
        }
        if (type != "text" && media != null) Text(y.mediaAdded, color = GoldL, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))

        if (busy) {
            Spacer(Modifier.height(12.dp))
            if (progress >= 0f) LinearProgressIndicator({ progress }, Modifier.fillMaxWidth(), color = Gold) else LinearProgressIndicator(Modifier.fillMaxWidth(), color = Gold)
            Text(y.sending, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        }
        msg?.let { Text(it, color = Color(0xFFFF8A80), modifier = Modifier.padding(top = 10.dp)) }
        Spacer(Modifier.height(16.dp))
        Button(
            {
                msg = when {
                    title.isBlank() -> y.needTitle
                    type == "text" && text.isBlank() -> y.needText
                    type != "text" && media == null -> y.needMedia
                    else -> null
                }
                if (msg == null) {
                    busy = true; progress = -1f
                    scope.launch {
                        try {
                            Submitter.send(ctx, type, title, name, text, photo, media) { progress = it }
                            done = true
                        } catch (e: Exception) {
                            msg = if (e.message == "TOO_BIG") y.tooBig else y.fail + (e.message ?: "")
                        }
                        busy = false
                    }
                }
            },
            enabled = !busy, modifier = Modifier.fillMaxWidth().height(54.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Color(0xFF1B1400))
        ) { Icon(Icons.Default.Send, null); Spacer(Modifier.width(8.dp)); Text(y.send, fontWeight = FontWeight.Bold, fontSize = 17.sp) }
        Spacer(Modifier.height(30.dp))
    }
}
