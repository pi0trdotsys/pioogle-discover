# Lista zmian

Aplikacja pokazuje te opisy przed aktualizacją (Ustawienia → Aktualizacje aplikacji). Przy wydaniu workflow bierze stąd sekcję
z numerem wersji i nie opublikuje wersji bez opisu. Starsze wersje są w [wydaniach na GitHubie](https://github.com/pi0trdotsys/pioogle-discover/releases).

## 0.21.0

- **Animowany ekran startowy** z literą P w kolorach Pioogle i logo NullPointer Studio.
- Na końcu Ustawień jest znak studia, a stopka zawsze podaje prawdziwy numer wersji. W 0.20.0 było tam jeszcze 0.19.0.
- **Powiadomienie o nowej wersji pokazuje, co się zmieniło,** także w pominiętych wersjach, i ma przycisk „Zaktualizuj”, który od razu zaczyna pobieranie. Dotknięcie samego powiadomienia otwiera pełną listę i niczego nie pobiera.
- Powiadomienie znika po aktualizacji, nie przychodzi, gdy ustawienia są otwarte, a od 22 do 8 jest bez dźwięku.
- **Angielska wersja nie miesza już języków.** Data i powód wyboru artykułu na widżecie oraz dwa komunikaty o błędach w ustawieniach były zawsze po polsku, a nazwa święta zależała od języka artykułów.
- O zgodę na powiadomienia aplikacja pyta raz, dopiero przy drugim otwarciu, i wyjaśnia, po co jest. Zgodzić się można też później w Ustawienia → Aktualizacje aplikacji.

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
