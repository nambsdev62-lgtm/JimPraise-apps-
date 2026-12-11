package mg.jimpraise.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import mg.jimpraise.core.*
import java.util.concurrent.TimeUnit

/** Notification dans la barre d'état dès qu'il y a du nouveau contenu (si l'appli n'est pas au premier plan). */
object Notifier {
    fun check(ctx: Context, c: Catalog, store: Store, foreground: Boolean) {
        val newest = c.latestDate()
        if (newest <= 0L) return
        val last = store.lastNotified
        if (last == 0L || foreground) { store.lastNotified = maxOf(last, newest); return }
        if (newest <= last) return
        store.lastNotified = newest
        post(ctx, c, last, store.lang)
    }

    private fun post(ctx: Context, c: Catalog, last: Long, lang: String) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val items = ArrayList<Triple<Long, Int, String>>()
        c.audios.filter { it.date > last }.forEach { items.add(Triple(it.date, 0, it.title)) }
        c.clips.filter { it.date > last }.forEach { items.add(Triple(it.date, 1, it.title)) }
        c.temoignages.filter { it.date > last }.forEach { items.add(Triple(it.date, 2, it.title)) }
        c.paroles.filter { it.date > last }.forEach { items.add(Triple(it.date, 3, it.title)) }
        c.photos.filter { it.date > last }.forEach { items.add(Triple(it.date, 4, it.title)) }
        if (items.isEmpty()) return
        val labels = when (lang) {
            "mg" -> listOf("Feo vaovao", "Klip vaovao", "Fijoroana vaovao", "Tononkira vaovao", "Sary vaovao")
            "en" -> listOf("New audio", "New clip", "New testimony", "New lyrics", "New photo")
            else -> listOf("Nouvel audio", "Nouveau clip", "Nouveau témoignage", "Nouvelles paroles", "Nouvelle photo")
        }
        val top = items.maxByOrNull { it.first }!!
        val text = if (items.size == 1) labels[top.second] + " : " + top.third else when (lang) {
            "mg" -> "${items.size} vaovao ao amin'ny JIM Praise • " + top.third
            "en" -> "${items.size} new items on JIM Praise • " + top.third
            else -> "${items.size} nouveautés sur JIM Praise • " + top.third
        }
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("news", "Nouveautés", NotificationManager.IMPORTANCE_HIGH))
        val intent = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName) ?: Intent()
        val flags = if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
        val pi = PendingIntent.getActivity(ctx, 0, intent, flags)
        val n = NotificationCompat.Builder(ctx, "news").setSmallIcon(R.drawable.ic_notif)
            .setContentTitle("JIM Praise").setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH).setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(pi).setAutoCancel(true).build()
        try { nm.notify(1001, n) } catch (_: SecurityException) {}
    }
}

class NewsWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        return try {
            val store = Store(applicationContext)
            Notifier.check(applicationContext, Net.fetchCatalog(), store, false)
            Result.success()
        } catch (e: Exception) { Result.retry() }
    }

    companion object {
        fun schedule(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<NewsWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("news", ExistingPeriodicWorkPolicy.UPDATE, req)
        }
    }
}
