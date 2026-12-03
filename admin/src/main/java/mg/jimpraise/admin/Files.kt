package mg.jimpraise.admin

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import java.io.File
import kotlin.math.max

object Files {
    fun displayName(ctx: Context, uri: Uri): String {
        var name = ""
        try {
            ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (i >= 0 && c.moveToFirst()) name = c.getString(i) ?: ""
            }
        } catch (_: Exception) {}
        return name.ifBlank { uri.lastPathSegment ?: "fichier" }
    }

    fun ext(name: String, fallback: String): String {
        val e = name.substringAfterLast('.', "").lowercase().filter { it.isLetterOrDigit() }
        return if (e.isBlank() || e.length > 5) fallback else e
    }

    fun copyToCache(ctx: Context, uri: Uri, name: String): File {
        val out = File(ctx.cacheDir, "up_$name")
        ctx.contentResolver.openInputStream(uri)!!.use { i -> out.outputStream().use { o -> i.copyTo(o, 64 * 1024) } }
        return out
    }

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

    private fun save(b: Bitmap, maxPx: Int, rot: Int, out: File): File {
        var bmp = b
        val ratio = maxPx.toFloat() / max(bmp.width, bmp.height)
        if (ratio < 1f) bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * ratio).toInt(), (bmp.height * ratio).toInt(), true)
        if (rot != 0) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rot.toFloat()) }, true)
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        return out
    }

    /** Réduit une photo (max maxPx) en JPEG pour économiser le dépôt. */
    fun downscale(ctx: Context, uri: Uri, maxPx: Int, out: File): File {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, o) }
        var s = 1
        while (max(o.outWidth, o.outHeight) / s > maxPx * 2) s *= 2
        val bmp = ctx.contentResolver.openInputStream(uri)!!.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s })
        } ?: error("Image illisible")
        return save(bmp, maxPx, rotation(ctx, uri), out)
    }

    /** Miniature automatique d'une vidéo (image à ~1 s). */
    fun videoThumb(ctx: Context, uri: Uri, out: File): File? = try {
        val r = MediaMetadataRetriever()
        r.setDataSource(ctx, uri)
        val bmp = r.getFrameAtTime(1_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: r.getFrameAtTime(0)
        r.release()
        if (bmp != null) save(bmp, 640, 0, out) else null
    } catch (_: Exception) { null }

    /** Pochette intégrée à un MP3 (si elle existe). */
    fun embeddedArt(ctx: Context, uri: Uri, out: File): File? = try {
        val r = MediaMetadataRetriever()
        r.setDataSource(ctx, uri)
        val bytes = r.embeddedPicture
        r.release()
        if (bytes != null) { val b = BitmapFactory.decodeByteArray(bytes, 0, bytes.size); if (b != null) save(b, 800, 0, out) else null } else null
    } catch (_: Exception) { null }
}
