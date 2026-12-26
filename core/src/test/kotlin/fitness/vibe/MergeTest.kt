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

    @Test fun bothOfflineResultsAndRecoveryConvergeWithoutDuplicateXp() {
        val slot = Slot(Coach.catalog.first(), 8)
        val phoneResult = Session(2, listOf(slot), ended = 20, logs = listOf(Log(slot, 19)), earnedXp = 125)
        val watchResult = watch.copy(plan = listOf(slot), ended = 30, rev = 3,
            logs = listOf(Log(slot, 29)), earnedXp = 300)
        val hydration = Effect("water", 32, "done")
        val a = phone.copy(history = listOf(phoneResult), effects = listOf(hydration))
        val b = State(history = listOf(watchResult), effects = listOf(hydration, Effect("meal", 34, "done")))
        val result = mergeReplica(a, b, Side.PHONE, 0)
        val onWatch = mergeReplica(b, a, Side.WATCH, 0)
        assertEquals(result.history, onWatch.history)
        assertEquals(listOf(300, 125), result.history.map { it.earnedXp })
        assertEquals(2, onWatch.effects.size)
        assertEquals(310, Progress.stats(result, 40).xp)
        assertEquals(Progress.stats(result, 40), Progress.stats(onWatch, 40))
        assertEquals(result, mergeReplica(result, onWatch, Side.PHONE, 0))
        assertEquals(onWatch, mergeReplica(onWatch, result, Side.WATCH, a.revision))
    }

    @Test fun archivedCorrectionsAndXpSurviveConflictingWatchCopies() {
        val slot = Slot(Coach.catalog.first(), 8)
        val recorded = watch.copy(plan = listOf(slot), ended = 20, rev = 3,
            logs = listOf(Log(slot, 19)), earnedXp = 250, levelAfter = 1)
        val corrected = recorded.copy(logs = listOf(recorded.logs.single().copy(reps = 10)), rev = 4)
        val archive = phone.copy(history = listOf(corrected))
        val replay = State(history = listOf(recorded.copy(rev = 5, earnedXp = 300)))
        assertEquals(archive, mergeReplica(archive, replay, Side.PHONE, 0))
        val onWatch = mergeReplica(replay, archive, Side.WATCH, 0)
        assertEquals(corrected, onWatch.history.single())
        assertEquals(250, Progress.stats(onWatch, 25).xp)
        val deleted = archive.copy(history = emptyList(), deleted = setOf(recorded.id), revision = 3)
        val afterDeletion = mergeReplica(onWatch, deleted, Side.WATCH, archive.revision)
        assertEquals(0, Progress.stats(afterDeletion, 25).xp)
        assertEquals(afterDeletion, mergeReplica(afterDeletion, archive, Side.WATCH, deleted.revision))
        assertEquals(deleted, mergeReplica(deleted, replay, Side.PHONE, 0))
    }

    @Test fun concurrentWorkoutsDeferFavouritesUntilTheirEditsCanBeAcknowledged() {
        val own = phone.copy(active = Session(2, emptyList()))
        val one = PreferenceEdit(uid(), "a", favorite = "b")
        val two = PreferenceEdit(uid(), "b", favorite = "c")
        val pain = PreferenceEdit(uid(), "squat", banned = Move.SQUAT)
        val older = watch.copy(rev = 2, preferences = listOf(one))
        val latest = watch.copy(rev = 4, preferences = listOf(one, two, pain))
        val partial = mergeReplica(own, State(active = latest), Side.PHONE, 0)
        assertEquals(own.active, partial.active)
        assertTrue(Move.SQUAT in partial.profile.banned)
        assertEquals(partial, mergeReplica(partial, State(active = older), Side.PHONE, 0))
        val finished = State(history = listOf(latest.copy(ended = 25, rev = 5)))
        val merged = mergeReplica(partial, finished, Side.PHONE, 0)
        assertEquals(setOf("c"), merged.profile.favorites)
        assertEquals(merged, mergeReplica(merged, State(active = older), Side.PHONE, 0))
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
