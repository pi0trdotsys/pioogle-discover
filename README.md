# Pioogle Discover

[![OpenSSF Scorecard](https://img.shields.io/ossf-scorecard/github.com/pi0trdotsys/pioogle-discover)](https://scorecard.dev/viewer/?uri=github.com/pi0trdotsys/pioogle-discover)

**English** · [Polski](README.pl.md)

A better take on the Google Discover feed: swipe right from the edge of your Android home screen and read news
ranked **on your device**, with no account and no tracking. Built primarily for the
[Lawnchair](https://github.com/LawnchairLauncher/lawnchair) launcher.

> **Status: design mockup + core logic.** The web mockup and the TypeScript core work and are tested.
> The Android overlay/widget builds but is untested on a device; the edge API is not deployed (see [Roadmap](#roadmap)). Nothing here
> has been run on a real Android device yet.

## Screenshots

All screenshots are taken from the running mockup (`apps/web`), 390×844. Language is switchable in *Settings*
or with `?lang=en` / `?lang=pl`.

| Feed | Why am I seeing this? | Overlay (dragging) | Overlay (open) |
|---|---|---|---|
| <img src="docs/screenshots/en/03-feed.png" width="200"> | <img src="docs/screenshots/en/05-why-sheet.png" width="200"> | <img src="docs/screenshots/en/07-overlay-dragging.png" width="200"> | <img src="docs/screenshots/en/08-overlay-open.png" width="200"> |

| Onboarding | Widgets | Sources | Settings |
|---|---|---|---|
| <img src="docs/screenshots/en/01-onboarding.png" width="200"> | <img src="docs/screenshots/en/09-widgets.png" width="200"> | <img src="docs/screenshots/en/10-sources.png" width="200"> | <img src="docs/screenshots/en/11-settings.png" width="200"> |

More: [all English screenshots](docs/screenshots/en) · [wszystkie zrzuty po polsku](docs/screenshots/pl).

## Why it is better than Discover

1. **Local profile.** Your interests are computed on the device. No account, no history sent anywhere.
2. **"Why am I seeing this?"** on every card, straight from the ranking reasons.
3. **Story clustering.** One card plus "Also covered by: X, Y" instead of five duplicates.
4. **Control.** Mute keywords, hide sources, weight sources, bring your own RSS or import OPML.
5. **No sponsored content.**

## Repository layout

```
apps/web/          Web mockup (TanStack Start + React + Tailwind), PL/EN, mock data
packages/core/     @pioogle/core – RSS/Atom parsing, dedupe, profile, ranking (TypeScript, no deps)
workers/api/       Edge API (Cloudflare Workers + cron + D1)
android/           Glance widget + Lawnchair overlay service          [builds, untested on a device]
docs/              Architecture, deployment, screenshots
```

## Quick start

```bash
# core logic (Node >= 22.18 runs the TypeScript directly)
cd packages/core && npm test

# web mockup
cd apps/web && npm install --legacy-peer-deps && npm run dev
```

## How "swipe right on the home screen" works

The feed is not an app or a widget. Launchers such as Lawnchair bind to a service over AIDL (the same protocol
Google's Discover uses) and draw its window on the left-most page. Pioogle ships such a service.
**Not every launcher supports this**, and no app can force it. Where it is unsupported, Pioogle falls back to a
home-screen widget, a Quick Settings tile and the installable web app.
Details and caveats: [docs/ARCHITEKTURA.md](docs/ARCHITEKTURA.md) (Polish).

## Roadmap

| Stage | Scope | Status |
|---|---|---|
| 0 | `@pioogle/core` + tests | done |
| 1 | Web mockup, PL/EN, screenshots | done |
| 2 | Edge API (Workers + cron + D1) | done, verified locally, not deployed |
| 3 | Mockup uses the real `@pioogle/core` | done (tests, typecheck, build pass) |
| 4 | Android widget (Glance) + overlay service | APK builds; needs a device with Lawnchair to verify, see [docs/ANDROID.md](docs/ANDROID.md) |

## Name and trademarks

"Pioogle Discover" is a play on a well-known product name. Fine for personal use; rename before publishing
to an app store.

## License

MIT - see [LICENSE](LICENSE).
