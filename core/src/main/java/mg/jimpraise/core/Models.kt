package mg.jimpraise.core

import kotlinx.serialization.Serializable

enum class Kind(val dir: String) { AUDIO("audio"), CLIP("clip"), TEMOIGNAGE("temoignage"), PAROLE("parole"), PHOTO("photo") }

@Serializable data class Album(val id: String, val title: String, val type: String = "audio")
@Serializable data class Media(
    val id: String, val title: String, val file: String, val album: String = "", val artist: String = "",
    val cover: String = "", val date: Long = 0, val size: Long = 0,
    val mtype: String = "", val text: String = ""
)
@Serializable data class Parole(
    val id: String, val title: String, val content: String, val album: String = "", val date: Long = 0,
    val author: String = "", val info: String = ""
)
@Serializable data class Live(val title: String = "", val url: String = "", val active: Boolean = false)
@Serializable data class Photo(val id: String, val title: String, val file: String, val date: Long = 0)
@Serializable data class Catalog(
    val albums: List<Album> = emptyList(),
    val audios: List<Media> = emptyList(),
    val clips: List<Media> = emptyList(),
    val temoignages: List<Media> = emptyList(),
    val paroles: List<Parole> = emptyList(),
    val photos: List<Photo> = emptyList(),
    val featured: List<String> = emptyList(),
    val live: Live = Live(),
    val updated: Long = 0
)

data class Item(val kind: Kind, val m: Media)

fun Catalog.items(kind: Kind): List<Media> = when (kind) {
    Kind.AUDIO -> audios; Kind.CLIP -> clips; Kind.TEMOIGNAGE -> temoignages; else -> emptyList()
}
fun Catalog.withItems(kind: Kind, l: List<Media>): Catalog = when (kind) {
    Kind.AUDIO -> copy(audios = l); Kind.CLIP -> copy(clips = l); Kind.TEMOIGNAGE -> copy(temoignages = l); else -> this
}
fun Catalog.allMedia(): List<Item> =
    audios.map { Item(Kind.AUDIO, it) } + clips.map { Item(Kind.CLIP, it) } + temoignages.map { Item(Kind.TEMOIGNAGE, it) }
fun Catalog.albumTitle(id: String, other: String): String = albums.firstOrNull { it.id == id }?.title ?: other
fun Catalog.latestDate(): Long = maxOf(
    audios.maxOfOrNull { it.date } ?: 0L, clips.maxOfOrNull { it.date } ?: 0L, temoignages.maxOfOrNull { it.date } ?: 0L,
    paroles.maxOfOrNull { it.date } ?: 0L, photos.maxOfOrNull { it.date } ?: 0L
)
