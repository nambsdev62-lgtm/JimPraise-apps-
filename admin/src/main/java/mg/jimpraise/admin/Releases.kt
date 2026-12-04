package mg.jimpraise.admin

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import mg.jimpraise.core.Config
import mg.jimpraise.core.Net
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import java.io.File

/** Gros fichiers (vidéos...) : hébergés comme « assets » d'une release GitHub (jusqu'à 2 Go), sans passer par base64. */
private const val TAG = "media"
private val API = "https://api.github.com/repos/${Config.OWNER}/${Config.REPO}"

private fun GitHub.rb(url: String) = Request.Builder().url(url)
    .header("Authorization", "Bearer $token").header("Accept", "application/vnd.github+json")
    .header("X-GitHub-Api-Version", "2022-11-28")

fun mimeOf(name: String): String = when (name.substringAfterLast('.').lowercase()) {
    "mp4", "m4v" -> "video/mp4"; "webm" -> "video/webm"; "mkv" -> "video/x-matroska"
    "mov" -> "video/quicktime"; "3gp" -> "video/3gpp"
    "mp3" -> "audio/mpeg"; "m4a", "aac" -> "audio/mp4"; "wav" -> "audio/wav"; "ogg" -> "audio/ogg"
    else -> "application/octet-stream"
}

private suspend fun GitHub.releaseId(): Long = withContext(Dispatchers.IO) {
    var found = -1L
    Net.http.newCall(rb("$API/releases/tags/$TAG").build()).execute().use { r ->
        val t = r.body?.string() ?: ""
        if (r.isSuccessful) found = Net.json.parseToJsonElement(t).jsonObject["id"]!!.jsonPrimitive.long
        else if (r.code != 404) throw GhError(r.code, t)
        Unit
    }
    if (found > 0) return@withContext found
    val json = "{\"tag_name\":\"$TAG\",\"name\":\"JIM Praise medias\",\"body\":\"Fichiers volumineux. Ne pas supprimer.\",\"target_commitish\":\"${Config.BRANCH}\"}"
    Net.http.newCall(rb("$API/releases").post(json.toRequestBody("application/json".toMediaType())).build()).execute().use { r ->
        val t = r.body?.string() ?: ""
        if (!r.isSuccessful) throw GhError(r.code, t)
        Net.json.parseToJsonElement(t).jsonObject["id"]!!.jsonPrimitive.long
    }
}

/** Envoie le fichier et retourne son URL de téléchargement publique. */
suspend fun GitHub.uploadAsset(file: File, name: String, onProgress: (Float) -> Unit = {}): String {
    val id = releaseId()
    return withContext(Dispatchers.IO) {
        val body = object : RequestBody() {
            override fun contentType() = mimeOf(name).toMediaType()
            override fun contentLength(): Long = file.length()
            override fun writeTo(sink: BufferedSink) {
                val total = file.length().coerceAtLeast(1L)
                var done = 0L
                file.inputStream().use { ins ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = ins.read(buf)
                        if (n < 0) break
                        sink.write(buf, 0, n); done += n; onProgress(done.toFloat() / total)
                    }
                }
            }
        }
        val r = rb("https://uploads.github.com/repos/${Config.OWNER}/${Config.REPO}/releases/$id/assets?name=$name").post(body).build()
        Net.http.newCall(r).execute().use { resp ->
            val t = resp.body?.string() ?: ""
            if (!resp.isSuccessful) throw GhError(resp.code, t)
            Net.json.parseToJsonElement(t).jsonObject["browser_download_url"]!!.jsonPrimitive.content
        }
    }
}

suspend fun GitHub.deleteAsset(url: String) {
    val name = url.substringAfterLast('/')
    val rid = releaseId()
    withContext(Dispatchers.IO) {
        for (page in 1..20) {
            val arr = Net.http.newCall(rb("$API/releases/$rid/assets?per_page=100&page=$page").build()).execute().use { r ->
                val t = r.body?.string() ?: ""
                if (!r.isSuccessful) throw GhError(r.code, t)
                Net.json.parseToJsonElement(t).jsonArray
            }
            if (arr.isEmpty()) break
            val hit = arr.firstOrNull { it.jsonObject["name"]?.jsonPrimitive?.content == name }
            if (hit != null) {
                val aid = hit.jsonObject["id"]!!.jsonPrimitive.long
                Net.http.newCall(rb("$API/releases/assets/$aid").delete().build()).execute().close()
                break
            }
        }
    }
}
