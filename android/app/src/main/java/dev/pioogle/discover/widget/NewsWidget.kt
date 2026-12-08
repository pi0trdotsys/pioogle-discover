package dev.pioogle.discover.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.Composable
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
import dev.pioogle.discover.data.Card
import dev.pioogle.discover.data.FeedRepository
import dev.pioogle.discover.data.ImageLoader
import dev.pioogle.discover.data.DayTheme
import dev.pioogle.discover.data.DayThemeEngine
import dev.pioogle.discover.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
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
        const val REFRESH_WORK_NAME = "pioogle_widget_refresh"

        /** Periodicny refresh widżetu (min. 15 min wg wymagań systemu). */
        fun widgetRefreshRequest(): PeriodicWorkRequest =
            PeriodicWorkRequest.Builder(WidgetRefreshWorker::class.java, java.time.Duration.ofMinutes(15)).build()

        private var cachedRows: List<Row2>? = null
        private var cachedAt = 0L
        private var cachedRev = -1
        private var diskCache: List<Card>? = null
        private var diskFetchedAt = 0L
        private var diskRev = -1

        private fun loadDisk(context: Context, rev: Int, ttlMs: Long): List<Card>? {
            val cached = diskCache ?: readFromDisk(context, rev) ?: return null
            if (diskRev != rev) return null
            if (SystemClock.elapsedRealtime() - diskFetchedAt >= ttlMs) return null
            return cached
        }

        private fun readFromDisk(context: Context, rev: Int): List<Card>? {
            return try {
                val text = context.applicationContext.openFileInput(FEED_CACHE_FILE).bufferedReader().use { it.readText() }
                val root = JSONObject(text)
                if (root.optInt("rev", -1) != rev) return null
                val arr = root.getJSONArray("items")
                val out = mutableListOf<Card>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    out.add(
                        Card(
                            id = o.getString("id"),
                            title = o.getString("title"),
                            url = o.getString("url"),
                            source = o.getString("source"),
                            publishedAt = o.getLong("publishedAt"),
                            reason = if (o.isNull("reason")) null else o.getString("reason"),
                            imageUrl = if (o.isNull("imageUrl")) null else o.getString("imageUrl"),
                            topic = o.getString("topic"),
                            score = o.getDouble("score"),
                        ),
                    )
                }
                out
            } catch (_: Exception) {
                null
            }
        }

        private fun saveDisk(context: Context, rev: Int, cards: List<Card>) {
            try {
                val root = JSONObject()
                root.put("rev", rev)
                val arr = JSONArray()
                cards.forEach { c ->
                    val o = JSONObject()
                    o.put("id", c.id).put("title", c.title).put("url", c.url).put("source", c.source)
                    o.put("publishedAt", c.publishedAt).put("reason", c.reason ?: JSONObject.NULL).put("imageUrl", c.imageUrl ?: JSONObject.NULL)
                    o.put("topic", c.topic).put("score", c.score)
                    arr.put(o)
                }
                root.put("items", arr)
                context.applicationContext.openFileOutput(FEED_CACHE_FILE, Context.MODE_PRIVATE).use { it.write(root.toString().toByteArray(Charsets.UTF_8)) }
                diskCache = cards
                diskFetchedAt = SystemClock.elapsedRealtime()
                diskRev = rev
            } catch (_: Exception) {
                // Brak miejsca / błąd IO – cache się nie zapisze, feed wróci do sieci.
            }
        }

        /** Wymusza pobranie swiezych danych przy najblizszym odswiezeniu widzetu. */
        fun invalidate() { cachedAt = 0L }
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Launcher potrafi odpytywac widzet przy kazdym odblokowaniu; swieze dane z pamieci oszczedzaja siec i przeladowania.
        Prefs.init(context)
        val cached = cachedRows
        val usable = cached != null && cachedRev == Prefs.revision && SystemClock.elapsedRealtime() - cachedAt < TTL_MS
        val rows: List<Row2> = if (usable) cached!!
        else runCatching { withContext(Dispatchers.IO) {
            val fromDisk = loadDisk(context, Prefs.revision, DISK_TTL_MS)
            if (fromDisk != null) fromDisk.map { c -> Row2(c, c.imageUrl?.let { ImageLoader.load(it, 480) }) }
            else {
                val cards = runCatching { FeedRepository.load(ITEMS) }.getOrDefault(emptyList())
                // Miniatury pobieramy rownolegle; male (160 px), bo RemoteViews ma limit pamieci.
                coroutineScope {
                    cards.map { c -> async { Row2(c, c.imageUrl?.let { ImageLoader.load(it, 480) }) } }.awaitAll()
                }
            }
        } }.getOrDefault(emptyList()).let { fresh ->
            // Gdy sieci brak, zostaw to, co juz pokazywalismy.
            if (fresh.isEmpty()) (cached ?: fresh) else fresh.also {
                cachedRows = it
                cachedRev = Prefs.revision
                cachedAt = SystemClock.elapsedRealtime()
                saveDisk(context, Prefs.revision, it.map { r -> r.card })
            }
        }
        provideContent { GlanceTheme { Content(rows, DayThemeEngine.today()) } }
    }

    @Composable
    private fun Content(rows: List<Row2>, theme: DayTheme) {
        val bgProvider = runCatching { BitmapImageProvider(DayThemeEngine.renderBackground(theme, 1080)) }.getOrNull() ?: ImageProvider(R.drawable.widget_bg)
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
            val now = remember { Calendar.getInstance() }
            val dateText = remember(now) { SimpleDateFormat("EEE, d MMM", Locale("pl")).format(now.time) }
            val holidayName = if (theme.isHoliday) (if (Prefs.language == "en") theme.holidayNameEn ?: theme.holidayName else theme.holidayName) else null
            val headline = if (holidayName != null) "$dateText · $holidayName" else dateText
            Text(
                headline,
                modifier = GlanceModifier.padding(horizontal = 4.dp),
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp),
            )
            if (rows.isEmpty()) {
                Text(
                    LocalContext.current.getString(R.string.widget_empty),
                    modifier = GlanceModifier.padding(8.dp),
                    style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 14.sp),
                )
            } else {
                LazyColumn {
                    items(rows) { r ->
                        CarouselPage(r)
                    }
                }
            }
        }
    }
}

/** Strona "karuzeli": pełnoekranowa karta artykułu (obraz + tekst), gestem scroll (fling) przechodzimy do następnej. */
@Composable
private fun CarouselPage(r: Row2) {
    Column(
        GlanceModifier.fillMaxWidth().background(
            r.thumb?.let { BitmapImageProvider(it) } ?: ImageProvider(R.drawable.widget_bg),
        ).clickable(actionStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse(r.card.url)))).padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        r.thumb?.let { thumb ->
            Box(
                modifier = GlanceModifier.fillMaxWidth().height(140.dp).background(Color(0xB3000000)),
            ) {
                Image(
                    provider = ImageProvider(thumb),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = GlanceModifier.fillMaxWidth().height(140.dp),
                )
            }
            Spacer(GlanceModifier.height(8.dp))
        }
        Text(r.card.source.uppercase(), style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 10.sp, fontWeight = FontWeight.Medium))
        Text(r.card.title, maxLines = 3, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp))
        if (r.card.reason != null) {
            Spacer(GlanceModifier.height(4.dp))
            Text(r.card.reason!!, maxLines = 2, style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp))
        }
    }
}

class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        NewsWidget.invalidate()
        NewsWidget().update(context, glanceId)
    }
}

class NewsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NewsWidget()
}
