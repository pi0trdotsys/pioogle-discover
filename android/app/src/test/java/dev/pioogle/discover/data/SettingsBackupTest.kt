package dev.pioogle.discover.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.kxml2.io.KXmlParser
import org.xmlpull.v1.XmlPullParser

class SettingsBackupTest {
    private val parser = { KXmlParser() as XmlPullParser }

    @Test fun `OPML round-trip zachowuje adres, temat i jezyk`() {
        val src = listOf(
            CustomSource(CustomSource.idFor("https://a.test/rss"), "Blog A & B", "https://a.test/rss", "tech", "en"),
            CustomSource(CustomSource.idFor("https://b.test/feed"), "B", "https://b.test/feed", "science", "pl"),
        )
        val back = SettingsBackup.parseOpml(SettingsBackup.toOpml(src), parser)
        assertEquals(src, back)
    }

    @Test fun `OPML pomija wpisy bez adresu i duplikaty, nieznany temat to other`() {
        val opml = """<opml><body>
            <outline text="Bez adresu"/>
            <outline text="X" xmlUrl="https://x.test/rss" category="nieistnieje"/>
            <outline text="X drugi" xmlUrl="https://x.test/rss"/>
            <outline text="Folder"><outline text="Y" xmlUrl="https://y.test/rss" language="en"/></outline>
            </body></opml>"""
        val out = SettingsBackup.parseOpml(opml, parser)
        assertEquals(listOf("https://x.test/rss", "https://y.test/rss"), out.map { it.url })
        assertEquals("other", out[0].topic)
        assertEquals("en", out[1].lang)
    }

    @Test fun `parseJson odrzuca pliki, ktore nie sa backupem`() {
        val e1 = assertThrows(IllegalArgumentException::class.java) { SettingsBackup.parseJson("to nie json") }
        assertTrue(e1.message!!.isNotBlank())
        assertThrows(IllegalArgumentException::class.java) { SettingsBackup.parseJson("""{"format":"cos-innego"}""") }
    }

    @Test fun `idFor jest stabilne i unikalne dla roznych adresow`() {
        assertEquals(CustomSource.idFor("https://a.test"), CustomSource.idFor("https://a.test"))
        assertTrue(CustomSource.idFor("https://a.test") != CustomSource.idFor("https://b.test"))
    }
}
