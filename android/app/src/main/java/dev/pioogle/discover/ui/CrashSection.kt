package dev.pioogle.discover.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.pioogle.discover.R
import dev.pioogle.discover.crash.CrashReporter

/** Karta „Aplikacja zawiesila sie ostatnim razem”: kopiuj / udostepnij / odrzuc. Znika, gdy nie ma zapisanego raportu. */
@Composable
fun CrashSection() {
    val ctx = LocalContext.current
    var report by remember { mutableStateOf(CrashReporter.latest(ctx)) }
    val text = report ?: return
    val cs = MaterialTheme.colorScheme
    Section(stringResource(R.string.crash_title), stringResource(R.string.crash_sub)) {
        Text(text.lineSequence().take(3).joinToString("\n"), color = cs.onSurfaceVariant, fontSize = 12.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = {
                (ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText("Pioogle crash", text))
            }) { Text(stringResource(R.string.crash_copy)) }
            TextButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }) { Text(stringResource(R.string.crash_share)) }
            TextButton(onClick = { CrashReporter.clear(ctx); report = null }) { Text(stringResource(R.string.crash_dismiss)) }
        }
    }
}
