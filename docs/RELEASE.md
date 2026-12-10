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

```powershell
git tag v0.17.0-beta
git push origin v0.17.0-beta
```

Workflow uruchomi testy jednostkowe, zbuduje `assembleRelease` (R8: minifikacja i shrink zasobów), zweryfikuje podpis i utworzy
wydanie z APK. Tagi z `beta`, `alpha` lub `rc` dostają status pre-release.

## Build lokalny

```powershell
$env:PIOOGLE_KEYSTORE="C:\ścieżka\pioogle-release.jks"; $env:PIOOGLE_KEYSTORE_PASSWORD="..."
$env:PIOOGLE_KEY_ALIAS="pioogle"; $env:PIOOGLE_KEY_PASSWORD="..."
cd android; gradle :app:assembleRelease
```

Bez tych zmiennych `assembleRelease` daje **niepodpisany** APK (celowo – nie podpisujemy wydań kluczem debug).
