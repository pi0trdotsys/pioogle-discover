# Android: widżet i feed pod Lawnchair

Kod: [`android/`](../android). Pakiet `dev.pioogle.discover`, minSdk 26, AGP 9.2 + Kotlin (Compose compiler plugin 2.2.20), Glance 1.1.1.

## Co jest

| Element | Plik |
|---|---|
| Widżet 4×2 (Glance): karty do przewijania, od 4 do 12, domyślnie 8 | `widget/NewsWidget.kt`, `widget/WidgetRefreshWorker.kt` |
| Usługa feedu (`ILauncherOverlay`) | `overlay/OverlayService.kt` |
| Kontrakt AIDL, zweryfikowany z kodem Lawnchair (`16-dev`) | `aidl/com/google/android/libraries/launcherclient/` |
| Dane i filtry (tematy, język, źródła, własne RSS) | `data/FeedRepository.kt`, `data/Prefs.kt`, `data/Rss.kt` |
| Profil i ranking na urządzeniu, łączenie duplikatów | `data/Profile.kt`, `data/Dedupe.kt` |
| Ekran ustawień (Compose) | `ui/SettingsScreen.kt`, `MainActivity.kt` |
| Aktualizacje z wydań na GitHubie | `update/`, opis w [RELEASE.md](RELEASE.md) |
| Raport awarii | `crash/CrashReporter.kt`, `ui/CrashSection.kt` |

**Co sprawdzono:** CI uruchamia wydaniową wersję na emulatorze (`scripts/android-smoke.sh`), a ustawienia i aktualizację z 0.19.0 do 0.20.0 sprawdzono na telefonie Pixel. Nie ma jeszcze zapisu z testu panelu w Lawnchair na telefonie.

## Kontrakt Lawnchair (sprawdzony w źródłach)

- Launcher binduje usługę z akcją `com.android.launcher3.WINDOW_OVERLAY` i danymi `app://<pakiet launchera>:<uid>?v=7&cv=9`.
- Metadane `service.api.version` w manifeście usługi.
- Kolejność metod w AIDL = numery transakcji Binder, więc **nie wolno jej zmieniać**.
- Po `windowAttached` usługa dodaje własne okno (`WindowManager.addView`) z przekazanymi `LayoutParams` (token launchera), a `onScroll(progress)` przesuwa je. To jest część, którą trzeba sprawdzić na telefonie z Lawnchair.

## Pułapka: biała lista dostawców feedu

Lawnchair (`FeedBridge`) akceptuje jako feed tylko aplikacje z listy podpisów (Google, neofeed, homefeeder, itd.) **albo** gdy włączona jest opcja `pref_ignoreFeedWhitelist` z menu Debug (w buildach debug Lawnchaira ograniczenie nie działa). Pioogle nie jest na liście, więc:

1. Zainstaluj APK Pioogle.
2. Odblokuj menu Debug w Lawnchair: otwórz szufladę aplikacji, w polu wyszukiwania wpisz `/lawnchairdebug` (powtórzenie wyłącza menu). W ustawieniach Lawnchair pojawi się ikona klucza w górnym pasku.
3. W menu Debug włącz opcję ignorowania białej listy feedu (`ignoreFeedWhitelist`).
4. Ustawienia Lawnchair → Ekran główny → włącz feed i wybierz dostawcę: Pioogle Discover.
5. Przesuń palcem w prawo od lewej krawędzi ekranu głównego.

Sprawdzone w źródłach Lawnchair `v15.0.0-beta3.0` (`AllAppsSearchInput.kt`, `DebugMenuPreferences.kt`, `HomeScreenPreferences.kt`, `FeedBridge.kt`), nie na telefonie. Lista dostawców pochodzi z `queryIntentServices` z danymi `app://…`, dlatego filtr usługi musi deklarować `<data android:scheme="app" />`.

Docelowo: wysłać do Lawnchair PR dodający podpis Pioogle do białej listy.

## Budowanie

Wymaga JDK 17, Android SDK 34 (`local.properties` z `sdk.dir`) i Gradle 9.4. W repozytorium nie ma wrappera, więc w folderze `android/` uruchom `gradle :app:assembleDebug`. Adres API: `-PpioogleApi=https://twoj-worker.workers.dev` (domyślnie wdrożony Worker `https://pioogle-api.pioogle.workers.dev`; lokalnie `http://10.0.2.2:8787`, czyli `wrangler dev` widziany z emulatora).

Uwaga dla Windows: `aidl.exe` zawodzi przy bardzo długich ścieżkach (limit MAX_PATH), więc buduj z krótkiej ścieżki (np. `C:\src\pioogle`).

## Do zrobienia (wymaga telefonu z Lawnchair)

- Sprawdzić `windowAttached`/`windowAttached2` i animację przesuwu na prawdziwym launcherze i zapisać wynik tutaj.
- Wartości `overlayStatusChanged` (użyto 1) potwierdzić w `LauncherClient`.
