# Pioogle Discover

[English](README.md) · **Polski**

Lepsza wersja feedu Google Discover: przesuń w prawo od krawędzi ekranu głównego Androida i czytaj newsy
uszeregowane **na Twoim urządzeniu**, bez konta i bez śledzenia. Zrobione głównie pod launcher
[Lawnchair](https://github.com/LawnchairLauncher/lawnchair).

> **Status: makieta + logika rdzenia.** Makieta webowa i rdzeń w TypeScript działają i są przetestowane.
> Overlay i widżet na Androida budują się, ale nie były testowane na telefonie; edge API nie jest wdrożone (zob. [Plan](#plan)). Nic nie było jeszcze
> uruchamiane na prawdziwym telefonie.

## Zrzuty ekranu

Wszystkie zrzuty pochodzą z działającej makiety (`apps/web`), 390×844. Język przełączysz w *Ustawieniach*
albo parametrem `?lang=pl` / `?lang=en`.

| Feed | Dlaczego widzę ten wpis? | Nakładka (przeciąganie) | Nakładka (otwarta) |
|---|---|---|---|
| <img src="docs/screenshots/pl/03-feed.png" width="200"> | <img src="docs/screenshots/pl/05-why-sheet.png" width="200"> | <img src="docs/screenshots/pl/07-overlay-dragging.png" width="200"> | <img src="docs/screenshots/pl/08-overlay-open.png" width="200"> |

| Onboarding | Widżety | Źródła | Ustawienia |
|---|---|---|---|
| <img src="docs/screenshots/pl/01-onboarding.png" width="200"> | <img src="docs/screenshots/pl/09-widgets.png" width="200"> | <img src="docs/screenshots/pl/10-sources.png" width="200"> | <img src="docs/screenshots/pl/11-settings.png" width="200"> |

Więcej: [wszystkie zrzuty po polsku](docs/screenshots/pl) · [all English screenshots](docs/screenshots/en).

## Czym jest lepsze od Discover

1. **Lokalny profil.** Zainteresowania liczymy na urządzeniu. Bez konta, bez wysyłania historii.
2. **„Dlaczego widzę ten wpis?”** na każdej karcie, wprost z powodów rankingu.
3. **Klastrowanie tematów.** Jedna karta i „Opisuje też: X, Y” zamiast pięciu duplikatów.
4. **Kontrola.** Wyciszanie słów, ukrywanie i ważenie źródeł, własny RSS i import OPML.
5. **Zero treści sponsorowanych.**

## Struktura repozytorium

```
apps/web/          Makieta webowa (TanStack Start + React + Tailwind), PL/EN, dane przykładowe
packages/core/     @pioogle/core – parsowanie RSS/Atom, deduplikacja, profil, ranking (TypeScript, bez zależności)
workers/api/       Edge API (Cloudflare Workers + cron + D1)
android/           Widżet Glance + usługa overlay dla Lawnchair         [buduje się, bez testu na telefonie]
docs/              Architektura, wdrożenie, zrzuty ekranu
```

## Szybki start

```bash
# logika rdzenia (Node >= 22.18 uruchamia TypeScript bezpośrednio)
cd packages/core && npm test

# makieta webowa
cd apps/web && npm install --legacy-peer-deps && npm run dev
```

## Jak działa „przesuń w prawo na ekranie głównym”

Feed to nie aplikacja ani widżet. Launchery takie jak Lawnchair łączą się z usługą przez AIDL (ten sam protokół,
którego używa Discover od Google) i rysują jej okno na skrajnej lewej stronie. Pioogle dostarcza taką usługę.
**Nie każdy launcher to wspiera** i żadna aplikacja tego nie wymusi. Tam, gdzie nie działa, Pioogle ma
widżet na ekran główny, kafelek szybkich ustawień i instalowalną aplikację webową.
Szczegóły i zastrzeżenia: [docs/ARCHITEKTURA.md](docs/ARCHITEKTURA.md).

## Plan

| Etap | Zakres | Status |
|---|---|---|
| 0 | `@pioogle/core` + testy | gotowe |
| 1 | Makieta webowa, PL/EN, zrzuty ekranu | gotowe |
| 2 | Edge API (Workers + cron + D1) | gotowe, sprawdzone lokalnie, niewdrożone |
| 3 | Makieta na prawdziwym `@pioogle/core` | gotowe (testy, typecheck i build przechodzą) |
| 4 | Widżet Android (Glance) + usługa overlay | APK się buduje; wymaga telefonu z Lawnchair, zob. [docs/ANDROID.md](docs/ANDROID.md) |

## Nazwa i znaki towarowe

„Pioogle Discover” to gra słów na znaną nazwę produktu. Do użytku własnego w porządku; przed publikacją
w sklepie z aplikacjami zmień nazwę.

## Licencja

MIT - zobacz [LICENSE](LICENSE).
