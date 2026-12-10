package dev.pioogle.discover.update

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
    ) = """{"tag_name":"$tag","name":"Pioogle $tag","body":"## Zmiany","html_url":"https://github.com/$repo/releases/tag/$tag",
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
}
