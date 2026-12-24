package dev.pioogle.discover.update

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import dev.pioogle.discover.MainActivity

/**
 * Cel powiadomienia o nowej wersji. Nie ma wlasnego ekranu: zapisuje, co uzytkownik wybral, i otwiera ustawienia
 * na aktualizacjach. Android 12+ nie pozwala otworzyc ekranu z odbiornika ani uslugi, dlatego to aktywnosc.
 */
class UpdateOpenActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Przycisk, inaczej niz dotkniecie, sam nie zamyka powiadomienia.
        UpdateNotifications.cancel(this)
        UpdateRequest.show = true
        UpdateRequest.download = intent.getBooleanExtra(EXTRA_DOWNLOAD, false)
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
        finish()
    }

    companion object {
        const val EXTRA_DOWNLOAD = "download"
    }
}
