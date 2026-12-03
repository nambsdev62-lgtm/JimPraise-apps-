package mg.jimpraise.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.*
import mg.jimpraise.core.Net
import mg.jimpraise.core.latestDate
import java.util.concurrent.TimeUnit

class NewsWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        return try {
            val store = Store(applicationContext)
            val newest = Net.fetchCatalog().latestDate()
            val last = store.lastNotified
            if (last == 0L) { store.lastNotified = newest; return Result.success() }
            if (newest > last) {
                store.lastNotified = newest
                notifyNew(applicationContext)
            }
            Result.success()
        } catch (e: Exception) { Result.retry() }
    }

    private fun notifyNew(ctx: Context) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("news", "Nouveautés", NotificationManager.IMPORTANCE_DEFAULT))
        val intent = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName) ?: Intent()
        val flags = if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
        val pi = PendingIntent.getActivity(ctx, 0, intent, flags)
        val n = NotificationCompat.Builder(ctx, "news").setSmallIcon(R.drawable.ic_notif)
            .setContentTitle("JIM Praise").setContentText("Nouveau contenu disponible ✝")
            .setContentIntent(pi).setAutoCancel(true).build()
        try { nm.notify(1001, n) } catch (_: SecurityException) {}
    }

    companion object {
        fun schedule(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<NewsWorker>(6, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("news", ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}
