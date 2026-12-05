package mg.jimpraise.admin

import android.util.Base64
import android.util.Base64OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.contentOrNull
import mg.jimpraise.core.Catalog
import mg.jimpraise.core.Config
import mg.jimpraise.core.Net
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import java.io.File
import java.io.OutputStream

class GhError(val code: Int, msg: String) : Exception(
    when (code) {
        400 -> "Envoi interrompu (400) : connexion trop lente ou fichier trop lourd. Essayez en Wi-Fi ou compressez la vidéo (480p)."
        401 -> "Token invalide ou expiré (401)"
        403 -> "Accès refusé / limite atteinte (403)"
        404 -> "Dépôt introuvable ou token sans accès (404)"
        409, 422 -> "Conflit de version ($code)"
        else -> "Erreur GitHub $code : ${msg.take(160)}"
    }
)

/** Corps JSON {"message","branch","sha","content":"<base64 du fichier>"} écrit en flux (pas de fichier entier en RAM). */
private class GhBody(
    private val prefix: ByteArray, private val file: File, private val suffix: ByteArray, private val onProgress: (Float) -> Unit
) : RequestBody() {
    override fun contentType() = "application/json".toMediaType()
    override fun contentLength(): Long = prefix.size + 4L * ((file.length() + 2) / 3) + suffix.size
    override fun writeTo(sink: BufferedSink) {
        sink.write(prefix)
        val raw = object : OutputStream() {
            override fun write(b: Int) { sink.writeByte(b) }
            override fun write(b: ByteArray, off: Int, len: Int) { sink.write(b, off, len) }
        }
        val out = Base64OutputStream(raw, Base64.NO_WRAP)
        val total = file.length().coerceAtLeast(1L)
        var done = 0L
        file.inputStream().use { ins ->
            val buf = ByteArray(48 * 1024)
            while (true) {
                val n = ins.read(buf); if (n < 0) break
                out.write(buf, 0, n); done += n; onProgress(done.toFloat() / total)
            }
        }
        out.close()
        sink.write(suffix)
    }
}

class GitHub(val token: String, private val cache: File) {
    private val base = "https://api.github.com/repos/${Config.OWNER}/${Config.REPO}"
    private fun req(url: String) = Request.Builder().url(url)
        .header("Authorization", "Bearer $token").header("Accept", "application/vnd.github+json")
        .header("X-GitHub-Api-Version", "2022-11-28")

    class Remote(val sha: String, val text: String)

    suspend fun check(): String? = withContext(Dispatchers.IO) {
        try {
            Net.http.newCall(req(base).build()).execute().use { r ->
                val body = r.body?.string() ?: ""
                if (!r.isSuccessful) return@withContext GhError(r.code, body).message
                val push = Net.json.parseToJsonElement(body).jsonObject["permissions"]?.jsonObject?.get("push")?.jsonPrimitive?.boolean ?: false
                if (!push) "Ce token n'a pas le droit d'écriture sur ${Config.REPO} (Contents : Read and write)" else null
            }
        } catch (e: Exception) { e.message ?: "Erreur réseau" }
    }

    suspend fun getFile(path: String): Remote? = withContext(Dispatchers.IO) {
        Net.http.newCall(req("$base/contents/$path?ref=${Config.BRANCH}").build()).execute().use { r ->
            val body = r.body?.string() ?: ""
            if (r.code == 404) return@withContext null
            if (!r.isSuccessful) throw GhError(r.code, body)
            val o = Net.json.parseToJsonElement(body).jsonObject
            val sha = o["sha"]!!.jsonPrimitive.content
            val b64 = o["content"]?.jsonPrimitive?.contentOrNull?.replace("\n", "") ?: ""
            Remote(sha, if (b64.isEmpty()) "" else String(Base64.decode(b64, Base64.DEFAULT), Charsets.UTF_8))
        }
    }

    suspend fun put(path: String, file: File, message: String, sha: String? = null, onProgress: (Float) -> Unit = {}) =
        withContext(Dispatchers.IO) {
            val prefix = buildString {
                append("{\"message\":").append(JsonPrimitive(message).toString())
                append(",\"branch\":\"${Config.BRANCH}\"")
                if (sha != null) append(",\"sha\":\"$sha\"")
                append(",\"content\":\"")
            }.toByteArray()
            val r = req("$base/contents/$path").put(GhBody(prefix, file, "\"}".toByteArray(), onProgress)).build()
            Net.http.newCall(r).execute().use { resp ->
                if (!resp.isSuccessful) throw GhError(resp.code, resp.body?.string() ?: "")
            }
        }

    suspend fun delete(path: String) = withContext(Dispatchers.IO) {
        val remote = getFile(path) ?: return@withContext
        val json = "{\"message\":${JsonPrimitive("delete $path")},\"sha\":\"${remote.sha}\",\"branch\":\"${Config.BRANCH}\"}"
        val r = req("$base/contents/$path").delete(json.toRequestBody("application/json".toMediaType())).build()
        Net.http.newCall(r).execute().use { resp ->
            if (!resp.isSuccessful && resp.code != 404) throw GhError(resp.code, resp.body?.string() ?: "")
        }
    }

    suspend fun loadCatalog(): Pair<Catalog, String?> {
        val r = getFile(Config.CATALOG_PATH) ?: return Catalog() to null
        return (if (r.text.isBlank()) Catalog() else Net.decode(r.text)) to r.sha
    }

    /** Lit le catalogue frais, applique la modification, réécrit. Réessaie en cas de conflit. */
    suspend fun mutate(message: String, f: (Catalog) -> Catalog): Catalog {
        repeat(3) {
            val (c, sha) = loadCatalog()
            val n = f(c).copy(updated = System.currentTimeMillis())
            val tmp = File(cache, "catalog.json").apply { writeText(Net.encode(n)) }
            try { put(Config.CATALOG_PATH, tmp, message, sha); return n }
            catch (e: GhError) { if (e.code != 409 && e.code != 422) throw e }
        }
        throw GhError(409, "")
    }
}
