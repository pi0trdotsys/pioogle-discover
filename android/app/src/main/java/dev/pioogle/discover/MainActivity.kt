package dev.pioogle.discover

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

/** Minimalny ekran startowy: instrukcja podpiecia feedu w Lawnchair. */
class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (24 * resources.displayMetrics.density).toInt()
        setContentView(TextView(this).apply {
            setPadding(pad, pad * 2, pad, pad)
            setTextColor(0xFFFFFFFF.toInt())
            setBackgroundColor(0xFF0F131A.toInt())
            textSize = 16f
            text = "Pioogle Discover 0.1.4 beta\n\n" +
                "1. W Lawnchair wlacz w menu Debug opcje ignorowania bialej listy feedu.\n" +
                "2. W ustawieniach Lawnchair wybierz dostawce feedu: Pioogle Discover.\n" +
                "3. Przesun palcem w prawo od lewej krawedzi ekranu glownego.\n\n" +
                "Widzet dodasz z listy widzetow."
        })
    }
}
