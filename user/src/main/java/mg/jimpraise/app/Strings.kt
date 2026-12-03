package mg.jimpraise.app

class S(
    val chooseLang: String, val cont: String, val home: String, val audio: String, val clip: String, val lyrics: String,
    val share: String, val testimony: String, val photos: String, val seeAll: String, val featured: String,
    val listenNow: String, val watchNow: String, val testimoniesDesc: String, val shareDesc: String, val viewLyrics: String,
    val listen: String, val watch: String, val download: String, val shareIt: String, val fav: String, val favs: String,
    val search: String, val other: String, val all: String, val news: String, val empty: String, val retry: String,
    val dl: String, val timer: String, val off: String, val copy: String, val copied: String, val shareApp: String,
    val shareAppText: String, val language: String, val nowPlaying: String, val shareHint: String
)

private val FR = S(
    chooseLang = "Choisissez votre langue", cont = "Continuer", home = "Accueil", audio = "Audio", clip = "Clip",
    lyrics = "Paroles", share = "Partage", testimony = "Témoignage", photos = "Photos", seeAll = "Voir tout",
    featured = "À la une", listenNow = "Écouter maintenant", watchNow = "Regarder maintenant",
    testimoniesDesc = "Des expériences qui fortifient la foi", shareDesc = "Partagez vos chants, vidéos et moments de foi",
    viewLyrics = "Voir les paroles", listen = "Écouter", watch = "Regarder", download = "Télécharger", shareIt = "Partager",
    fav = "Favori", favs = "Mes favoris", search = "Rechercher", other = "Album hafa", all = "Tous", news = "Nouveautés",
    empty = "Rien pour le moment", retry = "Réessayer", dl = "Téléchargement démarré…", timer = "Minuterie", off = "Désactiver",
    copy = "Copier", copied = "Copié", shareApp = "Partager l'application",
    shareAppText = "Rejoins-moi sur JIM Praise : louange, adoration, partage et témoignage.", language = "Langue",
    nowPlaying = "En lecture", shareHint = "Touchez le bouton pour envoyer le lien à vos proches"
)
private val EN = S(
    chooseLang = "Choose your language", cont = "Continue", home = "Home", audio = "Audio", clip = "Clip",
    lyrics = "Lyrics", share = "Share", testimony = "Testimony", photos = "Photos", seeAll = "See all",
    featured = "Featured", listenNow = "Listen now", watchNow = "Watch now",
    testimoniesDesc = "Experiences that strengthen faith", shareDesc = "Share your songs, videos and moments of faith",
    viewLyrics = "View lyrics", listen = "Listen", watch = "Watch", download = "Download", shareIt = "Share",
    fav = "Favorite", favs = "My favorites", search = "Search", other = "Album hafa", all = "All", news = "What's new",
    empty = "Nothing yet", retry = "Retry", dl = "Download started…", timer = "Sleep timer", off = "Turn off",
    copy = "Copy", copied = "Copied", shareApp = "Share the app",
    shareAppText = "Join me on JIM Praise: praise, worship, sharing and testimony.", language = "Language",
    nowPlaying = "Now playing", shareHint = "Tap the button to send the link to your loved ones"
)
private val MG = S(
    chooseLang = "Safidio ny fiteninao", cont = "Tohizo", home = "Fandraisana", audio = "Feo", clip = "Klip",
    lyrics = "Tononkira", share = "Fizarana", testimony = "Fijoroana", photos = "Sary", seeAll = "Hijery rehetra",
    featured = "Fanasongadinana", listenNow = "Henoy izao", watchNow = "Jereo izao",
    testimoniesDesc = "Traikefa mamatsy ny finoana", shareDesc = "Zarao ny hira, video ary fotoana amin'ny finoana",
    viewLyrics = "Jereo ny tononkira", listen = "Henoy", watch = "Jereo", download = "Ampidino", shareIt = "Zarao",
    fav = "Tianao", favs = "Ireo tianao", search = "Karohy", other = "Album hafa", all = "Rehetra", news = "Vaovao",
    empty = "Mbola tsy misy", retry = "Avereno", dl = "Mampidina…", timer = "Timer", off = "Vonoy",
    copy = "Adikao", copied = "Voadika", shareApp = "Zarao ny application",
    shareAppText = "Midira ao amin'ny JIM Praise: fiderana, fanompoam-pivavahana, fizarana ary fijoroana.", language = "Fiteny",
    nowPlaying = "Eo am-pandehanana", shareHint = "Tsindrio ny bokotra hampitaina ny rohy amin'ny namanao"
)

fun strings(lang: String): S = when (lang) { "mg" -> MG; "en" -> EN; else -> FR }
