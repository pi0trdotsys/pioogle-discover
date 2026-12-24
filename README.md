<div align="center">

<img src="docs/icon.svg" width="96" alt="">

# Pioogle Discover

**News feed for Android, one swipe from the home screen, that learns what you like and keeps it on your phone.**

🇬🇧 English · [🇵🇱 Polski](README.pl.md)

[![CI](https://github.com/pi0trdotsys/pioogle-discover/actions/workflows/ci.yml/badge.svg)](https://github.com/pi0trdotsys/pioogle-discover/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/pi0trdotsys/pioogle-discover?include_prereleases)](https://github.com/pi0trdotsys/pioogle-discover/releases)
![Android 8+](https://img.shields.io/badge/Android-8%2B-3DDC84?logo=android&logoColor=white)
[![License](https://img.shields.io/github/license/pi0trdotsys/pioogle-discover)](LICENSE)
[![OpenSSF Scorecard](https://img.shields.io/ossf-scorecard/github.com/pi0trdotsys/pioogle-discover)](https://scorecard.dev/viewer/?uri=github.com/pi0trdotsys/pioogle-discover)

[**Download**](https://github.com/pi0trdotsys/pioogle-discover/releases) · [Changelog (in Polish)](CHANGELOG.md) · [Report a problem](https://github.com/pi0trdotsys/pioogle-discover/issues)

</div>

Pioogle Discover is a feed like Google Discover, without an account, sponsored articles or tracking. In [Lawnchair](https://github.com/LawnchairLauncher/lawnchair), an app that replaces the home screen, you swipe right to open it; everywhere else you can use the widget. Articles come from about 80 Polish and English sites, mostly about technology, and from the RSS feeds you add. The phone puts them in order, so what you read stays with you. The interface is in English and Polish.

## Screenshots

| ![Feed panel: cards with a picture, the source, the title and why you see them](docs/screenshots/en/android-01-panel.png) | ![Feed panel scrolled down: more articles, one card per story](docs/screenshots/en/android-02-panel-scrolled.png) | ![Sources with switches and weights](docs/screenshots/en/android-04-sources.png) | ![Settings: app updates, article language and topics](docs/screenshots/en/android-03-settings.png) |
|:---:|:---:|:---:|:---:|
| Feed panel | One card per story | Sources | Settings |

<details>
<summary>More screens</summary>

| ![Settings: theme, widget and refresh interval](docs/screenshots/en/android-06-appearance.png) | ![The widget in two sizes with its Christmas background: the date, the time of the last refresh and cards to scroll](docs/screenshots/en/android-05-widget.png) | ![Mockup: the panel being pulled out from the left edge of the home screen](docs/screenshots/en/07-overlay-dragging.png) |
|:---:|:---:|:---:|
| Theme and widget settings | Widget on Christmas Eve | Swiping it in (mockup) |

</details>

*Taken on a Pixel 8 Pro in December 2026, with sample articles. "Swiping it in" comes from the web mockup in [`apps/web`](apps/web), where the cards look a little different.*

## Features

- **Panel next to the home screen.** Swipe right to open it and left to close it. Pull down to refresh; more articles load as you scroll.
- **Order set on the phone.** Fresh articles go first, and those you open raise their topic and site. You can turn this off or make the app forget what it has learned.
- **Cards say why you see them.** For example "Fresh", "You like: Science" or "Covered by 3 sources".
- **One story, one card.** When several sites write about the same thing, you get one card with "Also in: …" instead of five similar ones.
- **New since your last visit.** The panel counts such articles and marks them.
- **You decide what is in it.** Choose the language, the sites and any of ten topics, make a site count twice or half as much, mute words, and hide what you have already read.
- **Your own RSS feeds.** The phone downloads them directly, and an OPML file moves them to another device.
- **Home-screen widget for every launcher.** Cards to scroll, a refresh button and a background that changes on holidays. Without a connection it shows the last articles it has.
- **Settings in a file.** Export them to JSON and import them on another phone.
- **Updates from inside the app.** With the full list of changes, including those of skipped versions.

## Getting started

### Install

1. On a phone with Android 8 or newer, download the APK from the newest version on the [releases page](https://github.com/pi0trdotsys/pioogle-discover/releases) and open it. The first time, Android asks you to allow installing it.
2. Open Pioogle Discover. You see its settings: choose the language of articles, topics and sites.
3. Under **Opening articles** tap **Allow**. Without it Android blocks links opened from the panel.
4. Add the Pioogle Discover widget to the home screen, or connect the panel to Lawnchair.

### Connect the panel to Lawnchair

Lawnchair accepts feeds only from apps on its own list. Pioogle is not on it, so this check has to be turned off:

1. In the app drawer, type `/lawnchairdebug` in the search bar. A wrench icon appears in the settings of Lawnchair; typing it again hides it.
2. Tap the wrench and turn on ignoring the feed whitelist.
3. In the settings of Lawnchair open **Home screen**, turn on the feed and choose Pioogle Discover.
4. Swipe right from the left edge of the home screen.

The same steps are at the bottom of the app's settings. They come from the code of Lawnchair 15; more in [docs/ANDROID.md](docs/ANDROID.md) (in Polish).

### Update

About every 12 hours, also in the background, and when you open the settings, the app asks GitHub about new versions. It sends one notification for each, with the list of changes: **Update** starts the download, and a tap anywhere else only opens the list. **App updates** in the settings shows everything that has changed since the version you have, with the button **Download and install**. Android asks you to confirm the installation; your settings stay. You can skip a version or turn the checks and notifications off.

Versions older than 0.17.0 have a different signature, so Android does not install newer ones over them. Export your settings, uninstall the old version and install the new one. This is needed only once.

### Build from source

You need JDK 17, the Android SDK (platform 34) and Gradle 9.4; the repository has no Gradle wrapper.

```bash
git clone https://github.com/pi0trdotsys/pioogle-discover.git
cd pioogle-discover/android
gradle :app:assembleDebug
```

The APK is written to `android/app/build/outputs/apk/debug/`. The app uses the server of this project. To use your own, see [workers/api](workers/api/README.md) and add `-PpioogleApi=https://your-worker.workers.dev`.

## How it works

The panel is neither a separate app nor a widget. Lawnchair connects to a service inside Pioogle and draws its window to the left of the home screen; Google Discover works in the same way. **Not every launcher can do this**, and no app can force it. Pixel Launcher, for example, accepts only Google's feed. In such launchers use the widget.

1. Every 15 minutes the server reads some of the RSS feeds, and all of them in about an hour. It keeps titles, short summaries and links for 7 days, never whole articles.
2. The app downloads the list for the language and sites you have chosen and adds your own RSS feeds.
3. The phone removes muted words and topics you do not want, joins articles about the same story and puts the rest in order. An article loses half of its score every 12 hours, and what the app has learned about you fades by half every 30 days.

More: [architecture](docs/ARCHITEKTURA.md) and [Android app](docs/ANDROID.md) (both in Polish), [server](workers/api/README.md).

## Privacy

- No account, no ads and no analytics.
- Your interests, muted words and the list of read articles stay on the phone. Android's own backup may include them.
- The app tells its server which language you want and, if you have turned some sites off, which ones are left. It does not send your topics, muted words or what you open.
- Pictures and your own RSS feeds come straight from their sites, and new versions from GitHub. The app asks GitHub about them also in the background, unless you turn off **Check automatically and notify me**. Like every website, they and the server see your IP address.
- After a crash the settings show a report that you can copy or share. Nothing is sent by itself.

## Tech stack

- **App:** Kotlin; Jetpack Compose with Material 3 for the settings, Glance for the widget, WorkManager for work in the background, AIDL for the connection with the launcher.
- **Core:** TypeScript without dependencies: reading RSS and Atom, joining duplicates, profile and ranking. The app has the same rules written in Kotlin.
- **Server:** Cloudflare Workers with a schedule (cron) and a D1 database.
- **Mockup:** TypeScript, React, TanStack Start, Tailwind CSS.

## Development

```bash
npm ci && npm test --workspaces --if-present                    # core and server, Node.js 22.18 or newer
cd apps/web && bun install --frozen-lockfile && bun run dev     # mockup in a browser, needs Bun
cd android && gradle :app:testDebugUnitTest :app:assembleDebug  # app
```

CI also checks types, builds the mockup and starts a release build of the app on an emulator ([`scripts/android-smoke.sh`](scripts/android-smoke.sh)). In the mockup you change the language in the settings or with `?lang=en` and `?lang=pl` in the address.

| Path | What is inside |
|---|---|
| `android/` | The app: panel, widget, settings and updates |
| `packages/core/` | `@pioogle/core`, used by the server and the mockup |
| `workers/api/` | The server: downloads feeds and answers the app |
| `apps/web/` | Web mockup in English and Polish |
| `docs/` | [Architecture](docs/ARCHITEKTURA.md), [Android](docs/ANDROID.md), [deployment](docs/WDROZENIE.md), [releases](docs/RELEASE.md) (in Polish) and screenshots |

## Project status

Active, in beta: all versions so far are marked as pre-releases. Known limits:

- The panel needs a launcher with a place for a feed. It is made for Lawnchair and needs the setting described above. The plan is to ask Lawnchair to add Pioogle to its list.
- The settings and updates have been tried on a Pixel phone, and CI starts every build on an emulator. There is no record yet of a full test of the panel in Lawnchair on a phone.
- With **Article language** set to **All**, turning off even one site hides about 30 others, because the server reads only the first 50 sites from the list it gets. Choosing one language helps.

## License

[MIT](LICENSE).

The name is a play on the name of a well-known product. The project is not connected with Google. This is fine for personal use, but the name should change before the app is published in a store.
