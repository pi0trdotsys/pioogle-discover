package dev.pioogle.discover

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.glance.appwidget.updateAll
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.WorkManager
import androidx.activity.result.contract.ActivityResultContracts
import dev.pioogle.discover.data.Prefs
import dev.pioogle.discover.update.UpdateCheckWorker
import dev.pioogle.discover.update.UpdateNotifications
import dev.pioogle.discover.ui.PioogleTheme
import dev.pioogle.discover.ui.SettingsScreen
import dev.pioogle.discover.widget.NewsWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Ekran ustawien: jezyk, tematy, zrodla i wlasne kanaly RSS. */
class MainActivity : ComponentActivity() {
    private var startRevision = 0
    private var canOpenArticles by mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        showAppSplash()
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        startRevision = Prefs.revision
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            // Stan motywu trzymamy w Compose, zeby przełączanie dzialalo od razu (bez restartu).
            var themeMode by remember { mutableStateOf(Prefs.themeMode) }
            var dynamicColors by remember { mutableStateOf(Prefs.dynamicColors) }
            PioogleTheme(themeMode, dynamicColors) {
                SettingsScreen(
                    canOpenArticles = canOpenArticles,
                    onGrantOpenArticles = ::openOverlayPermissionSettings,
                    themeMode = themeMode,
                    onThemeMode = { themeMode = it; Prefs.themeMode = it },
                    dynamicColors = dynamicColors,
                    onDynamicColors = { dynamicColors = it; Prefs.dynamicColors = it },
                )
            }
        }

        // Sprawdzanie aktualizacji w tle (co ok. 12 h) + jednorazowa prosba o zgode na powiadomienia (Android 13+).
        UpdateCheckWorker.schedule(applicationContext)
        if (Prefs.autoUpdateCheck && !Prefs.askedNotifications && !UpdateNotifications.hasPermission(this)) {
            Prefs.askedNotifications = true
            registerForActivityResult(ActivityResultContracts.RequestPermission()) { }.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }

        // Automatyczne odswieżanie widżetu (WorkManager, okres min. 15 min).
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            NewsWidget.REFRESH_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            NewsWidget.widgetRefreshRequest(Prefs.refreshIntervalMin),
        )
    }

    override fun onResume() {
        super.onResume()
        canOpenArticles = Settings.canDrawOverlays(this)
    }

    private fun openOverlayPermissionSettings() {
        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
    }

    override fun onStop() {
        super.onStop()
        // Zmienione ustawienia: odswiez widzet (panel odswieza sie sam przy nastepnym otwarciu).
        if (Prefs.revision != startRevision) {
            startRevision = Prefs.revision
            val app = applicationContext
            CoroutineScope(Dispatchers.Default).launch { runCatching { NewsWidget().updateAll(app) } }
            // REPLACE, bo przy zmianie interwalu odswiezania musi powstac nowy harmonogram
            // (na starcie uzywamy KEEP, zeby nie zerowac licznika przy kazdym otwarciu aplikacji).
            WorkManager.getInstance(app).enqueueUniquePeriodicWork(
                NewsWidget.REFRESH_WORK_NAME,
                ExistingPeriodicWorkPolicy.REPLACE,
                NewsWidget.widgetRefreshRequest(Prefs.refreshIntervalMin),
            )
        }
    }
}
