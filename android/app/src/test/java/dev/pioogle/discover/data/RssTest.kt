package dev.pioogle.discover.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.kxml2.io.KXmlParser
import org.xmlpull.v1.XmlPullParser

class RssTest {
    private val src = CustomSource("c1", "Test", "https://t.test/rss", "tech", "pl")
    private val now = 1_800_000_000_000L // 2027-01-15

    private fun parse(xml: String) = Rss.parse(
        xml.byteInputStream(),
        src,
        now,
        newParser = { KXmlParser() as XmlPullParser },
        cleaner = { it.orEmpty().trim() },
    )

    @Test fun `RSS 2_0 - tytul, link, data i obrazek z enclosure`() {
        val cards = parse(
            """<rss><channel><item><title>Nowy telefon</title><link>https://t.test/a</link>
            <pubDate>Fri, 15 Jan 2027 07:00:00 +0000</pubDate>
            <enclosure url="https://t.test/i.jpg" type="image/jpeg"/></item></channel></rss>""",
        )
        assertEquals(1, cards.size)
        val c = cards[0]
        assertEquals("Nowy telefon", c.title)
        assertEquals("https://t.test/a", c.url)
        assertEquals("https://t.test/i.jpg", c.imageUrl)
        assertEquals("c1", c.sourceId)
        assertEquals("tech", c.topic)
    }

    @Test fun `Atom - link z rel alternate i published`() {
        val cards = parse(
            """<feed><entry><title>Wpis</title>
            <link rel="self" href="https://t.test/self"/><link rel="alternate" href="https://t.test/real"/>
            <published>2027-01-15T07:00:00+00:00</published></entry></feed>""",
        )
        assertEquals("https://t.test/real", cards.single().url)
    }

    @Test fun `obrazek z tagu img w opisie, gdy brak enclosure`() {
        val cards = parse(
            """<rss><channel><item><title>A</title><link>https://t.test/a</link>
            <description>&lt;img src="https://t.test/x.png"&gt; tekst</description></item></channel></rss>""",
        )
        assertEquals("https://t.test/x.png", cards.single().imageUrl)
    }

    @Test fun `pomija wpisy bez tytulu albo bez linku http`() {
        val cards = parse(
            """<rss><channel>
            <item><title></title><link>https://t.test/1</link></item>
            <item><title>Bez linku</title></item>
            <item><title>Zly link</title><link>ftp://t.test/2</link></item>
            <item><title>OK</title><link>https://t.test/3</link></item></channel></rss>""",
        )
        assertEquals(listOf("OK"), cards.map { it.title })
    }

    @Test fun `data z przyszlosci jest ucinana do teraz, brak daty tez`() {
        val cards = parse(
            """<rss><channel>
            <item><title>Przyszlosc</title><link>https://t.test/1</link><pubDate>Wed, 01 Jan 2031 00:00:00 +0000</pubDate></item>
            <item><title>Bez daty</title><link>https://t.test/2</link></item></channel></rss>""",
        )
        assertEquals(now, cards[0].publishedAt)
        assertEquals(now, cards[1].publishedAt)
    }

    @Test fun `nie-obrazkowy enclosure nie jest obrazkiem`() {
        val cards = parse(
            """<rss><channel><item><title>Podcast</title><link>https://t.test/p</link>
            <enclosure url="https://t.test/a.mp3" type="audio/mpeg"/></item></channel></rss>""",
        )
        assertNull(cards.single().imageUrl)
    }
}
