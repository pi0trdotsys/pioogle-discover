package dev.pioogle.discover.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.pioogle.discover.data.Prefs

/** Po aktualizacji Android zostawia stare powiadomienie, wiec usuwamy je, gdy nie ma juz nic nowszego. */
class UpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        Prefs.init(context)
        if (Updater.available() == null) UpdateNotifications.cancel(context)
    }
}
