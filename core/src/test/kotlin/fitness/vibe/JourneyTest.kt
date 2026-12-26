package fitness.vibe

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class JourneyTest {
    private val t = Instant.parse("2026-01-05T12:00:00Z").toEpochMilli()
    private val day = 86400000L
    private val base = State(profile = Profile(name = "Мира",created = t),epoch = "one")
    private fun session(time: Long, skipped: Boolean = false): Session {
        val slot = Slot(Coach.catalog.first(),8,10.0)
        return Session(time - 5000,listOf(slot),ended = time,earnedXp = if (skipped) 0 else 250,
            logs = listOf(Log(slot,time,skip = if (skipped) "Нет времени" else null)))
    }
    private fun project(s: State, time: Long) = journey(s,time,ZoneOffset.UTC)

    @Test fun halfYearOfProgress() {
        var s = base
        for (i in 0 until 26) {
            val time = t + i * 7 * day
            s = s.copy(history = s.history + session(time))
            val trip = project(s,time)
            assertEquals(i+1,trip.activeWeeks)
            assertEquals(1,trip.weekDays)
            if (i == 2) assertEquals(2,trip.scene(-1))
            if (i == 5) assertEquals(1,trip.trophies.size)
            if (i == 11) assertEquals(2,trip.outfit(-1))
        }
        val trip = project(s,t + 26*7*day)
        assertEquals(26,trip.bestRun)
        assertEquals("Легенда залива",trip.rank)
        assertEquals(2,trip.trophies.size)
        assertEquals(0,trip.seasonWeeks)
        assertEquals(3,trip.scene(-1))
        assertEquals(0,trip.scene(0))
    }
    @Test fun onlyCompletedDaysCount() {
        val one = session(t)
        val trip = project(base.copy(history = listOf(one,one,session(t+day,true),session(t+500),session(t+day*8))),t+2*day)
        assertEquals(1,trip.weekDays)
        assertEquals(1,trip.seasonWeeks)
        assertEquals(1,trip.scene(-1))
        assertEquals(0,trip.outfit(2))
    }
    @Test fun restIsUsefulWithoutRepeatingXp() {
        val marked = checkIn(checkIn(base,t,false),t+1200,true)
        assertEquals(1,marked.checks.size)
        assertTrue(marked.check(t+1200).tired)
        val next = checkIn(marked,t+day,false)
        assertEquals(1,project(next,t+day).outfit(-1))
        assertEquals(0,project(next,t+day).weekDays)
        assertEquals(0,Progress.stats(next,t+day).xp)
        val away = base.copy(breaks=listOf(Break(t)))
        assertEquals(away,checkIn(away,t,true))
    }
    @Test fun checkInKeepsOriginalMeasurementExpiry() {
        val sore = setOf(Muscle.entries.first())
        val s = checkIn(base.copy(checks = listOf(CheckIn(t, sleep = 6.0, sore = sore))),t + 30000,true)
        assertEquals(6.0, s.check(t + 30001).sleep)
        assertEquals(sore, s.check(t + 30001).sore)
        assertNull(s.checks.last().sleep)
        val rested = checkIn(s,t + 60000,false)
        assertTrue(Progress.stats(rested,t + 60001).cards.any { it.id == "rest" })
        assertFalse(Progress.stats(rested,t + day + 1).cards.any { it.id == "rest" })
        assertNull(s.check(t + day + 1).sleep)
        assertTrue(s.check(t + day + 1).sore.isEmpty())
        assertTrue(s.check(t + day + 1).tired)
    }
    @Test fun unlockedStyleIsSharedAndIndependentOfWorkload() {
        val oldJson = """{"profile":{"name":"Мира"},"epoch":"v1"}"""
        val original = validateBackup(oldJson)
        assertEquals(Look(),original.look)
        val history = listOf(session(t))
        val s = base.copy(history=history,look=Look(false,0,1))
        val next = mergeReplica(base,s,Side.WATCH,0)
        assertEquals(s.look,next.look)
        assertEquals(s,validateBackup(Json.encodeToString(s)))
        fun plan(state: State) = Coach.plan(state,t+4*day).map { it.copy(id = "") }
        assertEquals(plan(s),plan(s.copy(look=Look(true,-1,0))))
        assertTrue(wins(s,history.first(),t).any { it.title == "Лагуна" })
    }
    @Test fun sixMonthsUsingRealPlannerAndAlternatingOwners() {
        var s = base
        for (i in 0 until 26) {
            val side = if (i%2 == 0) Side.WATCH else Side.PHONE
            var time = t + i*7*day
            s = reduce(s,Action(Kind.START),side,time)
            assertNotNull(s.active)
            repeat(45) {
                val a = s.active ?: return@repeat
                time = maxOf(time+60000L, a.restUntil+1000L)
                val slot = a.current!!
                s = reduce(s,Action(Kind.DONE,kg = if (slot.exercise.step > 0) 10.0 else 0.0,rir = 3),side,time)
            }
            assertNull(s.active)
            assertTrue(s.history.last().earnedXp > 0)
        }
        assertEquals(26,s.history.size)
        assertTrue(Progress.stats(s,t+182*day).level > 0)
        assertEquals("Легенда залива",project(s,t+182*day).rank)
    }
}
