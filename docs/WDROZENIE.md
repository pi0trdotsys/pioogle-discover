# Pioogle Discover – wdrożenie

## 1. Rdzeń (`core/`)
```powershell
cd core
npm install      # tylko typescript do `typecheck`
npm test         # node --test, Node 22.18+ / 24 uruchamia .ts natywnie
```
Wymaga Node ≥ 22.18 (natywne type-stripping). Importy w `src/` używają rozszerzeń `.ts`.
Do bundlowania dla Workers/WebView użyj `esbuild` (`--bundle --format=esm`).

## 2. Makiety (Lovable)
1. Autoryzuj MCP Lovable (`/mcp`) – wtedy utworzę projekt z `LOVABLE_PROMPT.md`; albo wklej prompt ręcznie.
2. Podłącz projekt do GitHuba (Lovable → GitHub), repo będzie źródłem dla PWA.
3. Gotowe w monorepo: `apps/web` importuje `@pioogle/core` (alias w `vite.config.ts` i `tsconfig.json`), a `feedService.ts` używa `buildFeed`/`applyEvents`.

## 3. Edge API (Cloudflare Workers)
- `wrangler.toml`: D1 `pioogle`, cron `*/15 * * * *`.
- Cron: dla każdego `Source` → `fetch(feedUrl, {headers: {"If-None-Match": etag}})` → `parseFeed` → upsert do D1 (klucz: `id`).
- `GET /v1/articles?since=<ts>` zwraca artykuły; ranking robi klient (prywatność).
- Limity: max 200 źródeł domyślnie, timeout 8 s na feed, szanuj `robots`/warunki serwisów i ETag.

## 4. Android
- Moduły: `app` (PWA w TWA lub Compose), `widget` (Glance), `overlay-service`, `overlay-protocol` (AIDL).
- `minSdk 26`, `targetSdk` aktualny. Usługa overlay: `exported=true`, intent-filter `com.android.launcher3.WINDOW_OVERLAY`.
- Instalacja na Lawnchair: Ustawienia Lawnchair → Ekran główny/Feed → wybierz Pioogle jako dostawcę
  (nazwa opcji zależy od wersji; jeśli brak, sprawdź kryteria dostawcy w źródłach Lawnchair).
- Podpisz APK własnym kluczem; dystrybucja: GitHub Releases + F-Droid (Play wymaga przeglądu nazwy).

## 5. Checklista przed wydaniem
- [ ] Test overlay na realnym urządzeniu z Lawnchair (gest, cofnięcie, tryb ciemny, rotacja).
- [ ] Widżet: Android 12–15, kolory dynamiczne, oszczędzanie baterii.
- [ ] Prywatność: profil tylko lokalnie, brak analityki.
- [ ] Zmiana nazwy/ikony pod kątem znaków towarowych, jeśli publikacja publiczna.
