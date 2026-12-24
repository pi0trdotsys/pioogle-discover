<div align="center">

<img src="docs/icon.svg" width="96" alt="">

# Pioogle Discover

**Wiadomości na Androida, o jedno przesunięcie od ekranu głównego: aplikacja uczy się, co lubisz, i zostawia to na telefonie.**

[🇬🇧 English](README.md) · 🇵🇱 Polski

[![CI](https://github.com/pi0trdotsys/pioogle-discover/actions/workflows/ci.yml/badge.svg)](https://github.com/pi0trdotsys/pioogle-discover/actions/workflows/ci.yml)
[![Wydanie](https://img.shields.io/github/v/release/pi0trdotsys/pioogle-discover?include_prereleases)](https://github.com/pi0trdotsys/pioogle-discover/releases)
![Android 8+](https://img.shields.io/badge/Android-8%2B-3DDC84?logo=android&logoColor=white)
[![Licencja](https://img.shields.io/github/license/pi0trdotsys/pioogle-discover)](LICENSE)
[![OpenSSF Scorecard](https://img.shields.io/ossf-scorecard/github.com/pi0trdotsys/pioogle-discover)](https://scorecard.dev/viewer/?uri=github.com/pi0trdotsys/pioogle-discover)

[**Pobierz**](https://github.com/pi0trdotsys/pioogle-discover/releases) · [Historia zmian](CHANGELOG.md) · [Zgłoś problem](https://github.com/pi0trdotsys/pioogle-discover/issues)

</div>

Pioogle Discover to wiadomości w stylu Google Discover, ale bez konta, artykułów sponsorowanych i śledzenia. W [Lawnchair](https://github.com/LawnchairLauncher/lawnchair), aplikacji zastępującej ekran główny, otwierasz je przesunięciem w prawo; wszędzie indziej możesz użyć widżetu. Artykuły pochodzą z około 80 polskich i angielskich serwisów, głównie o technologii, oraz z kanałów RSS, które dodasz. Układa je telefon, więc to, co czytasz, zostaje u Ciebie. Aplikacja jest po polsku i po angielsku.

## Zrzuty ekranu

| ![Panel z artykułami: karty ze zdjęciem, źródłem, tytułem i powodem, dla którego je widzisz](docs/screenshots/pl/android-01-panel.png) | ![Panel przewinięty w dół: kolejne artykuły, jedna karta na temat](docs/screenshots/pl/android-02-panel-scrolled.png) | ![Źródła z przełącznikami i wagami](docs/screenshots/pl/android-04-sources.png) | ![Ustawienia: aktualizacje aplikacji, język artykułów i tematy](docs/screenshots/pl/android-03-settings.png) |
|:---:|:---:|:---:|:---:|
| Panel z artykułami | Jedna karta na temat | Źródła | Ustawienia |

<details>
<summary>Więcej ekranów</summary>

| ![Ustawienia: motyw, widżet i częstotliwość odświeżania](docs/screenshots/pl/android-06-appearance.png) | ![Widżet w dwóch rozmiarach ze świątecznym tłem: data, godzina odświeżenia i karty do przewijania](docs/screenshots/pl/android-05-widget.png) | ![Makieta: panel wysuwany z lewej krawędzi ekranu głównego](docs/screenshots/pl/07-overlay-dragging.png) |
|:---:|:---:|:---:|
| Ustawienia motywu i widżetu | Widżet w Wigilię | Wysuwanie panelu (makieta) |

</details>

*Zrzuty z Pixela 8 Pro z grudnia 2026, z przykładowymi artykułami. „Wysuwanie panelu” pochodzi z webowej makiety z [`apps/web`](apps/web), w której karty wyglądają trochę inaczej.*

## Funkcje

- **Panel obok ekranu głównego.** Przesuń w prawo, żeby go otworzyć, i w lewo, żeby zamknąć. Pociągnij w dół, żeby odświeżyć; kolejne artykuły wczytują się przy przewijaniu.
- **Kolejność ustalana na telefonie.** Najpierw idą świeże artykuły, a te, które otwierasz, podnoszą swój temat i serwis. Możesz to wyłączyć albo kazać aplikacji zapomnieć, czego się nauczyła.
- **Karty mówią, dlaczego je widzisz.** Na przykład „Świeże”, „Lubisz: Nauka” albo „Opisuje 3 źródeł”.
- **Jedna historia, jedna karta.** Gdy kilka serwisów pisze o tym samym, dostajesz jedną kartę z dopiskiem „Także w: …” zamiast pięciu podobnych.
- **Nowe od ostatniej wizyty.** Panel liczy takie artykuły i je oznacza.
- **Ty decydujesz, co tu jest.** Wybierz język, serwisy i dowolne z dziesięciu tematów, ustaw, żeby serwis liczył się dwa razy mocniej albo o połowę słabiej, wycisz słowa i ukryj to, co już przeczytane.
- **Własne kanały RSS.** Telefon pobiera je bezpośrednio, a plik OPML przenosi je na inne urządzenie.
- **Widżet na ekran główny do każdego launchera.** Karty do przewijania, przycisk odświeżania i tło, które zmienia się w święta. Bez internetu pokazuje ostatnie artykuły, jakie ma.
- **Ustawienia w pliku.** Wyeksportuj je do JSON i zaimportuj na innym telefonie.
- **Aktualizacje z wnętrza aplikacji.** Z pełną listą zmian, także z pominiętych wersji.

## Jak zacząć

### Instalacja

1. Na telefonie z Androidem 8 lub nowszym pobierz plik APK najnowszej wersji ze [strony wydań](https://github.com/pi0trdotsys/pioogle-discover/releases) i go otwórz. Za pierwszym razem Android poprosi o zgodę na instalację.
2. Otwórz Pioogle Discover. Zobaczysz ustawienia: wybierz język artykułów, tematy i serwisy.
3. W części **Otwieranie artykułów** dotknij **Zezwól**. Bez tego Android blokuje linki otwierane z panelu.
4. Dodaj widżet Pioogle Discover do ekranu głównego albo podłącz panel do Lawnchair.

### Podłączenie panelu do Lawnchair

Lawnchair przyjmuje wiadomości tylko od aplikacji z własnej listy. Pioogle na niej nie ma, więc to sprawdzanie trzeba wyłączyć:

1. W szufladzie aplikacji wpisz w wyszukiwarce `/lawnchairdebug`. W ustawieniach Lawnchair pojawi się ikona klucza; ponowne wpisanie ją ukrywa.
2. Dotknij klucza i włącz ignorowanie białej listy feedu (feed whitelist).
3. W ustawieniach Lawnchair otwórz **Ekran główny**, włącz feed i wybierz Pioogle Discover.
4. Przesuń palcem w prawo od lewej krawędzi ekranu głównego.

Te same kroki są na dole ustawień aplikacji. Pochodzą z kodu Lawnchair 15; więcej w [docs/ANDROID.md](docs/ANDROID.md).

### Aktualizacja

Mniej więcej co 12 godzin, także w tle, i po otwarciu ustawień aplikacja pyta GitHuba o nowe wersje. O każdej wysyła jedno powiadomienie z listą zmian: **Zaktualizuj** zaczyna pobieranie, a dotknięcie powiadomienia tylko otwiera listę. **Aktualizacje aplikacji** w ustawieniach pokazują wszystko, co się zmieniło od wersji, którą masz, i przycisk **Pobierz i zainstaluj**. Android prosi o potwierdzenie instalacji; ustawienia zostają. Możesz pominąć wersję albo wyłączyć sprawdzanie razem z powiadomieniami.

Wersje starsze niż 0.17.0 mają inny podpis, więc Android nie zainstaluje na nich nowszych. Wyeksportuj ustawienia, odinstaluj starą wersję i zainstaluj nową. Trzeba to zrobić tylko raz.

### Budowanie ze źródeł

Potrzebne są JDK 17, Android SDK (platforma 34) i Gradle 9.4; w repozytorium nie ma Gradle wrappera.

```bash
git clone https://github.com/pi0trdotsys/pioogle-discover.git
cd pioogle-discover/android
gradle :app:assembleDebug
```

Plik APK powstaje w `android/app/build/outputs/apk/debug/`. Aplikacja korzysta z serwera tego projektu. Żeby użyć własnego, zajrzyj do [workers/api](workers/api/README.md) i dodaj `-PpioogleApi=https://twoj-worker.workers.dev`.

## Jak to działa

Panel nie jest ani osobną aplikacją, ani widżetem. Lawnchair łączy się z usługą wewnątrz Pioogle i rysuje jej okno po lewej stronie ekranu głównego; Google Discover działa tak samo. **Nie każdy launcher to potrafi** i żadna aplikacja tego nie wymusi. Na przykład Pixel Launcher przyjmuje tylko wiadomości Google. W takich launcherach użyj widżetu.

1. Co 15 minut serwer czyta część kanałów RSS, a wszystkie w około godzinę. Tytuły, krótkie streszczenia i linki trzyma 7 dni; całych artykułów nie zapisuje nigdy.
2. Aplikacja pobiera listę dla wybranego języka i serwisów i dodaje Twoje kanały RSS.
3. Telefon usuwa wyciszone słowa i niechciane tematy, łączy artykuły o tej samej historii i układa resztę. Artykuł traci połowę punktów co 12 godzin, a to, czego aplikacja się o Tobie nauczyła, słabnie o połowę co 30 dni.

Więcej: [architektura](docs/ARCHITEKTURA.md), [aplikacja na Androida](docs/ANDROID.md) i [serwer](workers/api/README.md) (po angielsku).

## Prywatność

- Bez konta, bez reklam i bez analityki.
- Zainteresowania, wyciszone słowa i lista przeczytanych artykułów zostają na telefonie. Może je objąć kopia zapasowa Androida.
- Aplikacja mówi swojemu serwerowi, jaki język wybierasz i, jeśli część serwisów jest wyłączona, które zostały. Nie wysyła tematów, wyciszonych słów ani tego, co otwierasz.
- Obrazy i własne kanały RSS pobiera prosto z ich stron, a nowe wersje z GitHuba. Pyta o nie także w tle, dopóki nie wyłączysz **Sprawdzaj automatycznie i powiadamiaj**. Jak każda strona, one i serwer widzą Twój adres IP.
- Po awarii ustawienia pokazują raport, który możesz skopiować lub udostępnić. Nic nie wysyła się samo.

## Technologie

- **Aplikacja:** Kotlin; Jetpack Compose z Material 3 w ustawieniach, Glance w widżecie, WorkManager do pracy w tle, AIDL do połączenia z launcherem.
- **Rdzeń:** TypeScript bez zależności: czytanie RSS i Atom, łączenie duplikatów, profil i ranking. Aplikacja ma te same reguły zapisane w Kotlinie.
- **Serwer:** Cloudflare Workers z harmonogramem (cron) i bazą D1.
- **Makieta:** TypeScript, React, TanStack Start, Tailwind CSS.

## Dla deweloperów

```bash
npm ci && npm test --workspaces --if-present                    # rdzeń i serwer, Node.js 22.18 lub nowszy
cd apps/web && bun install --frozen-lockfile && bun run dev     # makieta w przeglądarce, wymaga Buna
cd android && gradle :app:testDebugUnitTest :app:assembleDebug  # aplikacja
```

CI sprawdza też typy, buduje makietę i uruchamia wydaniową wersję aplikacji na emulatorze ([`scripts/android-smoke.sh`](scripts/android-smoke.sh)). W makiecie język zmienisz w ustawieniach albo przez `?lang=pl` i `?lang=en` w adresie.

| Ścieżka | Co tam jest |
|---|---|
| `android/` | Aplikacja: panel, widżet, ustawienia i aktualizacje |
| `packages/core/` | `@pioogle/core`, używany przez serwer i makietę |
| `workers/api/` | Serwer: pobiera kanały i odpowiada aplikacji |
| `apps/web/` | Webowa makieta po polsku i angielsku |
| `docs/` | [Architektura](docs/ARCHITEKTURA.md), [Android](docs/ANDROID.md), [wdrożenie](docs/WDROZENIE.md), [wydania](docs/RELEASE.md) i zrzuty ekranu |

## Status projektu

Projekt aktywny, w fazie beta: wszystkie dotychczasowe wersje są oznaczone jako wstępne. Znane ograniczenia:

- Panel potrzebuje launchera z miejscem na wiadomości. Powstał dla Lawnchair i wymaga opisanego wyżej ustawienia. W planach jest prośba do Lawnchair o dodanie Pioogle do listy.
- Ustawienia i aktualizacje sprawdzono na telefonie Pixel, a CI uruchamia każdą wersję na emulatorze. Nie ma jeszcze zapisu z pełnego testu panelu w Lawnchair na telefonie.
- Gdy **Język artykułów** to **Wszystkie**, wyłączenie choćby jednego serwisu ukrywa około 30 innych, bo serwer czyta tylko pierwszych 50 serwisów z otrzymanej listy. Pomaga wybranie jednego języka.

## Licencja

[MIT](LICENSE).

Nazwa jest grą słów z nazwą znanego produktu. Projekt nie jest związany z Google. Do użytku własnego to w porządku, ale przed publikacją w sklepie z aplikacjami nazwę trzeba zmienić.
