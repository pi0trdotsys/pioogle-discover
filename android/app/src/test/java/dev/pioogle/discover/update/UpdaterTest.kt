package dev.pioogle.discover.update

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {
    private val repo = "pi0trdotsys/pioogle-discover"
    private val sha = "a".repeat(64)

    private fun release(
        tag: String,
        draft: Boolean = false,
        pre: Boolean = true,
        asset: String = "pioogle-discover-$tag.apk",
        url: String = "https://github.com/$repo/releases/download/$tag/$asset",
        digest: String = "sha256:$sha",
        body: String = "## Zmiany",
    ) = """{"tag_name":"$tag","name":"Pioogle $tag","body":${JSONObject.quote(body)},"html_url":"https://github.com/$repo/releases/tag/$tag",
        "draft":$draft,"prerelease":$pre,"assets":[{"name":"$asset","size":1288944,"browser_download_url":"$url","digest":"$digest"}]}"""

    @Test fun `porownywanie wersji ignoruje v i przyrostek beta`() {
        assertTrue(Versions.isNewer("v0.18.0-beta", "0.17.0"))
        assertTrue(Versions.isNewer("v0.17.1", "0.17.0"))
        assertTrue(Versions.isNewer("v1.0.0", "0.99.9"))
        assertFalse(Versions.isNewer("v0.17.0-beta", "0.17.0"))
        assertFalse(Versions.isNewer("v0.16.9", "0.17.0"))
    }

    @Test fun `numeracja liczbowa, nie tekstowa - 0_10 jest nowsze niz 0_9`() {
        assertTrue(Versions.isNewer("v0.10.0", "0.9.5"))
        assertTrue(Versions.isNewer("v0.17.0.1", "0.17.0"))
    }

    @Test fun `nierozpoznana wersja nigdy nie jest nowsza`() {
        assertFalse(Versions.isNewer("latest", "0.17.0"))
        assertFalse(Versions.isNewer("v0.18.0", "dev"))
        assertNull(Versions.parse(""))
        assertNull(Versions.parse("v1.x.0"))
    }

    @Test fun `bierze pierwsze wydanie nie bedace szkicem, razem z pre-release`() {
        val json = "[" + release("v0.19.0", draft = true) + "," + release("v0.18.0") + "," + release("v0.17.0") + "]"
        val info = Updater.parseReleases(json, repo)!!
        assertEquals("v0.18.0", info.tag)
        assertTrue(info.prerelease)
        assertEquals(1288944L, info.apkSize)
        assertEquals(sha, info.sha256)
    }

    @Test fun `odrzuca plik spoza adresu wydan tego repozytorium`() {
        val evil = release("v0.18.0", url = "https://evil.example/releases/download/v0.18.0/x.apk")
        assertNull(Updater.parseReleases("[$evil]", repo))
        val other = release("v0.18.0", url = "https://github.com/inny/repo/releases/download/v0.18.0/x.apk")
        assertNull(Updater.parseReleases("[$other]", repo))
        val http = release("v0.18.0", url = "http://github.com/$repo/releases/download/v0.18.0/x.apk")
        assertNull(Updater.parseReleases("[$http]", repo))
    }

    @Test fun `pomija wydania bez pliku apk i smieciowe odpowiedzi`() {
        assertNull(Updater.parseReleases("[" + release("v0.18.0", asset = "notes.txt") + "]", repo))
        assertNull(Updater.parseReleases("to nie json", repo))
        assertNull(Updater.parseReleases("[]", repo))
    }

    @Test fun `zly lub brakujacy skrot SHA jest ignorowany, nie psuje parsowania`() {
        assertNull(Updater.parseReleases("[" + release("v0.18.0", digest = "sha256:xyz") + "]", repo)!!.sha256)
        assertNull(Updater.parseReleases("[" + release("v0.18.0", digest = "") + "]", repo)!!.sha256)
    }

    @Test fun `ReleaseInfo round-trip przez JSON`() {
        val info = Updater.parseReleases("[" + release("v0.18.0") + "]", repo)!!
        assertEquals(info, ReleaseInfo.fromJson(info.toJson()))
        assertNull(ReleaseInfo.fromJson(null))
        assertNull(ReleaseInfo.fromJson("{}"))
        assertNotNull(ReleaseInfo.fromJson(info.copy(sha256 = null).toJson()))
    }

    @Test fun `lista zmian obejmuje kazda wersje nowsza od zainstalowanej, bez ucinania`() {
        val long = (1..80).joinToString("\n") { "- zmiana numer $it, opisana pelnym zdaniem" }
        val json = "[" + release("v0.21.0-beta", body = "- nowe w 0.21") + "," + release("v0.20.1-beta", body = long) + "," +
            release("v0.20.0-beta", body = "- nowe w 0.20") + "," + release("v0.19.0-beta", body = "- to juz mam") + "]"
        val changes = Updater.parseReleases(json, repo)!!.changesSince("0.19.0")
        assertEquals(listOf("v0.21.0-beta", "v0.20.1-beta", "v0.20.0-beta"), changes.map { it.tag })
        assertEquals(long, changes[1].body)
    }

    @Test fun `opis wersji bez pliku apk tez jest na liscie, a szkic nie`() {
        val json = "[" + release("v0.21.0", draft = true) + "," + release("v0.20.0") + "," +
            release("v0.19.1", asset = "notes.txt", body = "- wycofana") + "," + release("v0.19.0") + "]"
        val info = Updater.parseReleases(json, repo)!!
        assertEquals("v0.20.0", info.tag)
        assertEquals(listOf("v0.20.0", "v0.19.1"), info.changesSince("0.19.0").map { it.tag })
    }

    @Test fun `najnowsza jest wersja o najwyzszym numerze, a nie pierwsza na liscie`() {
        val json = "[" + release("v0.19.2") + "," + release("v0.20.0") + "," + release("v0.19.1") + "]"
        val info = Updater.parseReleases(json, repo)!!
        assertEquals("v0.20.0", info.tag)
        assertEquals(listOf("v0.20.0", "v0.19.2", "v0.19.1"), info.changesSince("0.19.0").map { it.tag })
    }

    @Test fun `pobiera kolejne strony, az trafi na zainstalowana wersje`() {
        val pages = (0..4).map { p -> (0 until 30).joinToString(",", "[", "]") { release("v1.${200 - p * 30 - it}.0") } }
        val asked = mutableListOf<Int>()
        val json = Updater.collectReleases("1.130.0") { page -> asked += page; pages[page - 1] }
        assertEquals(listOf(1, 2, 3), asked)
        val changes = Updater.parseReleases(json, repo)!!.changesSince("1.130.0")
        assertEquals(70, changes.size)
        assertEquals("v1.131.0", changes.last().tag)
    }

    @Test fun `krotka strona konczy pobieranie`() {
        val asked = mutableListOf<Int>()
        Updater.collectReleases("0.1.0") { page -> asked += page; "[" + release("v0.3.0") + "," + release("v0.2.0") + "]" }
        assertEquals(listOf(1), asked)
    }
}
