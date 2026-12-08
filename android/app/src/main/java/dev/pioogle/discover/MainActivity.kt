package dev.pioogle.discover

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import android.os.Bundle
import androidx.glance.appwidget.updateAll
import dev.pioogle.discover.data.Prefs
import dev.pioogle.discover.ui.PioogleTheme
import dev.pioogle.discover.ui.SettingsScreen
import dev.pioogle.discover.widget.NewsWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Ekran ustawien: jezyk, tematy, zrodla i wlasne kanaly RSS. */
class MainActivity : ComponentActivity() {
    private var startRevision = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        startRevision = Prefs.revision
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent { PioogleTheme { SettingsScreen() } }
    }

    override fun onStop() {
        super.onStop()
        // Zmienione ustawienia: odswiez widzet (panel odswieza sie sam przy nastepnym otwarciu).
        if (Prefs.revision != startRevision) {
            startRevision = Prefs.revision
            val app = applicationContext
            CoroutineScope(Dispatchers.Default).launch { runCatching { NewsWidget().updateAll(app) } }
        }
    }
}
