package fitness.vibe

import org.junit.Assert.*
import org.junit.Test

class WorkoutNoticeTest {
    @Test fun remoteRestRecalculatesLocalDeadlineButKeepsAlarmIdentity() {
        val a = Session(10_000, emptyList(), Side.WATCH, restUntil = 80_000, pausedMs = 1000)
        val note = a.notice(1000, 21_000)
        assertEquals(-9000L, note.start)
        assertEquals(60_000L, note.deadline)
        assertTrue(note.rest)
        assertFalse(note.shouldAlert(note.token, 59_999))
        assertTrue(note.shouldAlert(note.token, 60_000))
        assertFalse(note.shouldAlert(null, 60_000))
        assertFalse(note.shouldAlert(note.token, 121_000))
        assertEquals(note.token, a.notice(1000, 20_999).token)
        assertFalse(a.copy(rev = 2).notice(1000, 21_000).shouldAlert(note.token, 60_000))
    }

    @Test fun noStaleAlertAfterPauseResetOrFinish() {
        val a = Session(1000, emptyList(), timerUntil = 4000, timerSeconds = 3)
        val timer = a.notice(1000, 1000)
        assertFalse(timer.rest)
        assertTrue(timer.shouldAlert(timer.token, 4000))
        listOf(a.copy(pausedAt = 3000), a.copy(timerUntil = 0), a.copy(ended = 2500)).forEach {
            val stopped = it.notice(4000, 4000)
            assertNull(stopped.deadline)
            assertFalse(stopped.shouldAlert(timer.token, 4000))
        }
    }
}
