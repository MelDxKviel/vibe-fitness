package fitness.vibe

import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class ProgressTest {
    private val t = LocalDateTime.of(2026, 6, 1, 12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val day = 86_400_000L
    private val ex = Exercise("press", "Жим", Move.PRESS, Muscle.CHEST, Gear.MACHINE, "", 2.5)

    private fun session(time: Long = t, kg: Double = 25.0, exercise: Exercise = ex): Session {
        val slots = List(2) { Slot(exercise, 8, kg) }
        return Session(time - 900_000, slots, ended = time, logs = slots.map { Log(it, time, rir = 2) }, earnedXp = 300)
    }

    @Test fun noMeasurementsOrPhantomLevels() {
        val empty = Progress.stats(State(), t)
        assertEquals(0, empty.level)
        assertEquals(250, empty.need)
        assertTrue(empty.skills.all { it.score == null })
        assertTrue(empty.badges.none { it.unlocked })
        assertTrue(empty.mastery.values.all { it == 0 })
        assertEquals(0, Progress.recommendLevel(0, 7, 0))
        val max = Progress.stats(State(Profile(startLevel = 100)), t)
        assertEquals(100, max.level)
        assertEquals(124000, max.xp)
        assertEquals(max.need, max.within)
        assertEquals(empty.skills, max.skills)
        assertEquals("Легенда", Progress.title(max.level))
    }

    @Test fun rewardOnlyValidSlotsOnce() {
        val a = session()
        val logs = a.logs
        val first = logs.first()
        val state = State()
        assertEquals(300, Progress.award(state, a))
        assertEquals(300, Progress.award(state, session(kg = 500.0)))
        assertEquals(125, Progress.award(state, a.copy(logs = listOf(first, first, logs.last().copy(skip = "Боль")))))
        assertEquals(0, Progress.award(state, a.copy(logs = listOf(first.copy(goodForm = false)))))
        assertEquals(0, Progress.award(state, a.copy(logs = listOf(first.copy(slot = first.slot.copy(id = "extra"))))))
        val prior = state.copy(history = listOf(a))
        assertEquals(0, Progress.award(prior, a))
        assertEquals(0, Progress.award(prior, session(t + 1000)))
        assertEquals(300, Progress.award(prior, session(t + day)))
        assertEquals(0, Progress.award(prior.copy(profile = Profile(days = 1)), session(t + day)))
        assertEquals(300, Progress.stats(prior.copy(history = listOf(a, a)), t).xp)
        val offline = a.copy(id = "watch", owner = Side.WATCH, earnedXp = 320)
        assertEquals(320, Progress.stats(prior.copy(history = listOf(a, offline)), t).xp)
    }

    @Test fun masteryTransfersButWeightHistoryRemainsIndependent() {
        val press = session()
        val swap = session(t + day, 100.0, ex.copy(id = "other"))
        val stats = Progress.stats(State(history = listOf(swap, press)), t + day)
        assertEquals(14, stats.mastery.getValue(Move.PRESS))
        assertTrue(stats.skills.first().score!! < 60)
        assertNull(stats.skills.last().score)
    }

    @Test fun rustHasBoundariesAndRecoversWithoutErasingHistory() {
        val state = State(Profile(startLevel = 20), history = listOf(session()))
        val earned = Progress.stats(state, t).xp
        for ((gap, percent) in mapOf(14 to 0, 15 to 2, 21 to 2, 22 to 4, 30 to 4, 31 to 7, 60 to 7, 61 to 10, 365 to 10)) {
            val stats = Progress.stats(state, t + gap * day)
            assertEquals(earned * percent / 100, stats.locked)
            assertEquals(earned, stats.locked + stats.xp)
            assertEquals(20, stats.peak)
            assertTrue(stats.badges.first().unlocked)
        }
        val first = state.copy(history = state.history + session(t + 62 * day))
        assertEquals(earned / 20, Progress.stats(first, t + 62 * day).locked)
        val second = first.copy(history = first.history + session(t + 64 * day))
        assertEquals(0, Progress.stats(second, t + 64 * day).locked)
        assertTrue(Progress.stats(second, t + 64 * day).badges.single { it.title == "Новая волна" }.unlocked)
    }

    @Test fun pauseExcludesOnlyOverlappingDays() {
        val state = State(history = listOf(session()), breaks = listOf(Break(t + day * 10, t + day * 50), Break(t + day * 40)))
        val paused = Progress.stats(state, t + 120 * day)
        assertEquals(0, paused.locked)
        assertTrue(paused.warning.contains("паузе"))
        assertEquals(1, paused.quests.size)
        val resumed = state.copy(breaks = state.breaks.take(1))
        assertEquals(6, Progress.stats(resumed, t + 55 * day).locked)
    }

    @Test fun restrictionsAndMissingValuesDoNotInventFitness() {
        val check = CheckIn(at = t, vo2 = 30.8, pulse = 62, mobility = mapOf(Muscle.BACK to 2, Muscle.SHOULDERS to 1))
        val state = State(Profile(age = 70, male = true, limits = setOf(Limit.BACK)), checks = listOf(check))
        val stats = Progress.stats(state, t)
        assertEquals(50, stats.skills[1].score)
        assertEquals(50, stats.skills[2].score)
        val restricted = state.copy(profile = Profile(age = 80, male = true, banned = setOf(Move.MOBILITY)))
        assertTrue(Progress.stats(restricted, t).skills.all { it.score == null })
        val trial = State(checks = listOf(CheckIn(t, cardioSeconds = 600), CheckIn(t + day, cardioSeconds = 500)))
        assertNull(Progress.stats(trial, t).skills[1].score)
        assertEquals(60, Progress.stats(trial, t + day).skills[1].score)
    }

    @Test fun recommendationsExpireAndDoNotFarmXp() {
        val hour = day / 24
        val state = State(history = listOf(session()), effects = listOf(Effect("water", t, "later"), Effect("meal", t, "skip")))
        assertTrue(Progress.stats(state, t).cards.isEmpty())
        assertEquals("water", Progress.stats(state, t + hour).cards.single().id)
        val done = state.copy(effects = state.effects + List(3) { Effect("water", t + hour, "done") })
        assertTrue(Progress.stats(done, t + hour).cards.single().active)
        assertEquals(310, Progress.stats(done, t + hour).xp)
        assertTrue(Progress.stats(done, t + 8 * hour).cards.isEmpty())
    }
}
