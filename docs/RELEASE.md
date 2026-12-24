# Wydania Androida (podpisany APK)

Wydanie buduje workflow `.github/workflows/release.yml` po wypchnięciu tagu `v*`. Plik jest podpisany **stałym kluczem**, więc
kolejne wersje aktualizują się na wierzch bez odinstalowywania. (APK z debugowym kluczem, wydawane wcześniej, mają inny podpis:
przejście na wersję podpisaną kluczem wydania wymaga **jednorazowego odinstalowania** starej instalacji.)

## Jednorazowa konfiguracja

1. Wygeneruj klucz (lokalnie, **nie** do repo; zrób kopię zapasową – bez niego nie wydasz aktualizacji tej samej aplikacji):

   ```powershell
   keytool -genkeypair -keystore pioogle-release.jks -alias pioogle -keyalg RSA -keysize 4096 -validity 10000
   ```

2. Zamień go na tekst i dodaj w GitHub → Settings → Secrets and variables → Actions cztery sekrety:

   ```powershell
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("pioogle-release.jks")) | Set-Clipboard
   ```

   | Sekret | Wartość |
   |---|---|
   | `ANDROID_KEYSTORE_BASE64` | zawartość schowka z powyższego polecenia |
   | `ANDROID_KEYSTORE_PASSWORD` | hasło keystore |
   | `ANDROID_KEY_ALIAS` | `pioogle` |
   | `ANDROID_KEY_PASSWORD` | hasło klucza |

## Wydanie

1. Podbij `versionName` i `versionCode` w `android/app/build.gradle.kts`.
2. Opisz zmiany w `CHANGELOG.md`, w sekcji `## X.Y.Z` (sam numer, bez `v` i `-beta`), zwykłym językiem i w punktach.
   Ten opis trafia do wydania, a aplikacja pokazuje go przed aktualizacją. Bez niego workflow przerwie wydanie.
3. Po scaleniu do `main` wypchnij tag:

```powershell
git tag v0.17.0-beta
git push origin v0.17.0-beta
```

Workflow uruchomi testy jednostkowe, zbuduje `assembleRelease` (R8: minifikacja i shrink zasobów), porówna podpis z poprzednim
wydaniem i utworzy wydanie z APK. Tagi z `beta`, `alpha` lub `rc` dostają status pre-release.

## Weryfikacja wydania

Każde wydanie ma poświadczenie pochodzenia buildu (kto, z którego commita i workflow zbudował APK) oraz obok APK plik SBOM
w formacie CycloneDX (`pioogle-discover-<tag>.sbom.cdx.json`, zależności z plików lock, bez zależności Gradle). Pobierz APK i sprawdź:

```powershell
gh attestation verify pioogle-discover-v0.19.0-beta.apk --repo pi0trdotsys/pioogle-discover
```

Wydania po 0.20.0 mają to samo poświadczenie także jako plik `pioogle-discover-<tag>.intoto.jsonl`. Sprawdzenie z pliku, bez pytania
GitHuba o poświadczenie:

```powershell
gh attestation verify pioogle-discover-<tag>.apk --bundle pioogle-discover-<tag>.intoto.jsonl --repo pi0trdotsys/pioogle-discover
```

Podpisywanie się nie zmieniło. Pierwszy krok workflow sprawdza, czy wszystkie cztery sekrety są ustawione, i wymienia brakujące.
Workflow startuje tylko z tagu `v*` (nie ma uruchomienia ręcznego), więc nie da się go wypróbować bez publikacji.

## Build lokalny

```powershell
$env:PIOOGLE_KEYSTORE="C:\ścieżka\pioogle-release.jks"; $env:PIOOGLE_KEYSTORE_PASSWORD="..."
$env:PIOOGLE_KEY_ALIAS="pioogle"; $env:PIOOGLE_KEY_PASSWORD="..."
cd android; gradle :app:assembleRelease
```

Bez tych zmiennych `assembleRelease` daje **niepodpisany** APK (celowo – nie podpisujemy wydań kluczem debug).

## Aktualizacje z poziomu aplikacji

Aplikacja sama sprawdza wydania (`api.github.com/repos/pi0trdotsys/pioogle-discover/releases`, także pre-release) co ok. 12 h
(WorkManager) i przy otwarciu ustawień. Gdy tag jest nowszy od zainstalowanej wersji, pokazuje powiadomienie (raz na wersję)
i kartę „Aktualizacje aplikacji” z przyciskiem „Pobierz i zainstaluj” oraz pełną listą zmian ze wszystkich nowszych wersji,
także pominiętych. Powiadomienie ma tę samą listę (do 1000 znaków, resztę liczy „i jeszcze N zmian”) i przycisk „Zaktualizuj”, który
otwiera kartę i od razu zaczyna pobieranie. Nie ma go, gdy ustawienia są na ekranie, a od 22 do 8 przychodzi bez dźwięku.

- **Wydanie musi mieć plik `.apk`** z adresu `https://github.com/<repo>/releases/download/...` – inne adresy aplikacja odrzuca.
  Workflow `release.yml` robi to sam.
- **Wersja = tag.** Porównywane są liczby `MAJOR.MINOR.PATCH` z tagu (`v0.18.0-beta` → `0.18.0`) z `versionName` w `build.gradle.kts`,
  więc przed tagiem podbij `versionName` (i `versionCode`). Przyrostki `-beta`/`-rc` są ignorowane.
- **Bezpieczeństwo:** plik jest sprawdzany po rozmiarze i SHA-256 (gdy GitHub go podaje), a Android i tak zainstaluje go tylko
  przy takim samym podpisie jak obecna aplikacja. Pierwsza wersja podpisana kluczem wydania (0.17.0-beta) może aktualizować się
  tylko do wersji podpisanych tym samym kluczem; starsze buildy debug trzeba odinstalować ręcznie.
- **Uprawnienia:** „Instaluj nieznane aplikacje” dla Pioogle (aplikacja otwiera ten ekran sama) i powiadomienia (Android 13+; aplikacja
  wyjaśnia, po co, i pyta raz, przy drugim otwarciu, a potem zostaje przycisk w tej karcie).
- Wyłączenie: przełącznik „Sprawdzaj automatycznie i powiadamiaj” w ustawieniach; ręczne sprawdzanie zostaje.

## Kontrole przed publikacją

- **Smoke test wydania** (`scripts/android-smoke.sh`): instaluje APK na emulatorze (w CI) albo podłączonym telefonie, uruchamia
  aplikację i sprawdza, że proces żyje, nie ma crasha ani błędów WorkManagera. Wersje release (R8) potrafią się zepsuć,
  gdy debug działa – tak było w 0.17.0 i 0.18.0. Lokalnie: `ANDROID_SERIAL=<id> bash scripts/android-smoke.sh app-release.apk`.
  W `ci.yml` leci na każdym pushu i PR, w `release.yml` jest bramką przed `gh release create`.
- **Strażnik R8** w `release.yml` sprawdza `usage.txt`, czy R8 nie usunął konstruktorów klas tworzonych refleksyjnie.
- **Mapa R8** (`mapping-<tag>.txt`) jest dołączana do wydania, żeby odczytać zaciemnione stack trace'y z raportów awarii
  (`retrace`). Raport awarii zapisuje się lokalnie i pokazuje w ustawieniach; nic nie jest wysyłane automatycznie.

## Wdrożenie API po zmianach z 0.19.0

Migracja `0009_topic_version.sql` dodaje kolumnę `topic_v`; cron przeklasyfikowuje stare artykuły partiami (150 na uruchomienie).
Kolejność: migracja, potem deploy workera (`npm run db:migrate:remote`, potem `npx wrangler deploy` w `workers/api`).

## Tytuły PR i konwencja commitów

Tytuł pull requesta musi mieć postać Conventional Commits (`feat:`, `fix:`, `perf:`, `docs:`, `ci:`, `chore:`, `refactor:`, `test:`;
`!` po typie oznacza zmianę niezgodną wstecz), bo przy squash merge staje się komunikatem commita. Sprawdza to workflow
`.github/workflows/pr-title.yml`. Wydania nadal tagujesz ręcznie (patrz wyżej): `vX.Y.Z-beta` bez licznika, `versionName` w
`android/app/build.gradle.kts` i `versionCode` podbijasz sam. Automatyczne wydania (release-please) są tu celowo wyłączone,
bo nie odtworzą formatu tagów, na którym opiera się podpisany `release.yml` i aktualizacje w aplikacji.
