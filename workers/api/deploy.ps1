# Wdrozenie Edge API na Cloudflare. Uruchom w workers/api po `npx wrangler login`.
$ErrorActionPreference = "Stop"

$out = npx wrangler d1 create pioogle 2>&1 | Out-String
if ($out -match 'database_id\s*=\s*"([0-9a-f-]{36})"') {
    $id = $Matches[1]
} else {
    Write-Host $out
    throw "Nie znaleziono database_id. Jesli baza juz istnieje: npx wrangler d1 list"
}
(Get-Content wrangler.toml) -replace '00000000-0000-0000-0000-000000000000', $id | Set-Content wrangler.toml

npx wrangler d1 migrations apply pioogle --remote
if ($LASTEXITCODE -ne 0) { throw "Migracje nie powiodly sie" }
npx wrangler deploy
if ($LASTEXITCODE -ne 0) { throw "Wdrozenie nie powiodlo sie" }
Write-Host "Gotowe. Adres Workera jest wyzej; zbuduj APK z -PpioogleApi=<adres>."
