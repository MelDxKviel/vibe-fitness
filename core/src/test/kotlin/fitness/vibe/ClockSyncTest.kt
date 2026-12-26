package fitness.vibe

import org.junit.Assert.*
import org.junit.Test

class ClockSyncTest {
    private val t = 1_710_000_000_000L
    private val signal = ClockSignal("training")
    private val probe = ClockProbe("node", signal, 800)

    @Test fun subtractsOwnerProcessingAndCompensatesBothDirections() {
        for (skew in listOf(15_000L, -60_000L, 0L)) {
            // 50 ms out, 100 ms handling, 50 ms back.
            val reply = signal.copy(ownerTime = t + 150 + skew, processingMs = 100)
            assertEquals(skew, probe.offset("node", reply, 1_000, t + 200))
        }
    }

    @Test fun ignoresStaleMismatchedAndInvalidSamples() {
        val reply = signal.copy(ownerTime = t)
        assertNull(probe.offset("other", reply, 900, t))
        assertNull(probe.offset("node", reply.copy(nonce = uid()), 900, t))
        assertNull(probe.offset("node", reply.copy(sessionId = "other"), 900, t))
        assertNull(probe.offset("node", signal, 900, t))
        assertNull(probe.offset("node", reply, 790, t))
        assertNull(probe.offset("node", reply, 3_900, t))
        assertNull(probe.offset("node", reply.copy(processingMs = 101), 900, t))
        assertNull(probe.offset("node", reply.copy(ownerTime = Long.MAX_VALUE), 900, t))
    }

    @Test fun correctionOnlyFollowsTheLiveReplicaAndPreservesPause() {
        val session = Session(started = t, plan = emptyList(), owner = Side.WATCH, id = signal.sessionId)
        val now = t + 10_000
        val corrected = session.ownerTime(Side.PHONE, now, session.id, 5_000)
        assertEquals(15L, session.duration(corrected))
        assertEquals(4L, session.copy(pausedAt = t + 4_000).duration(corrected))
        assertEquals(now, session.ownerTime(Side.WATCH, now, session.id, 5_000))
        assertEquals(now, session.ownerTime(Side.PHONE, now, "other", 5_000))
        assertEquals(now, session.copy(ended = now).ownerTime(Side.PHONE, now, session.id, 5_000))
    }

    @Test fun ticksFollowTheClosestChangingDigitAfterResume() {
        val session = Session(started = t, pausedMs = 720, plan = emptyList())
        val now = t + 5_500
        assertEquals(220L, session.nextTick(now))
        assertEquals(100L, session.copy(timerUntil = now + 1_100).nextTick(now))
        assertEquals(220L, session.copy(timerUntil = now + 1_000).nextTick(now))
        assertEquals(16L, session.copy(restUntil = now + 1).nextTick(now))
        assertEquals(220L, session.copy(restUntil = now - 1).nextTick(now))
    }
}
