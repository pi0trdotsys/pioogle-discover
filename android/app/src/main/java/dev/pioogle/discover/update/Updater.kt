package dev.pioogle.discover.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import dev.pioogle.discover.BuildConfig
import dev.pioogle.discover.data.Prefs
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Wydanie z GitHuba, ktore ma plik APK. */
data class ReleaseInfo(
    val tag: String,
    val name: String,
    /** Opisy wydan do tego wlacznie, od najnowszego. */
    val changes: List<ReleaseNotes>,
    val apkUrl: String,
    val apkSize: Long,
    /** Skrot SHA-256 pliku (hex, male litery), gdy GitHub go podaje. */
    val sha256: String?,
    val prerelease: Boolean,
) {
    /** Zmiany ze wszystkich wersji nowszych od podanej, takze pominietych, od najnowszej. */
    fun changesSince(current: String): List<ReleaseNotes> = changes.filter { Versions.isNewer(it.tag, current) }

    fun toJson(): String = JSONObject()
        .put("tag", tag).put("name", name)
        .put("changes", JSONArray(changes.map { JSONObject().put("tag", it.tag).put("body", it.body) }))
        .put("apk", apkUrl).put("size", apkSize).put("sha", sha256 ?: JSONObject.NULL).put("pre", prerelease)
        .toString()

    companion object {
        fun fromJson(raw: String?): ReleaseInfo? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                val o = JSONObject(raw)
                val changes = o.getJSONArray("changes")
                ReleaseInfo(
                    o.getString("tag"), o.optString("name"),
                    (0 until changes.length()).map { i -> changes.getJSONObject(i).let { ReleaseNotes(it.getString("tag"), it.getString("body")) } },
                    o.getString("apk"), o.optLong("size"), if (o.isNull("sha")) null else o.getString("sha"), o.optBoolean("pre"),
                )
            }.getOrNull()
        }
    }
}

/** Porownywanie wersji w stylu `v0.17.0-beta` <-> `0.17.0`. Przyrostki (beta, rc) sa pomijane. */
object Versions {
    fun parse(v: String): List<Int>? {
        val core = v.trim().removePrefix("v").removePrefix("V").substringBefore('-').substringBefore('+')
        val parts = core.split('.')
        if (parts.isEmpty() || parts.size > 4) return null
        return parts.map { it.toIntOrNull() ?: return null }
    }

    fun compare(a: List<Int>, b: List<Int>): Int {
        for (i in 0 until maxOf(a.size, b.size)) {
            val c = a.getOrElse(i) { 0 }.compareTo(b.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }

    /** true, gdy `candidate` jest nowsza od `current`. Nierozpoznana wersja nigdy nie jest „nowsza”. */
    fun isNewer(candidate: String, current: String): Boolean {
        val a = parse(candidate) ?: return false
        val b = parse(current) ?: return false
        return compare(a, b) > 0
    }
}

/**
 * Sprawdzanie i instalowanie aktualizacji z GitHub Releases.
 *
 * Prywatnosc: jedyne zapytanie to publiczne `api.github.com/repos/<repo>/releases` (bez konta, bez identyfikatorow,
 * ogolny User-Agent). Bezpieczenstwo: pobieramy tylko po HTTPS z adresu wydania tego repozytorium, sprawdzamy SHA-256
 * (gdy GitHub go podaje), a o przyjeciu pliku i tak decyduje Android – zainstaluje go wylacznie, jesli ma ten sam podpis
 * co obecna aplikacja.
 */
object Updater {
    private const val MAX_APK_BYTES = 120L * 1024 * 1024
    private const val CHECK_TTL_MS = 60 * 60_000L
    private const val PAGE_SIZE = 30
    private const val MAX_PAGES = 10

    /**
     * Wybiera wydanie o najwyzszym numerze wersji, ktore nie jest szkicem i ma plik `.apk` z adresu
     * `https://github.com/<repo>/releases/download/...`, razem z opisami jego i wszystkich starszych wydan.
     * Czysta funkcja – testowana bez sieci.
     */
    fun parseReleases(json: String, repo: String): ReleaseInfo? {
        val arr = runCatching { JSONArray(json) }.getOrNull() ?: return null
        val releases = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
            .filterNot { it.optBoolean("draft") }
            .mapNotNull { r -> Versions.parse(r.optString("tag_name"))?.let { it to r } }
            .sortedWith { a, b -> Versions.compare(b.first, a.first) }
            .map { it.second }
        for ((i, r) in releases.withIndex()) {
            val apk = findApk(r, repo) ?: continue
            val digest = apk.optString("digest").takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:")?.lowercase()
            return ReleaseInfo(
                tag = r.optString("tag_name"),
                name = r.optString("name").ifBlank { r.optString("tag_name") },
                changes = releases.drop(i).map { ReleaseNotes(it.optString("tag_name"), if (it.isNull("body")) "" else it.optString("body")) },
                apkUrl = apk.optString("browser_download_url"),
                apkSize = apk.optLong("size"),
                sha256 = digest?.takeIf { it.matches(Regex("[0-9a-f]{64}")) },
                prerelease = r.optBoolean("prerelease"),
            )
        }
        return null
    }

    private fun findApk(release: JSONObject, repo: String): JSONObject? {
        val assets = release.optJSONArray("assets") ?: return null
        return (0 until assets.length()).mapNotNull { assets.optJSONObject(it) }.firstOrNull {
            it.optString("name").endsWith(".apk", ignoreCase = true) &&
                it.optString("browser_download_url").startsWith("https://github.com/$repo/releases/download/")
        }
    }

    /**
     * Zbiera strony listy wydan, az trafi na wersje nie nowsza od zainstalowanej (dalej sa juz tylko starsze).
     * Dzieki temu lista zmian jest pelna takze po pominieciu wielu wersji.
     */
    fun collectReleases(current: String, fetchPage: (page: Int) -> String): String {
        val all = JSONArray()
        for (page in 1..MAX_PAGES) {
            val arr = JSONArray(fetchPage(page))
            var reachedCurrent = false
            for (i in 0 until arr.length()) {
                val r = arr.optJSONObject(i) ?: continue
                all.put(r)
                val tag = r.optString("tag_name")
                if (Versions.parse(tag) != null && !Versions.isNewer(tag, current)) reachedCurrent = true
            }
            if (reachedCurrent || arr.length() < PAGE_SIZE) break
        }
        return all.toString()
    }

    private fun open(url: String, timeoutMs: Int): HttpURLConnection {
        require(url.startsWith("https://")) { "Tylko HTTPS" }
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = timeoutMs
        conn.readTimeout = timeoutMs
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "PioogleDiscover-Android")
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        return conn
    }

    /** Pobiera liste wydan i zapisuje najnowsze w pamieci podrecznej. Rzuca wyjatek przy bledzie sieci. */
    fun checkAndStore(): ReleaseInfo? {
        val current = BuildConfig.VERSION_NAME
        val json = collectReleases(current) { page ->
            val conn = open("https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases?per_page=$PAGE_SIZE&page=$page", 10_000)
            try {
                if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
                conn.inputStream.bufferedReader().use { it.readText() }
            } finally {
                conn.disconnect()
            }
        }
        val info = parseReleases(json, BuildConfig.UPDATE_REPO)?.let { it.copy(changes = it.changesSince(current)) }
        Prefs.updateInfo = info?.toJson()
        Prefs.updateCheckedAt = System.currentTimeMillis()
        return info
    }

    fun cached(): ReleaseInfo? = ReleaseInfo.fromJson(Prefs.updateInfo)

    /** Zapamietane wydanie, jesli jest nowsze od zainstalowanej wersji. */
    fun available(): ReleaseInfo? = cached()?.takeIf { Versions.isNewer(it.tag, BuildConfig.VERSION_NAME) }

    fun isStale(): Boolean = System.currentTimeMillis() - Prefs.updateCheckedAt > CHECK_TTL_MS

    /** Pobiera APK do pamieci podrecznej aplikacji i weryfikuje rozmiar oraz SHA-256. */
    fun download(context: Context, info: ReleaseInfo, onProgress: (done: Long, total: Long) -> Unit): File {
        val allowed = "https://github.com/${BuildConfig.UPDATE_REPO}/releases/download/"
        require(info.apkUrl.startsWith(allowed)) { "Nieoczekiwany adres pliku" }
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "pioogle-discover-${info.tag.filter { it.isLetterOrDigit() || it == '.' || it == '-' }}.apk")
        val conn = open(info.apkUrl, 20_000)
        try {
            if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: info.apkSize
            if (total > MAX_APK_BYTES) throw IOException("Plik jest za duzy")
            val md = MessageDigest.getInstance("SHA-256")
            var done = 0L
            conn.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        md.update(buf, 0, n)
                        done += n
                        if (done > MAX_APK_BYTES) throw IOException("Plik jest za duzy")
                        onProgress(done, total)
                    }
                }
            }
            if (info.apkSize > 0 && done != info.apkSize) throw IOException("Niepelny plik ($done z ${info.apkSize} B)")
            val hex = md.digest().joinToString("") { "%02x".format(it) }
            if (info.sha256 != null && hex != info.sha256) {
                file.delete()
                throw IOException("Suma SHA-256 sie nie zgadza")
            }
            return file
        } catch (e: Exception) {
            file.delete()
            throw e
        } finally {
            conn.disconnect()
        }
    }

    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    /** Ekran systemowy „Instaluj nieznane aplikacje” dla tej aplikacji. */
    fun openInstallSettings(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    /** Przekazuje APK do systemowego instalatora; wynik wraca do [InstallReceiver]. */
    fun install(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            apk.inputStream().use { input ->
                session.openWrite("pioogle-discover.apk", 0, apk.length()).use { out ->
                    input.copyTo(out)
                    session.fsync(out)
                }
            }
            val intent = Intent(context, InstallReceiver::class.java).setAction(InstallReceiver.ACTION)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            val pending = PendingIntent.getBroadcast(context, id, intent, flags)
            session.commit(pending.intentSender)
        }
    }
}
