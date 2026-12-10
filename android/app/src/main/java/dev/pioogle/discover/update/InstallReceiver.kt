package dev.pioogle.discover.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.widget.Toast
import dev.pioogle.discover.R

/**
 * Odbiera wynik instalacji z PackageInstaller. Przy `STATUS_PENDING_USER_ACTION` system prosi o potwierdzenie –
 * pokazujemy jego okno. Sukces konczy sie restartem aplikacji przez system, wiec tu nic wiecej nie robimy.
 */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                confirm?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let { runCatching { context.startActivity(it) } }
            }
            PackageInstaller.STATUS_SUCCESS -> Unit
            else -> {
                // Najczestszy powod: inny podpis (stara wersja debug) – system zwraca STATUS_FAILURE_CONFLICT lub INCOMPATIBLE.
                val conflict = status == PackageInstaller.STATUS_FAILURE_CONFLICT || status == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE
                val msg = if (conflict) R.string.update_install_conflict else R.string.update_install_failed
                Toast.makeText(context, context.getString(msg), Toast.LENGTH_LONG).show()
            }
        }
    }

    companion object {
        const val ACTION = "dev.pioogle.discover.action.INSTALL_RESULT"
    }
}
