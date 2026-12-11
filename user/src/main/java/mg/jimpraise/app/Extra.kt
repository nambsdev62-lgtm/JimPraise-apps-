package mg.jimpraise.app

class X(
    val baiboly: String, val oldT: String, val newT: String, val chapters: String, val listenBook: String,
    val dlBook: String, val offline: String, val removeOff: String, val resume: String, val downloading: String,
    val cancel: String, val live: String, val liveOpen: String, val allAlbums: String, val author: String,
    val tapPause: String, val bibleSub: String, val compareWith: String, val searchHint: String, val noResult: String
)

private val XFR = X(
    baiboly = "Bible", oldT = "Ancien Testament", newT = "Nouveau Testament", chapters = "chapitres",
    listenBook = "Écouter le livre", dlBook = "Télécharger le livre", offline = "Disponible hors ligne",
    removeOff = "Supprimer le téléchargement", resume = "Reprendre", downloading = "Téléchargement",
    cancel = "Annuler", live = "EN DIRECT", liveOpen = "Rejoindre le direct", allAlbums = "Tous", author = "Auteur",
    tapPause = "Touchez pour mettre en pause", bibleSub = "Texte + audio", compareWith = "Comparer avec", searchHint = "Rechercher un mot (min. 3 lettres)", noResult = "Aucun résultat"
)
private val XEN = X(
    baiboly = "Bible", oldT = "Old Testament", newT = "New Testament", chapters = "chapters",
    listenBook = "Listen to the book", dlBook = "Download the book", offline = "Available offline",
    removeOff = "Remove download", resume = "Resume", downloading = "Downloading",
    cancel = "Cancel", live = "LIVE", liveOpen = "Join the live", allAlbums = "All", author = "Author",
    tapPause = "Tap to pause", bibleSub = "Text + audio", compareWith = "Compare with", searchHint = "Search a word (min. 3 letters)", noResult = "No results"
)
private val XMG = X(
    baiboly = "Baiboly", oldT = "Testamenta Taloha", newT = "Testamenta Vaovao", chapters = "toko",
    listenBook = "Henoy ny boky", dlBook = "Ampidino ny boky", offline = "Azo henoina tsy misy internet",
    removeOff = "Fafao ny nalaina", resume = "Tohizo", downloading = "Mampidina",
    cancel = "Foano", live = "LIVE", liveOpen = "Midira amin'ny live", allAlbums = "Rehetra", author = "Mpanoratra",
    tapPause = "Tsindrio hampijanona", bibleSub = "Soratra + feo", compareWith = "Fampitahana amin'ny", searchHint = "Karohy teny (3 litera farafahakeliny)", noResult = "Tsy misy hita"
)
fun extra(lang: String): X = when (lang) { "mg" -> XMG; "en" -> XEN; else -> XFR }
