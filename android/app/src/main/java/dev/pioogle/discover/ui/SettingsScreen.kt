package dev.pioogle.discover.ui

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import dev.pioogle.discover.BuildConfig
import dev.pioogle.discover.R
import dev.pioogle.discover.StudioBadge
import dev.pioogle.discover.data.CustomSource
import dev.pioogle.discover.data.FeedRepository
import dev.pioogle.discover.data.ImageLoader
import dev.pioogle.discover.data.NotABackupException
import dev.pioogle.discover.data.Personalization
import dev.pioogle.discover.data.Prefs
import dev.pioogle.discover.data.SettingsBackup
import dev.pioogle.discover.data.SourceInfo
import dev.pioogle.discover.data.SourcesRepository
import dev.pioogle.discover.update.UpdateRequest
import dev.pioogle.discover.widget.NewsWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URI
import kotlin.math.roundToInt

/**
 * Material You: kolory z tapety (Android 12+), a na starszych wersjach staly zestaw w stylu Google.
 *
 * @param themeMode "system", "light" albo "dark" – wymuszony tryb z ustawien.
 * @param dynamicColors czy uzywac kolorow z tapety (Material You).
 */
@Composable
fun PioogleTheme(themeMode: String, dynamicColors: Boolean, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val useDynamic = dynamicColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val scheme = when {
        useDynamic ->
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
internal fun Section(title: String, subtitle: String? = null, content: @Composable () -> Unit) {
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

/** Wiersz „etykieta + przełącznik” – używany w sekcjach ustawień. */
@Composable
internal fun SettingSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = cs.onSurface, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    firstOpen: Boolean,
    canOpenArticles: Boolean,
    onGrantOpenArticles: () -> Unit,
    themeMode: String,
    onThemeMode: (String) -> Unit,
    dynamicColors: Boolean,
    onDynamicColors: (Boolean) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var topics by remember { mutableStateOf(Prefs.topics) }
    var language by remember { mutableStateOf(Prefs.language) }
    var disabled by remember { mutableStateOf(Prefs.disabledSources) }
    var custom by remember { mutableStateOf(Prefs.customSources) }
    var widgetItems by remember { mutableStateOf(Prefs.widgetItems) }
    var widgetImages by remember { mutableStateOf(Prefs.widgetImages) }
    var widgetBgMode by remember { mutableStateOf(Prefs.widgetBgMode) }
    var refreshInterval by remember { mutableStateOf(Prefs.refreshIntervalMin) }
    var muted by remember { mutableStateOf(Prefs.mutedWords) }
    var mutedInput by remember { mutableStateOf("") }
    var feedLimit by remember { mutableStateOf(Prefs.feedLimit) }
    var hideRead by remember { mutableStateOf(Prefs.hideRead) }
    var personalize by remember { mutableStateOf(Prefs.personalize) }
    var profileTopics by remember { mutableStateOf(Personalization.topTopics(Prefs.profile)) }
    var readCount by remember { mutableStateOf(Prefs.readCount()) }
    var weights by remember { mutableStateOf(Prefs.sourceWeights) }
    var cacheBusy by remember { mutableStateOf(false) }
    var cacheMsg by remember { mutableStateOf<String?>(null) }
    var dataMsg by remember { mutableStateOf<String?>(null) }
    var busyData by remember { mutableStateOf(false) }
    var pendingText by remember { mutableStateOf<String?>(null) }
    var pendingImport by remember { mutableStateOf<String?>(null) }
    var remote by remember { mutableStateOf<List<SourceInfo>?>(null) }
    var remoteError by remember { mutableStateOf(false) }

    val createJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val text = pendingText; pendingText = null
        if (uri != null && text != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) } }.isSuccess
                }
                dataMsg = ctx.getString(if (ok) R.string.data_export_done else R.string.data_error)
            }
        }
    }
    val createOpml = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/xml")) { uri ->
        val text = pendingText; pendingText = null
        if (uri != null && text != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) } }.isSuccess
                }
                dataMsg = ctx.getString(if (ok) R.string.data_export_done else R.string.data_error)
            }
        }
    }
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val kind = pendingImport; pendingImport = null
        if (uri != null && kind != null) {
            scope.launch {
                busyData = true
                val text = withContext(Dispatchers.IO) {
                    runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() } }.getOrNull()
                }
                busyData = false
                if (text == null) { dataMsg = ctx.getString(R.string.data_error); return@launch }
                try {
                    if (kind == "json") {
                        val snap = SettingsBackup.parseJson(text)
                        Prefs.applySnapshot(snap)
                        // Odswiezamy lokalny stan Compose, zeby widoczne chipy zmienily sie od razu.
                        topics = Prefs.topics
                        language = Prefs.language
                        disabled = Prefs.disabledSources
                        custom = Prefs.customSources
                        widgetItems = Prefs.widgetItems
                        widgetImages = Prefs.widgetImages
                        widgetBgMode = Prefs.widgetBgMode
                        muted = Prefs.mutedWords
                        feedLimit = Prefs.feedLimit
                        hideRead = Prefs.hideRead
                        readCount = Prefs.readCount()
                        weights = Prefs.sourceWeights
                        onThemeMode(Prefs.themeMode)
                        onDynamicColors(Prefs.dynamicColors)
                        dataMsg = ctx.getString(R.string.data_import_done)
                    } else {
                        val sources = SettingsBackup.parseOpml(text)
                        val existing = Prefs.customSources.map { it.url }.toSet()
                        val added = sources.filter { it.url !in existing }
                        if (added.isEmpty()) {
                            dataMsg = ctx.getString(R.string.opml_empty)
                        } else {
                            Prefs.customSources = Prefs.customSources + added
                            custom = Prefs.customSources
                            dataMsg = ctx.getString(R.string.opml_done, added.size)
                        }
                    }
                } catch (e: NotABackupException) {
                    dataMsg = ctx.getString(R.string.data_not_backup)
                } catch (e: Exception) {
                    dataMsg = ctx.getString(R.string.data_error)
                }
            }
        }
    }

    // Powiadomienie o nowej wersji prowadzi do aktualizacji, takze gdy ekran byl juz otwarty i przewiniety.
    val scroll = rememberScrollState()
    var updatesAt by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(UpdateRequest.show) {
        if (UpdateRequest.show) {
            scroll.scrollTo(snapshotFlow { updatesAt }.filterNotNull().first())
            UpdateRequest.show = false
        }
    }

    LaunchedEffect(Unit) {
        runCatching { withContext(Dispatchers.IO) { SourcesRepository.remote() } }
            .onSuccess { remote = it }
            .onFailure { remoteError = true }
    }

    Box(Modifier.fillMaxSize().pioogleBackground()) {
        Column(
            Modifier.systemBarsPadding().verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Logo()
            Text(
                stringResource(R.string.settings_intro),
                color = cs.onSurfaceVariant, fontSize = 14.sp, modifier = Modifier.padding(bottom = 4.dp),
            )

            CrashSection()
            Box(Modifier.onPlaced { updatesAt = it.positionInParent().y.roundToInt() }) { UpdateSection(firstOpen) }

            if (!canOpenArticles) {
                Section(
                    stringResource(R.string.open_title),
                    stringResource(R.string.open_desc),
                ) {
                    Button(onClick = onGrantOpenArticles) { Text(stringResource(R.string.allow)) }
                }
            }

            Section(stringResource(R.string.lang_title)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("all" to stringResource(R.string.lang_all), "pl" to stringResource(R.string.lang_pl), "en" to stringResource(R.string.lang_en)).forEach { (code, label) ->
                        Chip(label, language == code) { language = code; Prefs.language = code }
                    }
                }
            }

            Section(stringResource(R.string.topics_title), stringResource(R.string.topics_sub)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Prefs.ALL_TOPICS.forEach { t ->
                        Chip(stringResource(Prefs.TOPIC_RES.getValue(t)), t in topics) {
                            val next = if (t in topics) topics - t else topics + t
                            // Co najmniej jeden temat zawsze zostaje, zeby feed nie byl pusty.
                            if (next.isNotEmpty()) { topics = next; Prefs.topics = next }
                        }
                    }
                }
                Row {
                    TextButton(onClick = { topics = Prefs.ALL_TOPICS.toSet(); Prefs.topics = topics }) { Text(stringResource(R.string.select_all)) }
                }
            }

            Section(stringResource(R.string.sources_title), stringResource(R.string.sources_sub)) {
                val list = remote
                when {
                    list != null -> list.forEach { s ->
                        val w = weights[s.id] ?: 1f
                        SourceRow(
                            s,
                            enabled = s.id !in disabled,
                            weight = w,
                            onWeight = {
                                val next = nextWeight(w)
                                val map = if (next == 1f) weights - s.id else weights + (s.id to next)
                                weights = map
                                Prefs.sourceWeights = map
                            },
                        ) { on ->
                            val next = if (on) disabled - s.id else disabled + s.id
                            disabled = next; Prefs.disabledSources = next
                        }
                    }
                    remoteError -> Text(stringResource(R.string.sources_error), color = cs.error)
                    else -> Text(stringResource(R.string.loading), color = cs.onSurfaceVariant)
                }
                if (custom.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.custom_title), fontSize = 14.sp, color = cs.onSurfaceVariant)
                    custom.forEach { c ->
                        val w = weights[c.id] ?: 1f
                        SourceRow(
                            SourceInfo(c.id, c.name, c.topic, c.lang, true, c.url),
                            enabled = c.id !in disabled,
                            weight = w,
                            onRemove = {
                                custom = custom - c; Prefs.customSources = custom
                                FeedRepository.forgetCustom(c.id)
                            },
                            onWeight = {
                                val next = nextWeight(w)
                                val map = if (next == 1f) weights - c.id else weights + (c.id to next)
                                weights = map
                                Prefs.sourceWeights = map
                            },
                        ) { on ->
                            val next = if (on) disabled - c.id else disabled + c.id
                            disabled = next; Prefs.disabledSources = next
                        }
                    }
                }
                if (weights.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            weights = emptyMap()
                            Prefs.sourceWeights = emptyMap()
                        },
                    ) { Text(stringResource(R.string.weights_reset), color = cs.primary) }
                }
            }

            AddRssSection(onAdd = { src -> custom = custom + src; Prefs.customSources = custom }, existing = custom)

            Section(stringResource(R.string.appearance_title), stringResource(R.string.appearance_sub)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "system" to stringResource(R.string.theme_system),
                        "light" to stringResource(R.string.theme_light),
                        "dark" to stringResource(R.string.theme_dark),
                    ).forEach { (mode, label) -> Chip(label, themeMode == mode) { onThemeMode(mode) } }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SettingSwitch(stringResource(R.string.dynamic_colors), dynamicColors, onDynamicColors)
                }
            }

            Section(stringResource(R.string.widget_title), stringResource(R.string.widget_sub)) {
                Text(stringResource(R.string.widget_pages), fontSize = 13.sp, color = cs.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(4, 8, 12).forEach { n ->
                        Chip(n.toString(), widgetItems == n) { widgetItems = n; Prefs.widgetItems = n }
                    }
                }
                SettingSwitch(stringResource(R.string.widget_images), widgetImages) {
                    widgetImages = it; Prefs.widgetImages = it
                }
                Text(stringResource(R.string.widget_bg), fontSize = 13.sp, color = cs.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "auto" to stringResource(R.string.bg_auto),
                        "day" to stringResource(R.string.bg_day),
                        "night" to stringResource(R.string.bg_night),
                    ).forEach { (mode, label) -> Chip(label, widgetBgMode == mode) { widgetBgMode = mode; Prefs.widgetBgMode = mode } }
                }
                Text(stringResource(R.string.widget_restart_hint), fontSize = 12.sp, color = cs.onSurfaceVariant)
                Text(stringResource(R.string.interval_title), fontSize = 13.sp, color = cs.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 60).forEach { m ->
                        Chip(stringResource(R.string.interval_min, m), refreshInterval == m) {
                            refreshInterval = m
                            Prefs.refreshIntervalMin = m
                        }
                    }
                }
            }

            Section(stringResource(R.string.muted_title), stringResource(R.string.muted_sub)) {
                if (muted.isEmpty()) {
                    Text(stringResource(R.string.muted_empty), fontSize = 13.sp, color = cs.onSurfaceVariant)
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        muted.sorted().forEach { w ->
                            Chip("$w ×", true) {
                                val next = muted - w
                                muted = next; Prefs.mutedWords = next
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = mutedInput,
                    onValueChange = { mutedInput = it },
                    label = { Text(stringResource(R.string.muted_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    enabled = mutedInput.isNotBlank(),
                    onClick = {
                        val added = mutedInput.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }
                        if (added.isNotEmpty()) {
                            val next = (muted + added).toSet()
                            muted = next; Prefs.mutedWords = next; mutedInput = ""
                        }
                    },
                ) { Text(stringResource(R.string.save)) }
            }

            Section(stringResource(R.string.read_title), stringResource(R.string.read_sub)) {
                SettingSwitch(stringResource(R.string.hide_read), hideRead) {
                    hideRead = it
                    Prefs.hideRead = it
                }
                Text(
                    stringResource(R.string.read_count, readCount),
                    fontSize = 13.sp,
                    color = cs.onSurfaceVariant,
                )
                Button(
                    enabled = readCount > 0,
                    onClick = {
                        Prefs.clearRead()
                        readCount = 0
                    },
                ) { Text(stringResource(R.string.read_clear)) }
            }

            Section(stringResource(R.string.personalize_title), stringResource(R.string.personalize_sub)) {
                SettingSwitch(stringResource(R.string.personalize_switch), personalize) {
                    personalize = it
                    Prefs.personalize = it
                }
                val topicNames = profileTopics.map { t -> Prefs.TOPIC_RES[t]?.let { id -> stringResource(id) } ?: t }
                Text(
                    if (profileTopics.isEmpty()) stringResource(R.string.personalize_none)
                    else stringResource(R.string.personalize_top, topicNames.joinToString(", ")),
                    fontSize = 13.sp,
                    color = cs.onSurfaceVariant,
                )
                Button(
                    enabled = profileTopics.isNotEmpty(),
                    onClick = {
                        Prefs.resetProfile()
                        profileTopics = emptyList()
                    },
                ) { Text(stringResource(R.string.personalize_reset)) }
            }

            Section(stringResource(R.string.limit_title), stringResource(R.string.limit_sub)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(20, 50, 100).forEach { n ->
                        Chip(n.toString(), feedLimit == n) { feedLimit = n; Prefs.feedLimit = n }
                    }
                }
            }

            Section(stringResource(R.string.cache_title), stringResource(R.string.cache_sub)) {
                Button(
                    enabled = !cacheBusy,
                    onClick = {
                        cacheBusy = true; cacheMsg = null
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                ImageLoader.clear()
                                FeedRepository.clearCaches()
                                NewsWidget.clearDiskCache(ctx)
                            }
                            cacheBusy = false
                            cacheMsg = ctx.getString(R.string.cache_done)
                        }
                    },
                ) { Text(if (cacheBusy) stringResource(R.string.loading) else stringResource(R.string.cache_btn)) }
                cacheMsg?.let { Text(it, fontSize = 13.sp, color = cs.tertiary) }
            }

            Section(stringResource(R.string.data_title), stringResource(R.string.data_sub)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        modifier = Modifier.weight(1f),
                        enabled = !busyData,
                        onClick = { pendingText = SettingsBackup.toJson(); createJson.launch("pioogle-settings.json") },
                    ) { Text(stringResource(R.string.export_json), fontSize = 13.sp) }
                    Button(
                        modifier = Modifier.weight(1f),
                        enabled = !busyData,
                        onClick = { pendingImport = "json"; openFile.launch(arrayOf("*/*")) },
                    ) { Text(stringResource(R.string.import_json), fontSize = 13.sp) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        modifier = Modifier.weight(1f),
                        enabled = !busyData && Prefs.customSources.isNotEmpty(),
                        onClick = { pendingText = SettingsBackup.toOpml(Prefs.customSources); createOpml.launch("pioogle-feeds.opml") },
                    ) { Text(stringResource(R.string.export_opml), fontSize = 13.sp) }
                    Button(
                        modifier = Modifier.weight(1f),
                        enabled = !busyData,
                        onClick = { pendingImport = "opml"; openFile.launch(arrayOf("*/*")) },
                    ) { Text(stringResource(R.string.import_opml), fontSize = 13.sp) }
                }
                dataMsg?.let { Text(it, fontSize = 13.sp, color = cs.tertiary) }
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.reset_sub), fontSize = 12.sp, color = cs.onSurfaceVariant)
                Button(
                    enabled = !busyData,
                    colors = ButtonDefaults.buttonColors(containerColor = cs.error),
                    onClick = {
                        Prefs.reset()
                        topics = Prefs.ALL_TOPICS.toSet()
                        language = "pl"
                        disabled = emptySet()
                        custom = emptyList()
                        widgetItems = 8
                        widgetImages = true
                        widgetBgMode = "auto"
                        muted = emptySet()
                        feedLimit = 100
                        hideRead = false
                        personalize = true
                        profileTopics = emptyList()
                        readCount = Prefs.readCount()
                        weights = emptyMap()
                        onThemeMode("system")
                        onDynamicColors(true)
                        dataMsg = ctx.getString(R.string.reset_done)
                    },
                ) { Text(stringResource(R.string.reset_btn)) }
            }

            Section(stringResource(R.string.lawn_title)) {
                Text(
                    stringResource(R.string.lawn_steps),
                    color = cs.onSurface, fontSize = 14.sp, lineHeight = 21.sp,
                )
            }
            Text(stringResource(R.string.version_footer, BuildConfig.VERSION_NAME), color = cs.onSurfaceVariant.copy(alpha = 0.7f), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
            StudioBadge(color = cs.onSurfaceVariant)
        }
    }
}

@Composable
private fun SourceRow(
    s: SourceInfo,
    enabled: Boolean,
    weight: Float = 1f,
    onRemove: (() -> Unit)? = null,
    onWeight: (() -> Unit)? = null,
    onToggle: (Boolean) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(s.name, color = cs.onSurface, fontSize = 15.sp)
            Text("${stringResource(Prefs.TOPIC_RES[s.topic] ?: R.string.topic_other)} · ${s.lang.uppercase()}", color = cs.onSurfaceVariant, fontSize = 12.sp)
        }
        // Waga rankingu: dotkniecie przechodzi 1 → 1.5 → 2 → 0.5 → 1. Kolor podpowiada,
        // ze zrodek jest w jakis sposob wyróżniony lub stlumiony.
        if (onWeight != null) {
            TextButton(onClick = onWeight, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text(
                    weightLabel(weight),
                    fontSize = 13.sp,
                    fontWeight = if (weight == 1f) FontWeight.Normal else FontWeight.SemiBold,
                    color = when {
                        weight > 1f -> cs.primary
                        weight < 1f -> cs.error
                        else -> cs.onSurfaceVariant
                    },
                )
            }
        }
        if (onRemove != null) TextButton(onClick = onRemove) { Text(stringResource(R.string.remove), color = cs.error) }
        Switch(checked = enabled, onCheckedChange = onToggle)
    }
}

/** Następna waga w cyklu 1 → 1,5 → 2 → 0,5 → 1. Nieznana wartość wraca do 1. */
private fun nextWeight(current: Float): Float {
    val steps = floatArrayOf(0.5f, 1f, 1.5f, 2f)
    val idx = steps.indexOfFirst { it == current }.let { if (it < 0) 1 else it }
    return steps[(idx + 1) % steps.size]
}

/** „×1”, „×1,5”, „×2” – bez zbędnych zer po przecinku. */
private fun weightLabel(w: Float): String =
    if (w == w.toInt().toFloat()) "×${w.toInt()}" else "×$w"

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddRssSection(onAdd: (CustomSource) -> Unit, existing: List<CustomSource>) {
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    var url by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var topic by remember { mutableStateOf("other") }
    var lang by remember { mutableStateOf("pl") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var ok by remember { mutableStateOf(false) }

    Section(stringResource(R.string.add_title), stringResource(R.string.add_sub)) {
        OutlinedTextField(
            value = url, onValueChange = { url = it; message = null }, label = { Text(stringResource(R.string.rss_url)) },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = name, onValueChange = { name = it }, label = { Text(stringResource(R.string.rss_name)) },
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        Text(stringResource(R.string.topic), fontSize = 13.sp, color = cs.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Prefs.ALL_TOPICS.forEach { t -> Chip(stringResource(Prefs.TOPIC_RES.getValue(t)), topic == t) { topic = t } }
        }
        Text(stringResource(R.string.lang_title), fontSize = 13.sp, color = cs.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(stringResource(R.string.lang_pl), lang == "pl") { lang = "pl" }
            Chip(stringResource(R.string.lang_en), lang == "en") { lang = "en" }
        }
        Button(
            enabled = !busy && url.isNotBlank(),
            onClick = {
                val trimmed = url.trim()
                val host = runCatching { URI(trimmed).host }.getOrNull()
                when {
                    !trimmed.startsWith("https://") || host.isNullOrBlank() -> { ok = false; message = ctx.getString(R.string.rss_bad_url) }
                    existing.any { it.url == trimmed } -> { ok = false; message = ctx.getString(R.string.dup) }
                    else -> {
                        busy = true; message = null
                        scope.launch {
                            val count = runCatching { withContext(Dispatchers.IO) { FeedRepository.probe(trimmed, topic, lang) } }
                            busy = false
                            count.onSuccess { n ->
                                if (n > 0) {
                                    onAdd(CustomSource("custom-" + trimmed.hashCode().toUInt().toString(16), name.trim().ifBlank { host!!.removePrefix("www.") }, trimmed, topic, lang))
                                    url = ""; name = ""; ok = true; message = ctx.getString(R.string.added, n)
                                } else { ok = false; message = ctx.getString(R.string.none_found) }
                            }.onFailure { ok = false; message = ctx.getString(R.string.fetch_failed) }
                        }
                    }
                }
            },
        ) { Text(if (busy) stringResource(R.string.checking) else stringResource(R.string.add_btn)) }
        message?.let { Text(it, color = if (ok) cs.tertiary else cs.error, fontSize = 13.sp) }
    }
}
