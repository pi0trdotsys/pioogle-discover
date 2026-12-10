package dev.pioogle.discover.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedParseTest {
    private val json = """{"items":[
        {"article":{"id":"a1","sourceId":"verge","title":"Tytul","url":"https://v.test/1","publishedAt":1700000000000,
         "imageUrl":"https://v.test/i.jpg","topic":"tech"},"score":0.8,"reasons":["Świeże"],"alsoCoveredBy":["Wired","Ars"]},
        {"article":{"id":"a2","sourceId":"nasa","title":"Inny","url":"https://n.test/2","publishedAt":1700000001000,"topic":"science"},
         "score":0.5,"reasons":[],"alsoCoveredBy":[]}
    ],"nextOffset":40}"""

    @Test fun `parsuje karty, zrodla, alsoBy i nextOffset`() {
        val (cards, next) = FeedRepository.parseFeed(json, mapOf("verge" to "The Verge"))
        assertEquals(40, next)
        assertEquals(2, cards.size)
        assertEquals("The Verge", cards[0].source)
        assertEquals(listOf("Wired", "Ars"), cards[0].alsoBy)
        assertEquals("Świeże", cards[0].reason)
        assertEquals("nasa", cards[1].source) // brak nazwy -> id
        assertNull(cards[1].imageUrl)
        assertTrue(cards[1].alsoBy.isEmpty())
    }

    @Test fun `nextOffset null oznacza koniec`() {
        val (_, next) = FeedRepository.parseFeed("""{"items":[],"nextOffset":null}""", emptyMap())
        assertNull(next)
    }

    @Test fun `EtagCache zapamietuje, wypycha najstarsze i zapomina bez ETagu`() {
        val c = EtagCache<String>(capacity = 2)
        c.put("u1", "W/\"1\"", "a"); c.put("u2", "W/\"2\"", "b"); c.put("u3", "W/\"3\"", "c")
        assertNull(c.etag("u1")) // wypadl
        assertEquals("c", c.body("u3"))
        c.put("u3", null, "x") // serwer nie dal ETagu -> nie trzymamy
        assertNull(c.etag("u3"))
    }
}
