package dev.pioogle.discover.update

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Czego uzytkownik chce po dotknieciu powiadomienia. Ustawia to tylko [UpdateOpenActivity] (nieeksportowana), a nie
 * dodatek w intencie MainActivity, zeby pobierania nie mogla zaczac inna aplikacja. Ekran po odczytaniu kasuje.
 */
object UpdateRequest {
    /** Przewin do „Aktualizacje aplikacji”. */
    var show by mutableStateOf(false)

    /** Od razu zacznij pobieranie, tak jak po dotknieciu „Pobierz i zainstaluj”. */
    var download by mutableStateOf(false)
}
