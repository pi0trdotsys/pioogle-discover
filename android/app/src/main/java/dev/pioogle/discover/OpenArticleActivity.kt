package dev.pioogle.discover

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.glance.appwidget.updateAll
import dev.pioogle.discover.data.FeedRepository
import dev.pioogle.discover.data.Prefs
import dev.pioogle.discover.widget.NewsWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Przezroczysta trampolina do otwierania artykulu z widzetu.
 *
 * Gdy wlaczone jest „ukryj przeczytane”, adres musi trafic do historii ZANIM odpalimy
 * przegladarke. W kompozycji Glance nie ma na to miejsca (a ActionCallback wewnatrz
 * LazyColumn bywa niepewny na launcherach), wiec karta odpala ta aktywnosc, a ta po kolei:
 * zapisuje przeczytane, odswieza widzet i wystawia przegladarke.
 *
 * Gdy ukrywanie jest wylaczone, widzet idzie bezposrednio przez ACTION_VIEW i ta klasa
 * nie bierze udzialu – dzieki temu zmiana nie ryzykuje otwierania artykulow.
 *
 * Uwaga: `exported="false"` jest bezpieczne, bo start przechodzi przez PendingIntent
 * utworzony przez nasza aplikacje (Glance), a nie przez zewnetrzny Intencja.
 */
class OpenArticleActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent?.data?.toString()
        if (url != null && url.startsWith("http")) {
            Prefs.init(this)
            Prefs.markRead(url)
            FeedRepository.onArticleOpened(url, intent?.getStringExtra("sourceId"), intent?.getStringExtra("topic"))
            if (Prefs.hideRead) {
                // Odswiezamy wszystkie widzety, zeby przeczytany artykul zniknal od razu.
                // Pobieranie feedu nie jest potrzebne – cache w pamieci wystarczy, a `revision`
                // nie wzrosl, wiec render wykorzysta juz wczytane karty.
                val app = applicationContext
                CoroutineScope(Dispatchers.Default).launch {
                    runCatching { NewsWidget().updateAll(app) }
                }
            }
            runCatching {
                startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE),
                )
            }
        }
        // Theme.Translucent – musimywjsc wczesniej niz onResume, wiec konczymy od razu.
        finish()
    }
}
