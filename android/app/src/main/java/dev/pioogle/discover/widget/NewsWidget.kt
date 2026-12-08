package dev.pioogle.discover.widget

import androidx.glance.LocalContext
import dev.pioogle.discover.R

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceTheme
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import dev.pioogle.discover.data.Card
import dev.pioogle.discover.data.FeedRepository
import dev.pioogle.discover.data.ImageLoader
import dev.pioogle.discover.data.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

private data class Row2(val card: Card, val thumb: Bitmap?)

class NewsWidget : GlanceAppWidget() {
    private companion object {
        const val TTL_MS = 10 * 60 * 1000L
        var cachedRows: List<Row2>? = null
        var cachedAt = 0L
        var cachedRev = -1
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Launcher potrafi odpytywac widzet przy kazdym odblokowaniu; swieze dane z pamieci oszczedzaja siec i przeladowania.
        Prefs.init(context)
        val cached = cachedRows
        val rows = if (cached != null && cachedRev == Prefs.revision && SystemClock.elapsedRealtime() - cachedAt < TTL_MS) cached else withContext(Dispatchers.IO) {
            val cards = runCatching { FeedRepository.load(8) }.getOrDefault(emptyList())
            // Miniatury pobieramy rownolegle; male (192 px), bo RemoteViews ma limit pamieci.
            coroutineScope {
                cards.map { c -> async { Row2(c, c.imageUrl?.let { ImageLoader.load(it, 192) }) } }.awaitAll()
            }
        }.also { if (it.isNotEmpty()) { cachedRows = it; cachedRev = Prefs.revision; cachedAt = SystemClock.elapsedRealtime() } }
        provideContent { GlanceTheme { Content(rows) } }
    }

    @Composable
    private fun Content(rows: List<Row2>) {
        Column(
            GlanceModifier.fillMaxSize().background(GlanceTheme.colors.widgetBackground).cornerRadius(24.dp).padding(12.dp),
        ) {
            Text(
                "Pioogle Discover",
                style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold),
            )
            if (rows.isEmpty()) {
                Text(LocalContext.current.getString(R.string.widget_empty), style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 14.sp))
            } else {
                LazyColumn {
                    items(rows) { r ->
                        Row(
                            GlanceModifier.fillMaxWidth().padding(vertical = 6.dp).clickable(
                                actionStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse(r.card.url))),
                            ),
                        ) {
                            if (r.thumb != null) {
                                Image(
                                    provider = ImageProvider(r.thumb),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = GlanceModifier.size(64.dp).cornerRadius(12.dp),
                                )
                                Spacer(GlanceModifier.width(10.dp))
                            }
                            Column {
                                Text(r.card.source.uppercase(), style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 10.sp))
                                Text(r.card.title, maxLines = 3, style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp))
                            }
                        }
                    }
                }
            }
        }
    }
}

class NewsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NewsWidget()
}
