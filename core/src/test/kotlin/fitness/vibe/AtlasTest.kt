package fitness.vibe

import org.junit.Assert.*
import org.junit.Test

class AtlasTest {
    private val t = 1_760_000_000_000L
    private val day = 86_400_000L
    private val lift = Exercise("a","Жим",Move.PRESS,Muscle.CHEST,Gear.MACHINE,"",step = 1.0)
    private fun workout(time: Long, kg: Double, id: String = "a", reps: Int = 8, good: Boolean = true): Session {
        val slot = Slot(lift.copy(id = id), reps, kg)
        return Session(time - 100, listOf(slot), ended = time, logs = listOf(Log(slot, time, goodForm = good)),
            unlocked = setOf("Дебют"))
    }

    @Test fun bestUsesDistinctEquipmentAndEarlierTie() {
        val a = workout(t, 12.0)
        val b = workout(t + day, 15.0)
        val s = State(history = listOf(b, a, b, workout(t + 2 * day, 15.0),
            workout(t + 3 * day, 50.0, good = false), workout(t + 4 * day, 60.0, "b")))
        val records = Atlas.records(s)
        assertEquals(2, records.size)
        assertEquals(b.work.first(), records.last().log)
        assertEquals(a.work.first(), records.last().previous)
        assertEquals(3, records.last().curve.size)
        assertEquals(t, Atlas.firstAwards(s)["Дебют"])
        assertEquals(4, Atlas.practice(s, Move.PRESS).size)
    }

    @Test fun historyExcludesFutureAndMissingZones() {
        val s = State(history = listOf(workout(t, 0.0), workout(t + day, 0.0, reps = 10)))
        val trail = Atlas.trail(s, Muscle.CHEST, t)
        assertEquals(listOf(1), trail.sets)
        assertEquals(listOf(0,0,0,0,0,0,3), trail.days.map { it.second })
        assertTrue(Atlas.trail(s, Muscle.ARMS, t).last.isEmpty())
        assertFalse(Atlas.records(s).single().weighted)
        assertEquals(10, Atlas.records(s).single().log.reps)
    }
}
