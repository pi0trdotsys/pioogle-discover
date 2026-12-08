package dev.pioogle.discover.ui

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.pioogle.discover.data.CustomSource
import dev.pioogle.discover.data.FeedRepository
import dev.pioogle.discover.data.Prefs
import dev.pioogle.discover.data.SourceInfo
import dev.pioogle.discover.data.SourcesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URI

/** Material You: kolory z tapety (Android 12+), a na starszych wersjach staly zestaw w stylu Google. */
@Composable
fun PioogleTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme(primary = Color(0xFF8AB4F8), secondaryContainer = Color(0xFF3C4A6B))
        else -> lightColorScheme(primary = Color(0xFF1A73E8))
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

/** Tlo zbudowane z kolorow dynamicznych: gradient powierzchni i miekkie poswiaty primary/tertiary/secondary. */
@Composable
private fun Modifier.pioogleBackground(): Modifier {
    val cs = MaterialTheme.colorScheme
    val top = cs.background
    val bottom = cs.surfaceContainerHigh
    val glow1 = cs.primary.copy(alpha = 0.30f)
    val glow2 = cs.tertiary.copy(alpha = 0.24f)
    val glow3 = cs.secondary.copy(alpha = 0.16f)
    return this
        .background(Brush.verticalGradient(listOf(top, bottom)))
        .drawBehind {
            drawRect(Brush.radialGradient(listOf(glow1, Color.Transparent), Offset(size.width * 0.1f, size.height * 0.04f), size.width * 0.95f))
            drawRect(Brush.radialGradient(listOf(glow2, Color.Transparent), Offset(size.width * 0.95f, size.height * 0.5f), size.width * 0.95f))
            drawRect(Brush.radialGradient(listOf(glow3, Color.Transparent), Offset(size.width * 0.15f, size.height * 0.98f), size.width * 0.85f))
        }
}

@Composable
private fun Logo() {
    val g = listOf(Color(0xFF4285F4), Color(0xFFEA4335), Color(0xFFFBBC05), Color(0xFF4285F4), Color(0xFF34A853), Color(0xFFEA4335), Color(0xFFFBBC05))
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        buildAnnotatedString {
            "Pioogle".forEachIndexed { i, c -> withStyle(SpanStyle(color = g[i], fontWeight = FontWeight.Medium)) { append(c) } }
            withStyle(SpanStyle(color = muted, fontWeight = FontWeight.Normal)) { append(" Discover") }
        },
        fontSize = 32.sp,
    )
}

@Composable
private fun Section(title: String, subtitle: String? = null, content: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        color = cs.surfaceContainer.copy(alpha = 0.72f),
        shape = RoundedCornerShape(28.dp),
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                if (subtitle != null) Text(subtitle, fontSize = 13.sp, color = cs.onSurfaceVariant)
            }
            content()
        }
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(canOpenArticles: Boolean, onGrantOpenArticles: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var topics by remember { mutableStateOf(Prefs.topics) }
    var language by remember { mutableStateOf(Prefs.language) }
    var disabled by remember { mutableStateOf(Prefs.disabledSources) }
    var custom by remember { mutableStateOf(Prefs.customSources) }
    var remote by remember { mutableStateOf<List<SourceInfo>?>(null) }
    var remoteError by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        runCatching { withContext(Dispatchers.IO) { SourcesRepository.remote() } }
            .onSuccess { remote = it }
            .onFailure { remoteError = true }
    }

    Box(Modifier.fillMaxSize().pioogleBackground()) {
        Column(
            Modifier.systemBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Logo()
            Text(
                "Wybierz, co chcesz czytać. Ustawienia działają od razu w panelu i widżecie.",
                color = cs.onSurfaceVariant, fontSize = 14.sp, modifier = Modifier.padding(bottom = 4.dp),
            )

            if (!canOpenArticles) {
                Section(
                    "Otwieranie artykułów",
                    "Android blokuje otwieranie linków z panelu feedu, dopóki nie zezwolisz na wyświetlanie nad innymi aplikacjami.",
                ) {
                    Button(onClick = onGrantOpenArticles) { Text("Zezwól") }
                }
            }

            Section("Język artykułów") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("all" to "Wszystkie", "pl" to "Polski", "en" to "English").forEach { (code, label) ->
                        Chip(label, language == code) { language = code; Prefs.language = code }
                    }
                }
            }

            Section("Tematy", "Pokazuj artykuły tylko z zaznaczonych tematów.") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Prefs.ALL_TOPICS.forEach { t ->
                        Chip(Prefs.TOPIC_LABELS.getValue(t), t in topics) {
                            val next = if (t in topics) topics - t else topics + t
                            // Co najmniej jeden temat zawsze zostaje, zeby feed nie byl pusty.
                            if (next.isNotEmpty()) { topics = next; Prefs.topics = next }
                        }
                    }
                }
                Row {
                    TextButton(onClick = { topics = Prefs.ALL_TOPICS.toSet(); Prefs.topics = topics }) { Text("Zaznacz wszystkie") }
                }
            }

            Section("Źródła", "Wyłącz serwisy, których nie chcesz widzieć.") {
                val list = remote
                when {
                    list != null -> list.forEach { s ->
                        SourceRow(s, enabled = s.id !in disabled) { on ->
                            val next = if (on) disabled - s.id else disabled + s.id
                            disabled = next; Prefs.disabledSources = next
                        }
                    }
                    remoteError -> Text("Nie udało się pobrać listy źródeł. Sprawdź połączenie.", color = cs.error)
                    else -> Text("Ładowanie…", color = cs.onSurfaceVariant)
                }
                if (custom.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("Twoje kanały RSS", fontSize = 14.sp, color = cs.onSurfaceVariant)
                    custom.forEach { c ->
                        SourceRow(
                            SourceInfo(c.id, c.name, c.topic, c.lang, true, c.url),
                            enabled = c.id !in disabled,
                            onRemove = {
                                custom = custom - c; Prefs.customSources = custom
                                FeedRepository.forgetCustom(c.id)
                            },
                        ) { on ->
                            val next = if (on) disabled - c.id else disabled + c.id
                            disabled = next; Prefs.disabledSources = next
                        }
                    }
                }
            }

            AddRssSection(onAdd = { src -> custom = custom + src; Prefs.customSources = custom }, existing = custom)

            Section("Jak podpiąć feed w Lawnchair") {
                Text(
                    "1. W szufladzie aplikacji wpisz w wyszukiwarce /lawnchairdebug.\n" +
                        "2. W ustawieniach Lawnchair (ikona klucza) włącz ignorowanie białej listy feedu.\n" +
                        "3. Ustawienia → Ekran główny → włącz feed i wybierz Pioogle Discover.\n" +
                        "4. Przesuń palcem w prawo od lewej krawędzi ekranu głównego.",
                    color = cs.onSurface, fontSize = 14.sp, lineHeight = 21.sp,
                )
            }
            Text("Pioogle Discover 0.3.1 beta", color = cs.onSurfaceVariant.copy(alpha = 0.7f), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
        }
    }
}

@Composable
private fun SourceRow(s: SourceInfo, enabled: Boolean, onRemove: (() -> Unit)? = null, onToggle: (Boolean) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(s.name, color = cs.onSurface, fontSize = 15.sp)
            Text("${Prefs.TOPIC_LABELS[s.topic] ?: "Inne"} · ${s.lang.uppercase()}", color = cs.onSurfaceVariant, fontSize = 12.sp)
        }
        if (onRemove != null) TextButton(onClick = onRemove) { Text("Usuń", color = cs.error) }
        Switch(checked = enabled, onCheckedChange = onToggle)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddRssSection(onAdd: (CustomSource) -> Unit, existing: List<CustomSource>) {
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var topic by remember { mutableStateOf("other") }
    var lang by remember { mutableStateOf("pl") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var ok by remember { mutableStateOf(false) }

    Section("Dodaj własny kanał RSS", "Adres musi zaczynać się od https://. Artykuły pobiera telefon, bez naszego serwera.") {
        OutlinedTextField(
            value = url, onValueChange = { url = it; message = null }, label = { Text("Adres RSS") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = name, onValueChange = { name = it }, label = { Text("Nazwa (opcjonalnie)") },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        Text("Temat", fontSize = 13.sp, color = cs.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Prefs.ALL_TOPICS.forEach { t -> Chip(Prefs.TOPIC_LABELS.getValue(t), topic == t) { topic = t } }
        }
        Text("Język artykułów", fontSize = 13.sp, color = cs.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Polski", lang == "pl") { lang = "pl" }
            Chip("English", lang == "en") { lang = "en" }
        }
        Button(
            enabled = !busy && url.isNotBlank(),
            onClick = {
                val trimmed = url.trim()
                val host = runCatching { URI(trimmed).host }.getOrNull()
                when {
                    !trimmed.startsWith("https://") || host.isNullOrBlank() -> { ok = false; message = "Podaj pełny adres zaczynający się od https://" }
                    existing.any { it.url == trimmed } -> { ok = false; message = "Ten kanał już dodałeś." }
                    else -> {
                        busy = true; message = null
                        scope.launch {
                            val count = runCatching { withContext(Dispatchers.IO) { FeedRepository.probe(trimmed, topic, lang) } }
                            busy = false
                            count.onSuccess { n ->
                                if (n > 0) {
                                    onAdd(CustomSource("custom-" + trimmed.hashCode().toUInt().toString(16), name.trim().ifBlank { host!!.removePrefix("www.") }, trimmed, topic, lang))
                                    url = ""; name = ""; ok = true; message = "Dodano kanał ($n artykułów)."
                                } else { ok = false; message = "Nie znaleziono artykułów w tym kanale." }
                            }.onFailure { ok = false; message = "Nie udało się pobrać kanału. Sprawdź adres." }
                        }
                    }
                }
            },
        ) { Text(if (busy) "Sprawdzanie…" else "Dodaj kanał") }
        message?.let { Text(it, color = if (ok) cs.tertiary else cs.error, fontSize = 13.sp) }
    }
}
