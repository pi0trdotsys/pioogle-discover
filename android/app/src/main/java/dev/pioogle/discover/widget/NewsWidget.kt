package dev.pioogle.discover.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.color.ColorProvider
import dev.pioogle.discover.data.Card
import dev.pioogle.discover.data.FeedRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class NewsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val cards = withContext(Dispatchers.IO) { runCatching { FeedRepository.load(8) }.getOrDefault(emptyList()) }
        provideContent { Content(cards) }
    }

    @Composable
    private fun Content(cards: List<Card>) {
        Column(
            GlanceModifier.fillMaxSize().background(Color(0xFF0F131A)).cornerRadius(24.dp).padding(12.dp),
        ) {
            Text(
                "Pioogle Discover",
                style = TextStyle(color = ColorProvider(Color(0xFF7FB2FF), Color(0xFF7FB2FF)), fontSize = 12.sp, fontWeight = FontWeight.Bold),
            )
            if (cards.isEmpty()) {
                Text("Brak wiadomosci", style = TextStyle(color = ColorProvider(Color.LightGray, Color.LightGray), fontSize = 14.sp))
            } else {
                LazyColumn {
                    items(cards) { c ->
                        Column(
                            GlanceModifier.fillMaxWidth().padding(vertical = 6.dp).clickable(
                                actionStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse(c.url))),
                            ),
                        ) {
                            Text(c.source.uppercase(), style = TextStyle(color = ColorProvider(Color.Gray, Color.Gray), fontSize = 10.sp))
                            Text(c.title, maxLines = 2, style = TextStyle(color = ColorProvider(Color.White, Color.White), fontSize = 14.sp))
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
