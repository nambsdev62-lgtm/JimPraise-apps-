package mg.jimpraise.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** Dépôt GitHub qui sert de "serveur" de données. Le dépôt doit être PUBLIC pour l'appli utilisateur. */
object Config {
    const val OWNER = "nambsdev62-lgtm"
    const val REPO = "JimPraise-data"
    const val BRANCH = "main"
    const val CATALOG_PATH = "data/catalog.json"
    const val APP_LINK = "https://github.com/nambsdev62-lgtm/JimPraise-apps-/releases/download/apk/JimPraise.apk"
    fun raw(path: String) = "https://raw.githubusercontent.com/$OWNER/$REPO/$BRANCH/$path"
    fun url(path: String) = if (path.isBlank()) "" else if (path.contains("://")) path else raw(path)
}

object Net {
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS).readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(300, TimeUnit.SECONDS).callTimeout(0, TimeUnit.SECONDS).build()
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun decode(s: String): Catalog = json.decodeFromString(Catalog.serializer(), s)
    fun encode(c: Catalog): String = json.encodeToString(Catalog.serializer(), c)

    suspend fun fetchCatalog(): Catalog = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(Config.raw(Config.CATALOG_PATH) + "?t=" + System.currentTimeMillis())
            .header("Cache-Control", "no-cache").build()
        http.newCall(req).execute().use { r ->
            when {
                r.code == 404 -> Catalog()
                !r.isSuccessful -> error("HTTP ${r.code}")
                else -> decode(r.body!!.string())
            }
        }
    }
}
