package dev.pioogle.discover.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileTest {
    private val day = 86_400_000L
    private val t0 = 1_800_000_000_000L

    @Test fun `klikniecie podbija temat o 0_05 i zrodlo o 0_10`() {
        val p = Personalization.recordClick(Profile(), "tech", "spidersweb", t0)
        assertEquals(0.55, p.topicAffinity.getValue("tech"), 1e-9)
        assertEquals(1.10, p.sourceBias.getValue("spidersweb"), 1e-9)
        assertEquals(t0, p.updatedAt)
    }

    @Test fun `granice - powinowactwo 0_02-0_98, mnoznik zrodla 0_3-2`() {
        var p = Profile()
        repeat(100) { p = Personalization.recordClick(p, "tech", "x", t0) }
        assertEquals(0.98, p.topicAffinity.getValue("tech"), 1e-9)
        assertEquals(2.0, p.sourceBias.getValue("x"), 1e-9)
    }

    @Test fun `po 30 dniach odchylenie od neutralnego maleje o polowe`() {
        val p = Personalization.recordClick(Profile(), "tech", "x", t0) // 0.55 / 1.10
        val d = Personalization.decayed(p, t0 + 30 * day)
        assertEquals(0.525, d.topicAffinity.getValue("tech"), 1e-9)
        assertEquals(1.05, d.sourceBias.getValue("x"), 1e-9)
    }

    @Test fun `pusty profil nie zmienia rankingu`() {
        assertEquals(1.0, Personalization.multiplier(Profile(), "tech", "x"), 1e-9)
        assertNull(Personalization.reason(Profile(), "tech", "x", "X"))
    }

    @Test fun `mnoznik laczy zrodlo i temat jak core`() {
        val p = Profile(topicAffinity = mapOf("tech" to 0.9), sourceBias = mapOf("x" to 1.5))
        assertEquals(1.5 * (0.5 + 0.9), Personalization.multiplier(p, "tech", "x"), 1e-9)
        assertEquals(1.0, Personalization.multiplier(p, "sport", "y"), 1e-9)
    }

    @Test fun `powody maja polski format rozumiany przez localizeReason`() {
        val oft = Profile(sourceBias = mapOf("x" to 1.3))
        assertEquals("Często czytasz: Spider's Web", Personalization.reason(oft, "tech", "x", "Spider's Web"))
        val like = Profile(topicAffinity = mapOf("tech" to 0.7))
        assertEquals("Lubisz: tech", Personalization.reason(like, "tech", "y", "Y"))
    }

    @Test fun `top tematy - tylko wyraznie ponad neutralnym, malejaco`() {
        val p = Profile(topicAffinity = mapOf("tech" to 0.9, "sport" to 0.56, "world" to 0.5, "gaming" to 0.7))
        assertEquals(listOf("tech", "gaming", "sport"), Personalization.topTopics(p, 5))
        assertEquals(listOf("tech"), Personalization.topTopics(p, 1))
    }

    @Test fun `json round-trip i odpornosc na smieci`() {
        val p = Personalization.recordClick(Profile(), "tech", "x", t0)
        val back = Profile.fromJson(p.toJson())
        assertEquals(p.topicAffinity, back.topicAffinity)
        assertEquals(p.sourceBias, back.sourceBias)
        assertEquals(p.updatedAt, back.updatedAt)
        assertTrue(Profile.fromJson("to nie json").isEmpty())
        assertTrue(Profile.fromJson(null).isEmpty())
        assertNotNull(Profile.fromJson("{}"))
    }
}
