package dev.pioogle.discover.ui

import android.Manifest
import android.app.Activity
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.booleanResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.pioogle.discover.BuildConfig
import dev.pioogle.discover.R
import dev.pioogle.discover.data.Prefs
import dev.pioogle.discover.update.NoteLine
import dev.pioogle.discover.update.ReleaseInfo
import dev.pioogle.discover.update.ReleaseNotes
import dev.pioogle.discover.update.UpdateCheckWorker
import dev.pioogle.discover.update.UpdateNotifications
import dev.pioogle.discover.update.UpdateRequest
import dev.pioogle.discover.update.UpdateWatch
import dev.pioogle.discover.update.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Sekcja „Aktualizacje”: sprawdzanie GitHub Releases, pobranie i instalacja nowej wersji, ustawienia powiadomien. */
@Composable
fun UpdateSection(firstOpen: Boolean) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf(Updater.available()) }
    var checking by remember { mutableStateOf(false) }
    var upToDate by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var skippedTag by remember { mutableStateOf(Prefs.skippedTag) }
    var auto by remember { mutableStateOf(Prefs.autoUpdateCheck) }
    var canNotify by remember { mutableStateOf(UpdateNotifications.allowed(ctx)) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        canNotify = UpdateNotifications.allowed(ctx)
    }
    // Android sam mowi, ze uzytkownik juz raz odmowil.
    fun refusedOnce() = Build.VERSION.SDK_INT >= 33 &&
        (ctx as? Activity)?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) == true
    var offer by rememberSaveable {
        mutableStateOf(
            UpdateWatch.shouldOffer(
                wanted = Prefs.autoUpdateCheck,
                granted = UpdateNotifications.hasPermission(ctx),
                askedBefore = Prefs.offeredNotifications || Prefs.askedNotifications,
                refused = refusedOnce(),
                firstOpen = firstOpen,
            ),
        )
    }

    fun allowNotifications() {
        val canAsk = Build.VERSION.SDK_INT >= 33 && !UpdateNotifications.hasPermission(ctx) &&
            (!Prefs.askedNotifications || refusedOnce())
        if (canAsk) {
            Prefs.askedNotifications = true
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            UpdateNotifications.openSettings(ctx)
        }
    }

    suspend fun check() {
        if (checking) {
            snapshotFlow { checking }.first { !it }
            return
        }
        checking = true
        message = null
        val r = runCatching { withContext(Dispatchers.IO) { Updater.checkAndStore() } }
        checking = false
        r.onSuccess {
            info = Updater.available()
            upToDate = info == null
            if (info == null) UpdateNotifications.cancel(ctx)
        }.onFailure { message = ctx.getString(R.string.update_check_failed) }
    }

    // Przy otwarciu ustawien odswiezamy informacje po cichu, jesli sa starsze niz godzina.
    LaunchedEffect(Unit) { if (!UpdateRequest.download && Prefs.autoUpdateCheck && Updater.isStale()) check() }

    // Po powrocie do aplikacji: zgode zmienia sie tez w ustawieniach Androida, a nowa wersje moglo znalezc sprawdzanie w tle.
    LifecycleResumeEffect(Unit) {
        canNotify = UpdateNotifications.allowed(ctx)
        if (!busy) info = Updater.available()
        onPauseOrDispose { }
    }

    fun install(release: ReleaseInfo) {
        if (busy) return
        UpdateNotifications.markKnown(ctx, release.tag)
        if (!Updater.canInstall(ctx)) {
            message = ctx.getString(R.string.update_allow_install)
            Updater.openInstallSettings(ctx)
            return
        }
        scope.launch {
            busy = true
            progress = 0f
            message = null
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val file = Updater.download(ctx, release) { done, total ->
                        progress = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null
                    }
                    Updater.install(ctx, file)
                }
            }
            busy = false
            progress = null
            message = result.fold(
                onSuccess = { ctx.getString(R.string.update_installing) },
                onFailure = { ctx.getString(R.string.update_download_failed) },
            )
        }
    }

    // „Zaktualizuj” w powiadomieniu robi to samo co przycisk nizej, razem z kontrola pliku i pytaniem Androida.
    LaunchedEffect(UpdateRequest.download) {
        if (UpdateRequest.download) {
            UpdateRequest.download = false
            scope.launch {
                if (Updater.isStale()) check() // od powiadomienia mogla wyjsc jeszcze nowsza wersja
                info = Updater.available()
                info?.let { install(it) }
            }
        }
    }

    if (offer) {
        fun answer(yes: Boolean) {
            offer = false
            Prefs.offeredNotifications = true
            if (yes) allowNotifications()
        }
        AlertDialog(
            onDismissRequest = { answer(false) },
            title = { Text(stringResource(R.string.update_offer_title)) },
            text = { Text(stringResource(R.string.update_offer_text)) },
            confirmButton = { TextButton(onClick = { answer(true) }) { Text(stringResource(R.string.allow)) } },
            dismissButton = { TextButton(onClick = { answer(false) }) { Text(stringResource(R.string.update_offer_later)) } },
        )
    }

    Section(stringResource(R.string.update_title), stringResource(R.string.update_sub, BuildConfig.VERSION_NAME)) {
        val release = info
        if (release != null && release.tag == skippedTag) {
            // Pominieta wersja: bez przycisku instalacji i bez powiadomien, ale latwo ja przywrocic.
            Text(stringResource(R.string.update_skipped, release.tag.removePrefix("v")), color = cs.onSurfaceVariant, fontSize = 14.sp)
            TextButton(onClick = { Prefs.skippedTag = null; skippedTag = null }) { Text(stringResource(R.string.update_unskip)) }
        } else if (release != null) {
            Text(
                stringResource(R.string.update_available, release.tag.removePrefix("v")),
                color = cs.primary, fontSize = 16.sp,
            )
            Button(enabled = !busy, onClick = { install(release) }) {
                val mb = if (release.apkSize > 0) " (%.1f MB)".format(release.apkSize / 1048576.0) else ""
                Text(stringResource(R.string.update_install) + mb)
            }
            TextButton(enabled = !busy, onClick = {
                Prefs.skippedTag = release.tag
                skippedTag = release.tag
                UpdateNotifications.markKnown(ctx, release.tag)
            }) { Text(stringResource(R.string.update_skip)) }
            progress?.let { LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth()) }
            if (busy && progress == null) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            // Przycisk jest nad lista, bo przy kilku pominietych wersjach lista bywa dluga.
            val polish = booleanResource(R.bool.notes_in_polish)
            Changes(release.changesSince(BuildConfig.VERSION_NAME).map { it.inLanguage(polish) })
        } else if (upToDate) {
            Text(stringResource(R.string.update_up_to_date), color = cs.onSurfaceVariant, fontSize = 14.sp)
        }
        message?.let { Text(it, color = cs.onSurfaceVariant, fontSize = 13.sp) }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(enabled = !checking && !busy, onClick = {
                scope.launch {
                    check()
                    info?.let { UpdateNotifications.markKnown(ctx, it.tag) }
                }
            }) {
                Text(stringResource(if (checking) R.string.update_checking else R.string.update_check_now))
            }
        }
        SettingSwitch(stringResource(R.string.update_auto), auto) {
            auto = it
            Prefs.autoUpdateCheck = it
            UpdateCheckWorker.schedule(ctx)
            if (!it) UpdateNotifications.cancel(ctx)
        }
        Text(stringResource(R.string.update_privacy), color = cs.onSurfaceVariant, fontSize = 12.sp)
        if (auto && !canNotify) {
            TextButton(onClick = { allowNotifications() }) {
                Text(stringResource(R.string.update_allow_notifications))
            }
        }
    }
}

/** Zmiany z kazdej nowszej wersji osobno, od najnowszej i w calosci. */
@Composable
private fun Changes(changes: List<ReleaseNotes>) {
    val cs = MaterialTheme.colorScheme
    Text(stringResource(R.string.update_changes, BuildConfig.VERSION_NAME), color = cs.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    changes.forEach { release ->
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(release.version, color = cs.primary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            val lines = release.lines()
            if (lines.isEmpty()) Text(stringResource(R.string.update_no_notes), color = cs.onSurfaceVariant, fontSize = 13.sp)
            lines.forEach { line ->
                when (line.kind) {
                    NoteLine.Kind.HEADING -> Text(line.text, color = cs.onSurface, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    NoteLine.Kind.BULLET -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("•", color = cs.onSurfaceVariant, fontSize = 13.sp)
                        Text(line.text, color = cs.onSurfaceVariant, fontSize = 13.sp)
                    }
                    NoteLine.Kind.TEXT -> Text(line.text, color = cs.onSurfaceVariant, fontSize = 13.sp)
                }
            }
        }
    }
}
