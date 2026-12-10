#!/usr/bin/env bash
# Smoke test wydania Androida: instaluje APK na podlaczonym urzadzeniu/emulatorze, uruchamia aplikacje i sprawdza, ze
# proces zyje, nie ma crasha i WorkManager nie zglasza bledow. Wylapuje to, czego nie widac w testach jednostkowych ani
# w buildzie debug – np. R8 usuwajacy konstruktory klas tworzonych refleksyjnie (crash przy starcie, widzet sie nie laduje).
#
# Uzycie: scripts/android-smoke.sh sciezka/do/app-release.apk
# Zmienne: ANDROID_SERIAL (wybor urzadzenia), ADB (sciezka do adb), SMOKE_WAIT (sekundy czekania, domyslnie 20).
set -uo pipefail

APK="${1:?Podaj sciezke do APK}"
PKG="dev.pioogle.discover"
ADB="${ADB:-adb}"
WAIT="${SMOKE_WAIT:-20}"

fail() {
  echo "SMOKE FAIL: $1"
  echo "--- logcat (crash) ---"; "$ADB" logcat -d -b crash 2>/dev/null | tail -60
  exit 1
}

"$ADB" install -r -g "$APK" >/dev/null 2>&1 || "$ADB" install -r "$APK" || fail "instalacja APK sie nie powiodla"
"$ADB" logcat -c >/dev/null 2>&1
"$ADB" shell am start -W -n "$PKG/.MainActivity" >/dev/null || fail "nie udalo sie uruchomic MainActivity"

# Dajemy czas na start dostawcow, inicjalizacje WorkManagera i pierwsze zadania w tle.
sleep "$WAIT"

pid="$("$ADB" shell pidof "$PKG" | tr -d '\r')"
[ -n "$pid" ] || fail "proces aplikacji nie dziala po ${WAIT}s (crash przy starcie?)"

if "$ADB" logcat -d -b crash 2>/dev/null | grep -q "Process: $PKG"; then
  fail "nieobsluzony wyjatek (FATAL EXCEPTION) w aplikacji"
fi

# Bledy WorkManagera w procesie aplikacji (np. 'no zero argument constructor', 'Failed to create an instance').
wm="$("$ADB" logcat -d --pid="$pid" 2>/dev/null | grep -E ' E (WM-|Room|AndroidRuntime)' | head -10)"
if [ -n "$wm" ]; then echo "$wm"; fail "WorkManager/Room zglasza bledy"; fi

# Harmonogram zadan w tle powinien istniec (baza WorkManagera sie utworzyla, a zadania zostaly zaplanowane).
if ! "$ADB" shell dumpsys jobscheduler 2>/dev/null | grep -q "$PKG/androidx.work.impl.background.systemjob.SystemJobService"; then
  echo "UWAGA: nie widac zadan WorkManagera w jobscheduler (moze byc normalne tuz po starcie)."
fi

echo "SMOKE OK: aplikacja dziala (pid $pid), bez crashy i bledow WorkManagera."
