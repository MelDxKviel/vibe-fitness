package fitness.vibe

import org.junit.Assert.*
import org.junit.Test

class MergeTest {
    private val watch = Session(1, emptyList(), owner = Side.WATCH)
    private val phone = State(profile = Profile(name = "Телефон"), revision = 2)

    @Test fun outOfOrderAndRepeatedDelivery() {
        val newer = watch.copy(rev = 3)
        val local = phone.copy(active = newer)
        assertEquals(local, mergeReplica(local, State(active = watch), Side.PHONE, 0))
        val finish = State(history = listOf(newer.copy(ended = 11, rev = 4)),
            effects = listOf(Effect("water", 12, "done")))
        val merged = mergeReplica(local, finish, Side.PHONE, 0)
        assertNull(merged.active)
        assertEquals(1, merged.history.size)
        assertEquals(phone.profile, merged.profile)
        assertEquals(merged, mergeReplica(merged, finish, Side.PHONE, 0))
        assertEquals(merged, mergeReplica(merged, local, Side.PHONE, 0))
    }

    @Test fun commandBoundToSessionOwnerAndRevision() {
        val command = Command(watch.id, 1, Action(Kind.DONE))
        val s = State(active = watch)
        assertTrue(command.appliesTo(s, Side.WATCH))
        assertFalse(command.appliesTo(s, Side.PHONE))
        assertFalse(command.appliesTo(s.copy(active = watch.copy(rev = 2)), Side.WATCH))
        assertFalse(command.appliesTo(s.copy(active = watch.copy(id = uid())), Side.WATCH))
        assertFalse(command.appliesTo(State(), Side.WATCH))
    }

    @Test fun twoOfflineStartsKeepBothResults() {
        val a = Session(2, emptyList())
        val first = phone.copy(active = a)
        val second = State(active = watch)
        assertEquals(a, mergeReplica(first, second, Side.PHONE, 0).active)
        assertEquals(watch, mergeReplica(second, first, Side.WATCH, 0).active)
        val result = mergeReplica(phone.copy(history = listOf(a.copy(ended = 4))),
            State(history = listOf(watch.copy(ended = 3))), Side.PHONE, 0)
        assertEquals(listOf(watch.id, a.id), result.history.map { it.id })
    }

    @Test fun deletesAndResetDominateStalePackets() {
        val old = State(history = listOf(watch.copy(ended = 2)), revision = 1)
        val deleted = phone.copy(deleted = setOf(watch.id))
        assertTrue(mergeReplica(deleted, old, Side.PHONE, 0).history.isEmpty())
        assertTrue(mergeReplica(old, deleted, Side.WATCH, 0).history.isEmpty())
        val reset = State(epoch = uid(), revision = 3)
        assertEquals(reset, mergeReplica(old, reset, Side.WATCH, 1))
        assertEquals(reset, mergeReplica(reset, old, Side.WATCH, 3))
        assertEquals(reset, mergeReplica(reset, old, Side.PHONE, 0))
        assertEquals(reset, mergeReplica(reset, phone.copy(version = 99), Side.WATCH, 0))
    }

    @Test fun watchPainIsNotLostButCanLaterBeClearedOnPhone() {
        val e = Exercise("push", "Жим", Move.PRESS, Muscle.CHEST, Gear.BODY, "")
        val log = Log(Slot(e, 8), 3, skip = "Боль")
        val profile = Profile(blocked = setOf(e.id), banned = setOf(e.move))
        val edits = listOf(PreferenceEdit(log.id, e.id, banned = e.move),
            PreferenceEdit(uid(), "old", favorite = "new"), PreferenceEdit(uid(), "blocked"))
        val remote = State(profile, active = watch.copy(logs = listOf(log), rev = 2, preferences = edits))
        val merged = mergeReplica(phone, remote, Side.PHONE, 0)
        assertTrue(e.move in merged.profile.banned)
        assertTrue(e.id in merged.profile.blocked)
        assertTrue("new" in merged.profile.favorites)
        assertTrue("blocked" in merged.profile.blocked)
        assertEquals(merged, mergeReplica(merged, remote, Side.PHONE, 0))
        val cleared = merged.copy(profile = phone.profile)
        assertEquals(cleared, mergeReplica(cleared, remote, Side.PHONE, 0))
    }
}
