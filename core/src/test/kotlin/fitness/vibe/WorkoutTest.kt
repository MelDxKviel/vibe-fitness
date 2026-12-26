package fitness.vibe

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class WorkoutTest {
    private val t = 1710000000000L
    private val p = Profile("Лена", created = t)
    private fun start() = reduce(State(p), Action(Kind.START), Side.PHONE, t)
    private fun State.act(kind: Kind, time: Long = t + 2000) = reduce(this, Action(kind), Side.PHONE, time)

    @Test fun timedSlotFollowsOwnerAcrossPauseReopenAndReset() {
        val s = start().copy(epoch = uid())
        val action = Action(Kind.TIMER, reps = 95)
        assertEquals(s, reduce(s, action, Side.WATCH, t))
        val started = reduce(s, action, Side.PHONE, t)
        val timer = requireNotNull(started.active)
        assertEquals(t + 95000, timer.timerUntil)
        assertEquals(95L, timer.timerLeft(t + 999))
        assertEquals(started, reduce(started, action, Side.PHONE, t + 1000))
        val paused = started.act(Kind.PAUSE, t + 2100)
        val restored = validateBackup(Json.encodeToString(paused))
        assertEquals(93L, restored.active!!.timerLeft(t + 150000))
        val resumed = restored.act(Kind.PAUSE, t + 152100)
        val watch = mergeReplica(s, resumed, Side.WATCH, -1)
        assertEquals(1L, watch.active!!.timerLeft(t + 244999))
        assertEquals(0L, watch.active!!.timerLeft(t + 245000))
        assertEquals(0, watch.active!!.logs.size)
        val reset = reduce(resumed, Action(Kind.TIMER, reps = 0), Side.PHONE, t + 245000)
        assertEquals(0L, reset.active!!.timerUntil)
        assertEquals(95, reset.active!!.timerSeconds)
        val next = reset.act(Kind.DONE, t + 250000)
        assertEquals(95, next.active!!.logs.single().reps)
        assertEquals(0, next.active!!.timerSeconds)
        assertEquals(next, reduce(next, action, Side.PHONE, t + 251000))
        assertEquals(0L, started.act(Kind.SKIP).active!!.timerUntil)
        assertEquals(0L, started.act(Kind.FINISH).history.single().timerUntil)
        listOf(-1,7201).forEach { assertEquals(s, reduce(s, action.copy(reps = it), Side.PHONE, t)) }
    }

    @Test fun oldBackupDefaultsToIdleTimerAndNoAlerts() {
        val previous = start().copy(epoch = uid())
        val raw = Json.encodeToString(previous)
        assertFalse(raw.contains("timerUntil"))
        val loaded = validateBackup(raw)
        assertEquals(previous, loaded)
        assertFalse(loaded.settings.workoutNotifications)
        assertEquals(0L, loaded.active!!.timerLeft(t))
    }
    @Test fun completeAndRestore() {
        var s = start()
        val key = s.active!!.id
        for (i in 1..40) {
            val a = s.active ?: break
            val action = Action(if (a.restUntil > t + 1000L * i) Kind.REST_END else Kind.DONE, rir = 2)
            s = reduce(s, action, Side.PHONE, t + 1000L * i)
            s = Json.decodeFromString<State>(Json.encodeToString(s))
        }
        assertNull(s.active)
        val session = s.history.single()
        assertEquals(key, session.id)
        assertTrue(session.earnedXp > 0)
        assertEquals(session.plan.size, session.logs.size)
        assertEquals(s, s.act(Kind.FINISH))
    }
    @Test fun painAndEmergency() {
        val s = start().act(Kind.DONE)
        val e = s.active!!.current!!.exercise
        val next = s.act(Kind.PAIN)
        assertTrue(e.move in next.profile.banned)
        assertTrue(e.id in next.profile.blocked)
        assertTrue(next.active?.current?.exercise?.move != e.move)
        val stopped = next.act(Kind.ALERT)
        assertNull(stopped.active)
        assertEquals(0, stopped.history.single().earnedXp)
        assertTrue(Coach.plan(stopped,t+4000).none { it.exercise.move == e.move })
    }
    @Test fun ownerDuplicateAndPause() {
        val s = start()
        val done = Action(Kind.DONE)
        assertEquals(s,reduce(s,done,Side.WATCH,t))
        val warm = reduce(s,done,Side.PHONE,t)
        assertEquals(warm,reduce(warm,done,Side.PHONE,t))
        val rest = warm.act(Kind.DONE)
        val paused = rest.act(Kind.PAUSE)
        assertEquals(paused,paused.act(Kind.DONE,t+500000))
        val resumed = paused.act(Kind.PAUSE,t+12000)
        assertEquals(rest.active!!.restUntil+10000,resumed.active!!.restUntil)
        assertEquals(10000L,resumed.active!!.pausedMs)
    }
    @Test fun noRewardForSkipping() {
        var s = start()
        repeat(30) { s = s.act(Kind.SKIP_EXERCISE) }
        assertEquals(0, s.history.single().earnedXp)
        assertEquals(0, s.history.single().work.size)
    }
    @Test fun painDuringRestBlocksPreviousNotNext() {
        val s = start().act(Kind.DONE).act(Kind.DONE)
        val previous = s.active!!.work.last().exercise
        val stopped = reduce(s, Action(Kind.PAIN, value = "previous"), Side.PHONE, t + 3000)
        assertNull(stopped.active)
        assertTrue(previous.id in stopped.profile.blocked)
        assertEquals(0, stopped.history.single().earnedXp)
    }
    @Test fun verifyBackupBeforeReplace() {
        val a = start().act(Kind.DONE).act(Kind.DONE).act(Kind.FINISH).copy(epoch = uid())
        val json = Json { encodeDefaults = true }
        val restored = validateBackup(json.encodeToString(a))
        assertEquals(a, restored)
        assertNotNull(restored.history.single().levelAfter)
        assertTrue(restored.history.single().unlocked.isNotEmpty())
        listOf(a.copy(version = 99), a.copy(history = a.history+a.history),
            a.copy(profile = p.copy(age = -1))).forEach { invalid ->
            assertThrows(IllegalArgumentException::class.java) { validateBackup(json.encodeToString(invalid)) }
        }
    }
}
