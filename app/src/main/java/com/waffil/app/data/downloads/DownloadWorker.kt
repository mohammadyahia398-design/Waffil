package com.waffil.app.data.downloads

import android.app.PendingIntent
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.SystemClock
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import org.koin.core.context.GlobalContext
import timber.log.Timber
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.cancellation.CancellationException

private const val CHANNEL_ID = "waffil_downloads"
private const val NOTIFICATION_ID = 4101
private const val WORK_NAME = "waffil-downloads"
private const val UPDATE_GAP_MS = 500L

/** Works through the download queue, one chapter at a time, with a progress notification. */
class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val repository = GlobalContext.getOrNull()?.get<DownloadRepository>() ?: return Result.retry()
        repository.requeueInterrupted()
        createChannel()
        publish("Preparing downloads", 0, 0)
        val lastUpdate = AtomicLong(0L)
        while (true) {
            val more = repository.downloadNext { title, done, total ->
                val now = SystemClock.elapsedRealtime()
                if (done >= total || now - lastUpdate.get() >= UPDATE_GAP_MS) {
                    lastUpdate.set(now)
                    publish(title, done, total)
                }
            }
            if (!more) break
        }
        return Result.success()
    }

    private suspend fun publish(text: String, done: Int, total: Int) {
        try {
            setForeground(foregroundInfo(text, done, total))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            // Android may refuse a foreground service started from the background; downloads still run.
            Timber.w(error, "DownloadWorker: no foreground notification")
        }
    }

    private fun foregroundInfo(text: String, done: Int, total: Int): ForegroundInfo {
        val context = applicationContext
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Downloading chapters")
            .setContentText(text)
            .setProgress(total, done, total <= 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .build()
        return if (Build.VERSION.SDK_INT >= 29) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private fun createChannel() {
        val channel = NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
            .setName("Downloads")
            .build()
        NotificationManagerCompat.from(applicationContext).createNotificationChannel(channel)
    }

    companion object {
        /** Starts (or continues) the queue. Chapters queued while it runs are picked up in the same run. */
        fun start(context: Context) {
            val request = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }

        fun stop(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
