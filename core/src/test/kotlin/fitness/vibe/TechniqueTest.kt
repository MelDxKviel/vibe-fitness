package fitness.vibe

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.net.URI

class TechniqueTest {
    @Test fun completeCatalogWithCitations() {
        val expected = Coach.catalog.map { it.id }.toSet() + setOf("warm","cool")
        assertEquals(expected, techniqueGuides.keys)
        assertEquals(31,expected.size)
        Coach.catalog.forEach { assertEquals(it.id,it.guideKey()) }
        techniqueGuides.forEach { (key,t) ->
            listOf(t.setup,t.move,t.reset,t.check,t.avoid).forEach {
                assertTrue("$key · $it", it.isNotBlank() && it.length <= 120)
            }
            assertTrue(key,t.sources.isNotEmpty())
            assertEquals(key,t.sources.size,t.sources.distinctBy { it.url }.size)
            t.sources.forEach { source ->
                val uri = URI(source.url)
                assertTrue(key, source.label.isNotBlank() && uri.scheme == "https" && !uri.host.isNullOrBlank())
            }
        }
    }

    @Test fun guidesDoNotSubstituteAnUnrelatedLift() {
        val own = Coach.catalog.first().copy(id = "user", name = "Мой вариант")
        assertNull(own.guideKey())
        assertNull(own.copy(exampleId = "unknown").guideKey())
        val linked = own.copy(exampleId = "wall_press")
        assertEquals("wall_press",linked.guideKey())
        assertEquals("warm",linked.copy(id = "warm_user").guideKey())
        assertEquals("cool",linked.copy(id = "cool_user").guideKey())
        val s = State(profile = Profile(name = "Анна"),epoch = "example",custom = listOf(linked))
        assertEquals(s, validateBackup(Json.encodeToString(s)))
        assertNull(Json.decodeFromString<Exercise>(Json.encodeToString(own)).exampleId)
    }
}
