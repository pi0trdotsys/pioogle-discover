# Lista zmian

Aplikacja pokazuje te opisy przed aktualizacją (Ustawienia → Aktualizacje aplikacji). Przy wydaniu workflow bierze stąd sekcję
z numerem wersji i nie opublikuje wersji bez opisu. Starsze wersje są w [wydaniach na GitHubie](https://github.com/pi0trdotsys/pioogle-discover/releases).

## Następna wersja

- Opis zmian jest tylko w języku aplikacji. Wcześniej wersje opisane po polsku i po angielsku pokazywały oba opisy naraz, także w powiadomieniu.

### English

- The list of changes is only in the language of the app. Versions described in Polish and in English used to show both at once, also in the notification.

## 0.21.0

- **Animowany ekran startowy** z literą P w kolorach Pioogle i logo NullPointer Studio.
- Na końcu Ustawień jest znak studia, a stopka zawsze podaje prawdziwy numer wersji. W 0.20.0 było tam jeszcze 0.19.0.
- **Powiadomienie o nowej wersji pokazuje, co się zmieniło,** także w pominiętych wersjach, i ma przycisk „Zaktualizuj”, który od razu zaczyna pobieranie. Dotknięcie samego powiadomienia otwiera pełną listę i niczego nie pobiera.
- Powiadomienie znika po aktualizacji, nie przychodzi, gdy ustawienia są otwarte, a od 22 do 8 jest bez dźwięku.
- **Angielska wersja nie miesza już języków.** Data i powód wyboru artykułu na widżecie oraz dwa komunikaty o błędach w ustawieniach były zawsze po polsku, a nazwa święta zależała od języka artykułów.
- Gdy zmienisz język telefonu, widżet zmienia go od razu. Wcześniej czekał na następne odświeżenie.
- O zgodę na powiadomienia aplikacja pyta raz, dopiero przy drugim otwarciu, i wyjaśnia, po co jest. Zgodzić się można też później w Ustawienia → Aktualizacje aplikacji.

### English

- **Animated start screen** with the letter P in the Pioogle colours and the NullPointer Studio logo.
- The studio mark is at the end of Settings, and the footer always gives the real version number. In 0.20.0 it still said 0.19.0.
- **The notification about a new version shows what has changed,** also in the versions you skipped, and has an “Update” button that starts the download at once. Tapping the notification itself opens the full list and downloads nothing.
- The notification goes away after the update, does not come while the settings are open, and makes no sound between 10 pm and 8 am.
- **The English version no longer mixes languages.** The date and the reason for each article on the widget, and two error messages in the settings, were always in Polish, and the holiday name followed the language of the articles.
- When you change the language of the phone, the widget follows at once. It used to wait for the next refresh.
- The app asks for permission to send notifications only once, the second time you open it, and explains what it is for. You can also allow them later in Settings → App updates.

## 0.20.0

- **Pełna lista zmian przed aktualizacją.** Ustawienia pokazują wszystko, co zmieniło się od Twojej wersji, osobno dla każdej wersji, także tych pominiętych. Wcześniej był tylko początek opisu najnowszej, ucięty po 600 znakach.
- Czytelniejsze opisy: nagłówki i punkty zamiast jednego bloku tekstu. Nie trzeba już otwierać GitHuba, żeby zobaczyć zmiany.
- Przycisk „Pobierz i zainstaluj” jest nad listą zmian, więc nie trzeba do niego przewijać.
- Gdy GitHub odpowie czymś nieczytelnym, aplikacja napisze, że nie udało się sprawdzić, zamiast „Masz najnowszą wersję”.

## 0.19.0

- **Nowe od ostatniej wizyty:** panel oznacza artykuły, które pojawiły się od ostatniego otwarcia, i podaje ich liczbę.
- **Mniej powtórek:** ta sama historia z kilku serwisów jest jedną kartą z dopiskiem „Także w”.
- **Raport awarii:** po zawieszeniu ustawienia pokazują raport, który możesz skopiować lub udostępnić. Nic nie wysyła się samo.
- Wybraną wersję aktualizacji można pominąć.
- Poprawione daty świąt ruchomych: Ramadan, Chanuka, Diwali, Chiński Nowy Rok i Wielki Piątek.
- Szybsze odświeżanie: serwer nie przesyła drugi raz listy, która się nie zmieniła.

## 0.18.1

- Naprawiona awaria przy starcie i widżet, który się nie ładował (błąd wersji 0.17.0 i 0.18.0).

## 0.18.0

- Aktualizacje z poziomu aplikacji: sprawdzanie, powiadomienie, pobranie i instalacja.
