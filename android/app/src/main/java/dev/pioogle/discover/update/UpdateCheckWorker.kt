package dev.pioogle.discover.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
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
import dev.pioogle.discover.BuildConfig
import dev.pioogle.discover.MainActivity
import dev.pioogle.discover.R
import dev.pioogle.discover.data.Prefs
import java.util.concurrent.TimeUnit

/** Okresowe sprawdzanie GitHub Releases; przy nowej wersji pokazuje powiadomienie (raz na wersje). */
class UpdateCheckWorker(private val appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        Prefs.init(appContext)
        if (!Prefs.autoUpdateCheck) return Result.success()
        val info = try {
            Updater.checkAndStore()
        } catch (_: Exception) {
            // Brak sieci albo limit GitHuba – sprobujemy przy nastepnym okresie (maks. 2 szybkie ponowienia).
            return if (runAttemptCount < 2) Result.retry() else Result.success()
        }
        if (info != null && Versions.isNewer(info.tag, BuildConfig.VERSION_NAME) && Prefs.lastNotifiedTag != info.tag && Prefs.skippedTag != info.tag) {
            if (UpdateNotifications.notify(appContext, info)) Prefs.lastNotifiedTag = info.tag
        }
        return Result.success()
    }

    companion object {
        const val WORK_NAME = "pioogle-update-check"

        /** Wlacza albo wylacza harmonogram wg ustawienia uzytkownika. */
        fun schedule(context: Context) {
            val wm = WorkManager.getInstance(context)
            if (!Prefs.autoUpdateCheck) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(12, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}

object UpdateNotifications {
    private const val CHANNEL = "updates"
    private const val ID = 4201

    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Zwraca true, gdy powiadomienie faktycznie poszlo (przy braku zgody sprobujemy znowu przy nastepnej okazji). */
    fun notify(context: Context, info: ReleaseInfo): Boolean {
        if (!hasPermission(context) || !NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.update_channel), NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val version = info.tag.removePrefix("v")
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_update)
            .setContentTitle(context.getString(R.string.update_notif_title))
            .setContentText(context.getString(R.string.update_notif_text, version))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        return runCatching { NotificationManagerCompat.from(context).notify(ID, n) }.isSuccess
    }

    fun cancel(context: Context) = NotificationManagerCompat.from(context).cancel(ID)
}
