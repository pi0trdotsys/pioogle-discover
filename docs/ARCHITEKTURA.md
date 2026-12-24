# Pioogle Discover – architektura

> Lepsza wersja Google Discover: feed z przesunięcia w prawo na ekranie głównym, bez śledzenia,
> z wyjaśnieniem „dlaczego to widzę”, deduplikacją tematów i pełną kontrolą nad źródłami.

To projekt z początku prac, więc część rozwiązań powstała inaczej albo jeszcze nie powstała. Co działa dziś, opisują
[README](../README.pl.md) i [ANDROID.md](ANDROID.md), a stan etapów jest w rozdziale 5.

## 1. Najważniejsze ustalenie: jak działa „przesuń w prawo” na launcherze

Feed po przesunięciu w prawo to **nie jest aplikacja ani widżet**. To usługa (`Service`) bindowana przez
launcher po AIDL – ten sam protokół, którego używa aplikacja Google (Discover). Launcher rysuje własny
ekran, a nasz proces wstawia swój widok (okno) i dostaje zdarzenia przesuwania.

Konsekwencje:

| Wymaganie | Rozwiązanie |
|---|---|
| Feed na lewym skraju w Lawnchair | Aplikacja Android z usługą overlay (`ILauncherOverlay`), wybierana w ustawieniach Lawnchair jako dostawca feedu |
| „Każda nakładka” | **Nie da się zagwarantować 1:1.** Protokół overlay obsługują Lawnchair, część forków AOSP/Launcher3, Pixel Launcher (tylko Google, weryfikacja podpisu). Nova, Niagara, One UI Home i in. – nie. Dla pozostałych: **fallback** (patrz 1.2) |
| Szybkie otwarcie | Zimny start WebView jest wolny → feed renderujemy natywnie (Compose) albo trzymamy rozgrzany WebView w usłudze |

### 1.1 Kontrakt overlay

Założenia sprzed implementacji. Wersja sprawdzona w źródłach Lawnchair jest w [ANDROID.md](ANDROID.md).

- Launcher binduje usługę z intentem o akcji `com.android.launcher3.WINDOW_OVERLAY` oraz danymi `app://<pakiet-launchera>:<uid>`.
- Usługa zwraca `ILauncherOverlay.Stub` z metodami m.in.: `startScroll()`, `onScroll(float progress)`, `endScroll()`, `windowAttached(LayoutParams, ILauncherOverlayCallback, int flags)`, `windowDetached(boolean)`, `closeOverlay(int)`, `onPause()`, `onResume()`.
- Zwrotnie wołamy `ILauncherOverlayCallback.overlayScrollChanged(float)` i `overlayStatusChanged(int)`.
- Lawnchair pozwala wybrać dostawcę feedu w ustawieniach; część wersji wymaga, by dostawca był na liście dozwolonych lub wyłączenia weryfikacji podpisu – **sprawdzić w ustawieniach docelowej wersji**.
- AIDL nie jest publicznym, stabilnym API Androida. Może się zmienić; trzymamy go w jednym module (`overlay-protocol`) z testem na urządzeniu.

### 1.2 Strategia „działa wszędzie” (warstwy, od najlepszej)

1. **Overlay AIDL** – Lawnchair i kompatybilne. Pełne wrażenia: feed wysuwa się z krawędzi.
2. **Pioogle jako launcher-agnostic skrót** – kafelek Quick Settings + skrót na ekran główny + gest (przycisk w paskach nawigacji / `AccessibilityService` opcjonalnie, nie domyślnie).
3. **Widżet ekranu głównego** (rozdz. 3) – działa w KAŻDYM launcherze. To realny „feed wszędzie”.
4. **PWA** – pełna aplikacja z przeglądarki / do zainstalowania.

Uczciwie: warstwa 1 jest dla Lawnchair; „każda nakładka” w sensie przesunięcia w prawo jest niemożliwa tam, gdzie launcher nie ma haka overlay.

## 2. Komponenty

```
┌─────────────────────────── Android ────────────────────────────┐
│  overlay-service (Kotlin)   widget (Glance)   app (PWA/Compose) │
│        └──────────── współdzielą: @pioogle/core (TS) ──────────┘ │
└──────────────┬────────────────────────────────────────────────-─┘
               │ HTTPS (JSON, ETag)
        ┌──────▼──────────┐       ┌───────────────┐
        │ Edge API (CF    │──────▶│ RSS / Atom     │
        │ Workers + KV/D1)│       │ źródła        │
        └─────────────────┘       └───────────────┘
```

- **`core/` (gotowe)** – czysta logika w TypeScript bez zależności: parsowanie RSS/Atom, normalizacja URL,
  deduplikacja (Jaccard po tytułach), profil użytkownika z zanikiem 30 dni, ranking (świeżość × waga źródła ×
  powinowactwo × pokrycie) z dywersyfikacją i uzasadnieniem („Dlaczego widzę?”).
- **Edge API** – pobiera feedy co 10–15 min (cron), trzyma artykuły w D1, wystawia `GET /v1/feed`. Ranking
  może działać **na urządzeniu** (profil nigdy nie opuszcza telefonu) – to główna przewaga prywatności nad Google.
- **Klient** – przechowuje profil lokalnie (IndexedDB / DataStore), wysyła tylko listę źródeł.

### Różnice względem Google Discover (czemu „lepsze”)

1. Profil **lokalny**, brak konta i brak śledzenia.
2. „Dlaczego widzę ten wpis?” przy każdej karcie (pole `reasons`).
3. Klaster tematu: jedna karta + „Opisuje też: X, Y” zamiast pięciu duplikatów.
4. Wyciszanie słów kluczowych i ukrywanie źródeł jednym gestem.
5. Własne źródła RSS, import OPML.
6. Zero treści sponsorowanych.

## 3. Widżet „aesthetic”

Android App Widget (Jetpack Glance) w stylu Material You:

- Rozmiary: 2×2 (jedna historia + miniatura), 4×2 (trzy nagłówki), 4×4 (karuzela kart).
- Kolory dynamiczne z tapety (Android 12+), zaokrąglenie 28dp, półprzezroczyste „szkło”, duża typografia nagłówka.
- Odświeżanie: `WorkManager` co ≥15 min (limit systemu), dodatkowo przy odblokowaniu.
- Tapnięcie: otwiera artykuł; długie przytrzymanie karty: „Mniej takich”.
- Działa w Lawnchair i każdym innym launcherze.

## 4. Nazwa i tożsamość: Pioogle Discover

- Wordmark „Pioogle” w wielokolorowej palecie własnej (nie kopiujemy dokładnie logotypu ani kolorów Google),
  podtytuł „Discover”. Ikona: litera P z iskrą/kompasem.
- **Uwaga prawna:** nazwa jest grą słów na znak towarowy Google. Do użytku własnego OK; przed publikacją
  w Sklepie Play rozważ zmianę, bo „Discover” i podobieństwo do „Google” bywają powodem odrzucenia.

## 5. Plan etapów

| Etap | Zakres | Status |
|---|---|---|
| 0 | `core` (TS) + testy | gotowe |
| 1 | Makieta webowa wg `LOVABLE_PROMPT.md`, na prawdziwym `core` | gotowe |
| 2 | Edge API + cron + D1 | gotowe i wdrożone |
| 3 | Widżet Glance | gotowe, w jednym rozmiarze (4×2, można rozciągać) |
| 4 | Usługa overlay | gotowe; zostaje opisany test na telefonie z Lawnchair |
| 5 | Ustawienia, OPML, powiadomienia o aktualizacjach | gotowe |
| – | Kafelek szybkich ustawień, PWA z prawdziwymi wiadomościami | niezrobione |
