package dev.pioogle.discover.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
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

private val Blue = Color(0xFF4285F4)
private val Red = Color(0xFFEA4335)
private val Yellow = Color(0xFFFBBC05)
private val Green = Color(0xFF34A853)
private val Glass = Color(0x14FFFFFF)
private val GlassBorder = Color(0x26FFFFFF)

@Composable
fun PioogleTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Blue, onPrimary = Color.White, surface = Color(0xFF141A33), onSurface = Color(0xFFE8EAF2),
            background = Color(0xFF0B1020), onBackground = Color(0xFFE8EAF2), secondaryContainer = Color(0x554285F4),
            onSecondaryContainer = Color.White,
        ),
        content = content,
    )
}

/** Tlo: ciemny gradient z miekkimi, kolorowymi poswiatami (niebieskim i fioletowym). */
private fun Modifier.pioogleBackground(): Modifier = this
    .background(Brush.verticalGradient(listOf(Color(0xFF070B18), Color(0xFF0E1330), Color(0xFF1A1240))))
    .drawBehind {
        drawRect(
            Brush.radialGradient(
                listOf(Color(0x554285F4), Color.Transparent),
                center = Offset(size.width * 0.1f, size.height * 0.05f),
                radius = size.width * 0.9f,
            ),
        )
        drawRect(
            Brush.radialGradient(
                listOf(Color(0x44A142F4), Color.Transparent),
                center = Offset(size.width * 0.95f, size.height * 0.55f),
                radius = size.width * 0.9f,
            ),
        )
        drawRect(
            Brush.radialGradient(
                listOf(Color(0x2234A853), Color.Transparent),
                center = Offset(size.width * 0.2f, size.height * 0.98f),
                radius = size.width * 0.8f,
            ),
        )
    }

@Composable
private fun Logo() {
    Text(
        buildAnnotatedString {
            val colors = listOf(Blue, Red, Yellow, Blue, Green, Red, Yellow)
            "Pioogle".forEachIndexed { i, c -> withStyle(SpanStyle(color = colors[i], fontWeight = FontWeight.Medium)) { append(c) } }
            withStyle(SpanStyle(color = Color(0xFFB0B7C3), fontWeight = FontWeight.Normal)) { append(" Discover") }
        },
        fontSize = 32.sp,
    )
}

@Composable
private fun Section(title: String, subtitle: String? = null, content: @Composable () -> Unit) {
    Surface(
        color = Glass,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, GlassBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                if (subtitle != null) Text(subtitle, fontSize = 13.sp, color = Color(0xFF9AA3B5))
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
            selectedContainerColor = Color(0x664285F4),
            selectedLabelColor = Color.White,
            labelColor = Color(0xFFC9CFDC),
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true, selected = selected,
            borderColor = GlassBorder, selectedBorderColor = Blue,
        ),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen() {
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
                color = Color(0xFF9AA3B5), fontSize = 14.sp, modifier = Modifier.padding(bottom = 4.dp),
            )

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
                    remoteError -> Text("Nie udało się pobrać listy źródeł. Sprawdź połączenie.", color = Color(0xFFFFB4AB))
                    else -> Text("Ładowanie…", color = Color(0xFF9AA3B5))
                }
                if (custom.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("Twoje kanały RSS", fontSize = 14.sp, color = Color(0xFF9AA3B5))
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
                    color = Color(0xFFC9CFDC), fontSize = 14.sp, lineHeight = 21.sp,
                )
            }
            Text("Pioogle Discover 0.2 beta", color = Color(0xFF6B7488), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
        }
    }
}

@Composable
private fun SourceRow(s: SourceInfo, enabled: Boolean, onRemove: (() -> Unit)? = null, onToggle: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(s.name, color = Color.White, fontSize = 15.sp)
            Text(
                "${Prefs.TOPIC_LABELS[s.topic] ?: "Inne"} · ${s.lang.uppercase()}",
                color = Color(0xFF8A93A6), fontSize = 12.sp,
            )
        }
        if (onRemove != null) TextButton(onClick = onRemove) { Text("Usuń", color = Color(0xFFFFB4AB)) }
        Switch(
            checked = enabled,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(checkedTrackColor = Blue, checkedThumbColor = Color.White),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddRssSection(onAdd: (CustomSource) -> Unit, existing: List<CustomSource>) {
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var topic by remember { mutableStateOf("other") }
    var lang by remember { mutableStateOf("pl") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var ok by remember { mutableStateOf(false) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White, unfocusedTextColor = Color.White,
        focusedBorderColor = Blue, unfocusedBorderColor = GlassBorder,
        focusedLabelColor = Blue, unfocusedLabelColor = Color(0xFF9AA3B5), cursorColor = Blue,
    )

    Section("Dodaj własny kanał RSS", "Adres musi zaczynać się od https://. Artykuły pobiera telefon, bez naszego serwera.") {
        OutlinedTextField(
            value = url, onValueChange = { url = it; message = null }, label = { Text("Adres RSS") },
            singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors,
        )
        OutlinedTextField(
            value = name, onValueChange = { name = it }, label = { Text("Nazwa (opcjonalnie)") },
            singleLine = true, modifier = Modifier.fillMaxWidth(), colors = fieldColors,
        )
        Text("Temat", fontSize = 13.sp, color = Color(0xFF9AA3B5))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Prefs.ALL_TOPICS.forEach { t -> Chip(Prefs.TOPIC_LABELS.getValue(t), topic == t) { topic = t } }
        }
        Text("Język artykułów", fontSize = 13.sp, color = Color(0xFF9AA3B5))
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
            colors = ButtonDefaults.buttonColors(containerColor = Blue),
        ) { Text(if (busy) "Sprawdzanie…" else "Dodaj kanał") }
        message?.let { Text(it, color = if (ok) Color(0xFF81C995) else Color(0xFFFFB4AB), fontSize = 13.sp) }
    }
}
