package dev.pioogle.discover.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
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
import java.util.Calendar
import java.util.concurrent.TimeUnit

/** Okresowe sprawdzanie GitHub Releases; o nowej wersji powiadamia raz, wedlug zasad z [UpdateWatch]. */
class UpdateCheckWorker(private val appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        Prefs.init(appContext)
        val result = UpdateWatch.check(object : UpdateWatch.Phone {
            override val wanted get() = Prefs.autoUpdateCheck
            override val allowed get() = UpdateNotifications.allowed(appContext)
            override val inUse get() = MainActivity.onScreen
            override val skipped get() = Prefs.skippedTag
            override var said: String?
                get() = Prefs.lastNotifiedTag
                set(v) { Prefs.lastNotifiedTag = v }

            override fun newer(): ReleaseInfo? {
                Updater.checkAndStore()
                return Updater.available()
            }

            override fun say(release: ReleaseInfo) = UpdateNotifications.notify(appContext, release)
            override fun clear() = UpdateNotifications.cancel(appContext)
        })
        // Brak sieci albo limit GitHuba: maks. 2 szybkie ponowienia, potem dopiero nastepny okres.
        return if (result == UpdateWatch.Result.FAILED && runAttemptCount < 2) Result.retry() else Result.success()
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

    /** Android ucina tekst powiadomienia po 1024 znakach. */
    private const val MAX_TEXT = 1000

    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** false bez zgody albo gdy uzytkownik wylaczyl w Androidzie powiadomienia aplikacji lub sam kanal aktualizacji. */
    fun allowed(context: Context): Boolean {
        val nm = NotificationManagerCompat.from(context)
        return hasPermission(context) && nm.areNotificationsEnabled() &&
            nm.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    /** Pokazuje liste zmian od zainstalowanej wersji i „Zaktualizuj”. Zwraca true, gdy powiadomienie faktycznie poszlo. */
    fun notify(context: Context, info: ReleaseInfo): Boolean {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.update_channel), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val title = context.getString(R.string.update_notif_title, info.tag.removePrefix("v"))
        val polish = context.resources.getBoolean(R.bool.notes_in_polish)
        val text = UpdateWatch.summary(info.changesSince(BuildConfig.VERSION_NAME).map { it.inLanguage(polish) }, MAX_TEXT) {
            context.resources.getQuantityString(R.plurals.update_notif_more, it, it)
        }.ifEmpty { context.getString(R.string.update_no_notes) }
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_update)
            .setContentTitle(title)
            .setContentText(text.replace('\n', ' '))
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open(context, download = false))
            .addAction(0, context.getString(R.string.update_notif_action), open(context, download = true))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setSilent(UpdateWatch.quietHour(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)))
            .build()
        return runCatching { NotificationManagerCompat.from(context).notify(ID, n) }.isSuccess
    }

    /** Osobny kod dla kazdego celu, bo same dodatki intentu nie rozrozniaja PendingIntentow. */
    private fun open(context: Context, download: Boolean): PendingIntent = PendingIntent.getActivity(
        context, if (download) 2 else 1,
        Intent(context, UpdateOpenActivity::class.java)
            .putExtra(UpdateOpenActivity.EXTRA_DOWNLOAD, download)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Uzytkownik zajal sie ta wersja w aplikacji, wiec powiadomienie o niej jest zbedne. */
    fun markKnown(context: Context, tag: String) {
        Prefs.lastNotifiedTag = tag
        cancel(context)
    }

    /** Ustawienia powiadomien tej aplikacji w Androidzie – po odmowie system nie pokazuje juz swojego pytania. */
    fun openSettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
            )
        }
    }

    fun cancel(context: Context) = NotificationManagerCompat.from(context).cancel(ID)
}
