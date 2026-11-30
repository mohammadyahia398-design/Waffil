package com.waffil.app.data.updates

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.waffil.app.MainActivity
import com.waffil.app.data.db.UpdateRow
import com.waffil.app.data.db.WaffilDatabase
import com.waffil.app.data.remote.OnlineRepository
import com.waffil.app.data.settings.Settings
import com.waffil.app.data.settings.UpdateInterval
import org.koin.core.context.GlobalContext
import timber.log.Timber
import java.util.concurrent.TimeUnit

private const val CHANNEL_ID = "waffil_updates"
private const val NOTIFICATION_ID = 4201
private const val WORK_NAME = "waffil-library-updates"
private const val MAX_LINES = 5

/** Extra on the launch intent that opens the Updates tab. */
const val EXTRA_OPEN_UPDATES = "com.waffil.app.OPEN_UPDATES"

/** Checks online titles in the library for new chapters and posts one notification listing them. */
class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val koin = GlobalContext.getOrNull() ?: return Result.retry()
        val online = koin.get<OnlineRepository>()
        val db = koin.get<WaffilDatabase>()
        val startedAt = System.currentTimeMillis()
        val (added, failed) = runCatching { online.refreshAll() }.getOrElse { error ->
            Timber.w(error, "UpdateWorker: refresh failed")
            return Result.retry()
        }
        Timber.d("UpdateWorker: $added new chapters, $failed titles failed")
        if (added > 0) notify(applicationContext, db.chapterDao().updatesSince(startedAt))
        return Result.success()
    }

    companion object {
        /** Applies the update settings: cancels the job when off, otherwise (re)schedules it. */
        fun schedule(context: Context, settings: Settings) {
            val work = WorkManager.getInstance(context)
            if (settings.updateInterval == UpdateInterval.OFF) {
                work.cancelUniqueWork(WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (settings.updateWifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresCharging(settings.updateCharging)
                .setRequiresBatteryNotLow(true)
                .build()
            val hours = settings.updateInterval.hours
            val request = PeriodicWorkRequestBuilder<UpdateWorker>(hours, TimeUnit.HOURS)
                .setConstraints(constraints)
                .setInitialDelay(hours, TimeUnit.HOURS)
                .build()
            work.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }

        /** Posts the new-chapters notification. Silently skipped without notification permission. */
        fun notify(context: Context, rows: List<UpdateRow>) {
            if (rows.isEmpty()) return
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return
            val manager = NotificationManagerCompat.from(context)
            manager.createNotificationChannel(
                NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                    .setName("Chapter updates")
                    .build()
            )
            val open = Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_OPEN_UPDATES, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val pending = PendingIntent.getActivity(
                context, NOTIFICATION_ID, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val titles = rows.map { it.mangaTitle }.distinct()
            val title = "${rows.size} new chapter${if (rows.size == 1) "" else "s"}"
            val style = NotificationCompat.InboxStyle().setBigContentTitle(title)
            rows.take(MAX_LINES).forEach { style.addLine("${it.mangaTitle} · ${it.chapterName}") }
            if (rows.size > MAX_LINES) style.setSummaryText("+${rows.size - MAX_LINES} more")
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
                .setContentTitle(title)
                .setContentText(titles.take(3).joinToString(", ") + if (titles.size > 3) "…" else "")
                .setStyle(style)
                .setNumber(rows.size)
                .setAutoCancel(true)
                .setContentIntent(pending)
                .build()
            try {
                manager.notify(NOTIFICATION_ID, notification)
            } catch (denied: SecurityException) {
                Timber.w(denied, "UpdateWorker: notification refused")
            }
        }
    }
}
