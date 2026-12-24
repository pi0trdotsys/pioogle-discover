package dev.pioogle.discover.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.BitmapImageProvider
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.work.PeriodicWorkRequest
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dev.pioogle.discover.R
import dev.pioogle.discover.OpenArticleActivity
import dev.pioogle.discover.data.AppLanguage
import dev.pioogle.discover.data.Card
import dev.pioogle.discover.data.FeedRepository
import dev.pioogle.discover.data.ImageLoader
import dev.pioogle.discover.data.DayTheme
import dev.pioogle.discover.data.DayThemeEngine
import dev.pioogle.discover.data.Prefs
import dev.pioogle.discover.data.Reasons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import org.json.JSONArray
import org.json.JSONObject

private data class Row2(val card: Card, val thumb: Bitmap?)

private val GOOGLE_COLORS = listOf(0xFF4285F4, 0xFFEA4335, 0xFFFBBC05, 0xFF4285F4, 0xFF34A853, 0xFFEA4335, 0xFFFBBC05).map { Color(it.toInt()) }

class NewsWidget : GlanceAppWidget() {
    companion object {
        private const val TTL_MS = 10 * 60 * 1000L
        private const val DISK_TTL_MS = 30 * 60 * 1000L
        private const val FEED_CACHE_FILE = "pioogle_feed_cache.json"
        private const val ITEMS = 30

        /**
         * Wersja formatu cache na dysku. V2 dodaje `sourceId` (wagi zrodel) – stary plik
         * bez tego pola nie ma sensu ratowac, wiec po prostu pobieramy feed od nowa.
         */
        private const val CACHE_VERSION = 2

        /**
         * Szerokosc miniatury w karuzeli. Glance tlumaczy LazyColumn na RemoteCollectionItems, czyli
         * WSZYSTKIE strony trafiaja do jednej paczki RemoteViews – dlatego rozdzielczosc miniatur
         * i liczba stron (Prefs.widgetItems) trzymamy w ryzach, zeby nie przekroczyc limitu transakcji.
         */
        private const val THUMB_WIDTH = 320

        const val REFRESH_WORK_NAME = "pioogle_widget_refresh"

        /** Tag logow diagnostycznych widzetu (adb logcat -s PioogleWidget). */
        const val LOG_TAG = "PioogleWidget"

        /** Periodicny refresh widżetu (min. wg ustawienia; min. 15 min wg wymagań systemu). */
        fun widgetRefreshRequest(intervalMin: Int = 15): PeriodicWorkRequest =
            PeriodicWorkRequest.Builder(WidgetRefreshWorker::class.java, java.time.Duration.ofMinutes(intervalMin.coerceAtLeast(15).toLong())).build()

        private var cachedRows: List<Row2>? = null
        private var cachedAt = 0L
        private var cachedRev = -1
        private var diskCache: List<Card>? = null
        private var diskFetchedAt = 0L
        private var diskRev = -1

        /**
         * Ustawiane przy recznym odswiezeniu (przycisk refresh). Sprawia, ze NAJBLIZSZE
         * renderowanie pominie cache pamieci ORAZ cache dyskowy i pobierze feed z sieci.
         * Bez tego tap refresh serwowalby stare artykuly z 30-minutowego cache na dysku.
         */
        @Volatile private var forceNetwork = false

        /**
         * Rosnie przy kazdej zmianie jezyka telefonu. Przez ok. 50 s po narysowaniu widzetu Glance trzyma otwarta sesje
         * i samo `update()` nie czyta wtedy tekstow od nowa; zmiana tej liczby rysuje cala tresc jeszcze raz.
         */
        internal val languageChanges = mutableIntStateOf(0)

        /** Zegar scisly (format godziny „odświeżono"); zerowane dopoki nic nie pobrano. */
        @Volatile private var lastRefreshAt = 0L

        private fun loadDisk(context: Context, rev: Int, ttlMs: Long): List<Card>? {
            // Najpierw pamiec procesu, potem plik. Zegar musi byc scisly (wall clock), bo
            // elapsedRealtime startuje od zera po restarcie urzadzenia – dlatego plik trzyma
            // wlasny znacznik `fetchedAt`. Wcześniejsza wersja porownywalala `diskRev` zanim
            // zdolala je ustawic, wiec po restarcie cache dyskowy byl martwy i kazdy render
            // szedl do sieci.
            val mem = diskCache
            if (mem != null && diskRev == rev && System.currentTimeMillis() - diskFetchedAt < ttlMs) return mem
            return readFromDisk(context, rev, ttlMs)
        }

        private fun readFromDisk(context: Context, rev: Int, ttlMs: Long): List<Card>? {
            return try {
                val text = context.applicationContext.openFileInput(FEED_CACHE_FILE).bufferedReader().use { it.readText() }
                val root = JSONObject(text)
                if (root.optInt("v", 1) != CACHE_VERSION) return null
                if (root.optInt("rev", -1) != rev) return null
                val fetchedAt = root.optLong("fetchedAt", 0L)
                if (fetchedAt <= 0L || System.currentTimeMillis() - fetchedAt >= ttlMs) return null
                val arr = root.getJSONArray("items")
                val out = mutableListOf<Card>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val src = o.getString("source")
                    out.add(
                        Card(
                            id = o.getString("id"),
                            title = o.getString("title"),
                            url = o.getString("url"),
                            source = src,
                            sourceId = o.optString("sourceId").ifBlank { src },
                            publishedAt = o.getLong("publishedAt"),
                            reason = if (o.isNull("reason")) null else o.getString("reason"),
                            imageUrl = if (o.isNull("imageUrl")) null else o.getString("imageUrl"),
                            topic = o.getString("topic"),
                            score = o.getDouble("score"),
                        ),
                    )
                }
                // Zapamiętujemy tez w pamieci, zeby kolejny render nie czytal pliku ponownie.
                diskCache = out
                diskFetchedAt = fetchedAt
                diskRev = rev
                out
            } catch (_: Exception) {
                null
            }
        }

        private fun saveDisk(context: Context, rev: Int, cards: List<Card>) {
            try {
                val now = System.currentTimeMillis()
                val root = JSONObject()
                root.put("v", CACHE_VERSION)
                root.put("rev", rev)
                root.put("fetchedAt", now)
                val arr = JSONArray()
                cards.forEach { c ->
                    val o = JSONObject()
                    o.put("id", c.id).put("title", c.title).put("url", c.url).put("source", c.source)
                    o.put("sourceId", c.sourceId)
                    o.put("publishedAt", c.publishedAt).put("reason", c.reason ?: JSONObject.NULL).put("imageUrl", c.imageUrl ?: JSONObject.NULL)
                    o.put("topic", c.topic).put("score", c.score)
                    arr.put(o)
                }
                root.put("items", arr)
                context.applicationContext.openFileOutput(FEED_CACHE_FILE, Context.MODE_PRIVATE).use { it.write(root.toString().toByteArray(Charsets.UTF_8)) }
                diskCache = cards
                diskFetchedAt = now
                diskRev = rev
            } catch (_: Exception) {
                // Brak miejsca / błąd IO – cache się nie zapisze, feed wróci do sieci.
            }
        }

        /**
         * Wymusza pobranie swiezych danych przy najblizszym odswiezeniu widzetu.
         * Kasuje OBIE warstwy cache (pamiec + dysk), nie tylko pamiec – inaczej
         * przycisk refresh nie przynioslby nowych artykulow.
         */
        fun invalidate() {
            cachedAt = 0L
            forceNetwork = true
        }

        /** Usuwa trwaly cache feedu widzetu i jego pamiec podreczna. */
        fun clearDiskCache(context: Context) {
            runCatching { context.applicationContext.deleteFile(FEED_CACHE_FILE) }
            diskCache = null
            diskFetchedAt = 0L
            diskRev = -1
            cachedRows = null
            cachedAt = 0L
            cachedRev = -1
        }
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Launcher potrafi odpytywac widzet przy kazdym odblokowaniu; swieze dane z pamieci oszczedzaja siec i przeladowania.
        Prefs.init(context)
        // Historia przeczytanych zmienia sie BEZ podbijania `revision` (markRead), wiec cache
        // przefiltrujemy przy kazdym renderze – dzięki temu otwarcie artykulu z widzetu
        // od razu go usuwa, a bez sieci nie pobieramy feedu od nowa.
        val readSet = if (Prefs.hideRead) Prefs.readUrls() else emptySet()
        // Przy ukrywaniu przeczytanych pobieramy wiecej, bo czesc wyniku odfiltrujemy.
        val fetchLimit = if (readSet.isEmpty()) ITEMS else maxOf(ITEMS, Prefs.widgetItems * 4)

        val cached = cachedRows
        val force = forceNetwork
        val usable = cached != null && cachedRev == Prefs.revision && SystemClock.elapsedRealtime() - cachedAt < TTL_MS
        // Cache pamieci: odfiltrowany, ale tylko gdy po filtrze zostalo cos do pokazania.
        // Gdy wszystko jest przeczytane, zwracamy null i idziemy po wiecej artykulow.
        val fromMemory: List<Row2>? = if (usable && !force) {
            val kept = if (readSet.isEmpty()) cached!! else cached!!.filter { it.card.url !in readSet }
            if (kept.isNotEmpty() || cached!!.isEmpty()) kept else null
        } else null

        // Czy pobrany feed w ogole mial tresc? Rozroznia „wszystko przeczytane” od awarii sieci.
        var feedHadContent = false

        val rows: List<Row2> = fromMemory ?: runCatching { withContext(Dispatchers.IO) {
            if (force) {
                Log.i(LOG_TAG, "Odswiezenie wymuszone – pomijam cache, pobieram feed z sieci")
                // Tez kasujemy cache RSS wlasnych kanalow, zeby tap refresh dociagnal nowe wpisy.
                FeedRepository.invalidate()
            }
            val fromDisk = if (force) null else loadDisk(context, Prefs.revision, DISK_TTL_MS)
            var networkFailed = false
            var all = fromDisk ?: runCatching { FeedRepository.load(fetchLimit) }
                .onFailure { networkFailed = true }
                .getOrDefault(emptyList())
            // Cache dyskowy wygasl, a sieci brak (tryb samolotowy / slaby zasieg):
            // pokazujemy mimo to to, co juz pobralismy. Wolimy troche stary feed
            // niz pusty widzet, a przy powrocie sieci i tak pobierzemy swieze dane.
            var usedStale = false
            if (all.isEmpty() && networkFailed) {
                all = readFromDisk(context, Prefs.revision, ttlMs = Long.MAX_VALUE).orEmpty()
                usedStale = all.isNotEmpty()
                if (usedStale) Log.i(LOG_TAG, "Brak sieci – pokazuje przestarzaly cache dyskowy (${all.size} kart)")
            }
            feedHadContent = all.isNotEmpty()
            // Do dysku zapisujemy PELNY, nieprzefiltrowany feed – filtry (ukryj przeczytane)
            // zmieniaja sie bez zapisu, a widzet renderuje tylko `widgetItems` stron.
            // Stary cache zapisywany JEST (z oryginalnym `fetchedAt`), zeby kolejny render
            // nie udawal swiezosci – ale tez nie odmawial odswiezenia, gdy siec wroci.
            if (fromDisk == null && all.isNotEmpty() && !usedStale) saveDisk(context, Prefs.revision, all)
            val cards = all.filter { it.url !in readSet }.take(Prefs.widgetItems)
            val withImages = Prefs.widgetImages
            // Miniatury pobieramy rownolegle; male, bo cala paczka RemoteViews ma limit pamieci.
            coroutineScope {
                cards.map { c ->
                    async { Row2(c, if (withImages) c.imageUrl?.let { ImageLoader.load(it, THUMB_WIDTH) } else null) }
                }.awaitAll()
            }
        } }.getOrDefault(emptyList()).let { fresh ->
            // Jedna proba na tapniecie – nawet gdy siec zawiedzie, nie blokujemy kolejnych renderow.
            forceNetwork = false
            when {
                fresh.isNotEmpty() -> fresh.also {
                    cachedRows = it
                    cachedRev = Prefs.revision
                    cachedAt = SystemClock.elapsedRealtime()
                    lastRefreshAt = System.currentTimeMillis()
                }
                // Feed byl dostepny, ale caly jest juz przeczytany: zapisujemy pusty cache,
                // zeby kolejny render nie pobieral feedu w kółko.
                feedHadContent -> emptyList<Row2>().also {
                    cachedRows = it
                    cachedRev = Prefs.revision
                    cachedAt = SystemClock.elapsedRealtime()
                }
                // Gdy sieci brak, zostaw to, co juz pokazywalismy.
                else -> fromMemory ?: emptyList()
            }
        }
        val theme = runCatching { DayThemeEngine.forMode(Prefs.widgetBgMode) }.getOrDefault(DayTheme(id = "auto", label = ""))
        // Pusty widzet przy wlaczonym ukrywaniu zwykle znaczy „juz wszystko przeczytane”,
        // a nie „brak sieci” – pokazujemy wiec inny komunikat.
        val allRead = rows.isEmpty() && readSet.isNotEmpty()
        provideContent { GlanceTheme { key(languageChanges.intValue) { Content(rows, theme, allRead) } } }
    }

    /**
     * Gdy kompozycja się wysypie, Glance i tak pokaże swój ekran błędu
     * („Nie można wyświetlić zawartości"), ale dzięki temu override'owi dokładna przyczyna
     * trafi do logcat pod tagiem [LOG_TAG] – bez tego trzeba by szukać jej po tagu GlanceAppWidget.
     */
    override fun onCompositionError(context: Context, glanceId: GlanceId, appWidgetId: Int, throwable: Throwable) {
        Log.e(LOG_TAG, "Render widzeta nie powiodl sie", throwable)
        super.onCompositionError(context, glanceId, appWidgetId, throwable)
    }

    @Composable
    private fun Content(rows: List<Row2>, theme: DayTheme, allRead: Boolean) {
        // 720 px wystarcza (to gradient + poswiata), a trzyma calkowity rozmiar paczki RemoteViews
        // bezpiecznie ponizej limitu transakcji binder.
        val bgProvider = runCatching { BitmapImageProvider(DayThemeEngine.renderBackground(theme, 720)) }.getOrNull() ?: ImageProvider(R.drawable.widget_bg)
        Column(
            GlanceModifier.fillMaxSize().background(bgProvider).padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Row(GlanceModifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(GlanceModifier.defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
                    "Pioogle".forEachIndexed { i, ch ->
                        Text(ch.toString(), style = TextStyle(color = ColorProvider(GOOGLE_COLORS[i]), fontSize = 17.sp, fontWeight = FontWeight.Medium))
                    }
                    Text(" Discover", style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 17.sp))
                }
                Box(
                    GlanceModifier.size(36.dp).clickable(actionRunCallback<RefreshAction>()),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_refresh),
                        contentDescription = LocalContext.current.getString(R.string.widget_refresh),
                        colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant),
                        modifier = GlanceModifier.size(22.dp),
                    )
                }
            }
            Spacer(GlanceModifier.height(6.dp))
            val language = AppLanguage.of(LocalContext.current)
            val now = remember { Calendar.getInstance() }
            val dateText = remember(now, language) { SimpleDateFormat("EEE, d MMM", language).format(now.time) }
            val holidayName = theme.holidayLabel(language)
            // Widoczny sygnał, ze odswiezanie dziala: data + ewentualne swieto + godzina pobrania.
            val parts = mutableListOf(dateText)
            if (holidayName != null) parts += holidayName
            if (lastRefreshAt > 0) {
                parts += LocalContext.current.getString(R.string.widget_updated, SimpleDateFormat("HH:mm", language).format(java.util.Date(lastRefreshAt)))
            }
            val headline = parts.joinToString(" · ")
            Text(
                headline,
                modifier = GlanceModifier.padding(horizontal = 4.dp),
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp),
            )
            if (rows.isEmpty()) {
                Text(
                    LocalContext.current.getString(if (allRead) R.string.widget_all_read else R.string.widget_empty),
                    modifier = GlanceModifier.padding(8.dp),
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 14.sp),
                )
            } else {
                LazyColumn {
                    items(rows) { r ->
                        CarouselPage(r, theme)
                    }
                }
            }
        }
    }
}

/**
 * Strona "karuzeli": pełnoekranowa karta artykułu (obraz + tekst), gestem scroll (fling)
 * przechodzimy do następnej.
 *
 * UWAGA: tekst leży ZAWSZE na jednolitym tle karty (`theme.colors.card`), a obraz jest
 * w osobnym pasku na górze – dzięki temu tytuł nigdy nie zlewa się z obrazkiem.
 * Świadomie NIE używamy bitmapy jako tła karty: Glance tłumaczy elementy `LazyColumn` na
 * osobne `RemoteViews` i dodatkowa bitmapa na stronę potrafiła przekroczyć limit transakcji
 * (objawiało się to komunikatem Glance „Nie można wyświetlić zawartości").
 */
@Composable
private fun CarouselPage(r: Row2, theme: DayTheme) {
    val c = theme.colors
    val context = LocalContext.current
    // Przy ukrywaniu przeczytanych adres musi trafic do historii ZANIM odpalimy przegladarke.
    // Glance nie daje na to miejsca w LazyColumn, wiec przezroczysta OpenArticleActivity robi
    // to za nas. Domyslnie (ukrywanie wylaczone) zostaje bezposrednie ACTION_VIEW – dzieki
    // temu wylaczenie funkcji nie zmienia dzialania otwierania artykulow nawet o jotę.
    val open = runCatching {
        if (Prefs.hideRead) {
            actionStartActivity(Intent(context, OpenArticleActivity::class.java).setData(Uri.parse(r.card.url))
                .putExtra("sourceId", r.card.sourceId).putExtra("topic", r.card.topic))
        } else {
            actionStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse(r.card.url)))
        }
    }.getOrNull()
    var cardMod = GlanceModifier
        .fillMaxWidth()
        .background(ColorProvider(Color(c.card)))
        .padding(horizontal = 12.dp, vertical = 10.dp)
    if (open != null) cardMod = cardMod.clickable(open)
    Column(cardMod) {
        r.thumb?.let { thumb ->
            Image(
                provider = ImageProvider(thumb),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = GlanceModifier.fillMaxWidth().height(120.dp),
            )
            Spacer(GlanceModifier.height(8.dp))
        }
        Text(r.card.source.uppercase(), style = TextStyle(color = ColorProvider(Color(c.accent)), fontSize = 10.sp, fontWeight = FontWeight.Medium))
        Text(r.card.title, maxLines = 3, style = TextStyle(color = ColorProvider(Color(c.text)), fontSize = 14.sp))
        if (r.card.reason != null) {
            Spacer(GlanceModifier.height(4.dp))
            Text(Reasons.localize(LocalContext.current, r.card.reason!!), maxLines = 2, style = TextStyle(color = ColorProvider(Color(c.muted)), fontSize = 11.sp))
        }
    }
}

class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        // Logowanie pod tagiem NewsWidget.LOG_TAG – dzięki temu widać w logcat,
        // czy tapnięcie w ogóle doszło do akcji (adb logcat -s PioogleWidget).
        Log.i(NewsWidget.LOG_TAG, "Tap: odswiezenie widzeta")
        NewsWidget.invalidate()
        NewsWidget().update(context, glanceId)
        Log.i(NewsWidget.LOG_TAG, "Tap: widzet przeladowany")
    }
}

class NewsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NewsWidget()

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_LOCALE_CHANGED) NewsWidget.languageChanges.intValue++
        super.onReceive(context, intent)
    }
}
