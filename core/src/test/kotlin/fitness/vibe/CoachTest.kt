package fitness.vibe

import org.junit.Assert.*
import org.junit.Test

class CoachTest {
    private val day = 86_400_000L
    private val now = 100 * day
    private val press = Coach.catalog.first { it.id == "machine_press" }
    private val dumbbells = Coach.catalog.first { it.id == "db_press" }
    private val manual = State(template = listOf(press.id))
    private fun State.tasks() = Coach.plan(this, now).filter { it.phase == Phase.WORK }

    private fun session(days: Int, reps: Int = 12, rir: Int? = 3, skip: Boolean = false): Session {
        val at = now - days * day
        val slots = List(2) { Slot(press, reps, 25.0) }
        return Session(at, slots, ended = at, logs = slots.mapIndexed { i, slot ->
            Log(slot, at, rir = rir, skip = if (skip && i == 1) "Пропуск" else null)
        })
    }

    @Test fun noLevelOrEquipmentShortcut() {
        val first = Coach.plan(State(profile = Profile(startLevel = 100)), now)
        assertTrue(first.size >= 3 && first.all { it.kg == 0.0 })
        assertEquals(first.size, first.distinctBy { it.id }.size)
        assertEquals(Phase.WARMUP, first.first().phase)
        assertEquals(Phase.COOL, first.last().phase)
        assertTrue(State(profile = Profile(gear = emptySet())).tasks().isEmpty())
        assertFalse(Coach.allowed(Profile(gear = setOf(Gear.DUMBBELL)), dumbbells))
        assertTrue(manual.copy(profile = Profile(blocked = setOf(press.id))).tasks().isEmpty())
        assertTrue(manual.copy(profile = Profile(banned = setOf(Move.PRESS))).tasks().isEmpty())
        assertTrue(manual.copy(breaks = listOf(Break(now))).tasks().isEmpty())
    }

    @Test fun progressionRequiresAllSetsAtAnAppropriateLoad() {
        fun next(last: Session, step: Double = 2.5) = manual.copy(
            profile = Profile(steps = mapOf(Gear.MACHINE to step)),
            history = listOf(session(10), last)).tasks().first()
        assertEquals(10, next(session(3, reps = 8)).reps)
        assertEquals(27.5, next(session(3)).kg, 0.0)
        assertEquals(8, next(session(3)).reps)
        assertEquals(25.0, next(session(3), 5.0).kg, 0.0)
        assertEquals(25.0, next(session(3, rir = null)).kg, 0.0)
        assertEquals(25.0, next(session(3, skip = true)).kg, 0.0)
        assertEquals(22.5, next(session(3, rir = 1)).kg, 0.0)
        assertEquals(25.0, manual.copy(history = listOf(session(3))).tasks().first().kg, 0.0)
        assertEquals(0.0, manual.copy(history = listOf(session(16))).tasks().single().kg, 0.0)
    }

    @Test fun estimatesReflectRealWorkAndSymptoms() {
        fun status(s: State) = Coach.recovery(s, Muscle.CHEST, now).first
        val recent = session(0)
        assertEquals(0, status(manual.copy(history = listOf(recent.copy(logs = emptyList())))))
        assertEquals(3, status(manual.copy(history = listOf(recent))))
        assertTrue(manual.copy(history = listOf(recent)).tasks().isEmpty())
        assertEquals(2, status(manual.copy(history = listOf(session(1)))))
        assertEquals(1, status(manual.copy(history = listOf(session(3)))))
        assertTrue(manual.copy(checks = listOf(CheckIn(now, sore = setOf(Muscle.CHEST)))).tasks().isEmpty())
        assertTrue(manual.copy(history = listOf(session(2, rir = 0))).tasks().isEmpty())
    }

    @Test fun substituteKeepsFactsAndDoesNotTransferWeight() {
        val a = session(3)
        val active = Session(now, a.plan + Slot(press, 10), logs = a.logs.take(1))
        val s = State(active = active, history = listOf(a))
        val plan = Coach.replace(s, dumbbells, now)
        assertEquals(a.plan.first(), plan.first())
        assertEquals(2, plan.size)
        assertEquals(dumbbells, plan.last().exercise)
        assertEquals(0.0, plan.last().kg, 0.0)
        assertEquals(active.plan, Coach.replace(s.copy(active = active.copy(excluded = setOf(dumbbells.id))), dumbbells, now))
        assertTrue(Coach.alternatives(s.copy(profile = Profile(banned = setOf(Move.PRESS))), now).isEmpty())
    }

    @Test fun strainReducesRemainingLoad() {
        val a = session(0)
        fun after(rir: Int) = Coach.adapt(State(active = a.copy(logs = listOf(a.logs.first().copy(rir = rir)))), now)
        assertEquals(22.5, after(1).last().kg, 0.0)
        assertEquals(a.plan.take(1), after(0))
    }

    @Test fun goalsAndBudget() {
        val plan = Coach.plan(State(profile = Profile(minutes = 15, goal = Goal.ENDURANCE)), now)
        assertEquals(Move.CARDIO, plan[1].exercise.move)
        assertTrue(plan.sumOf { (if (it.exercise.timed) it.reps else 45) + it.rest } <= 15 * 60)
    }

    @Test fun fourWeekCycleUsesCompletedWorkAndSeparatesLoadFromVolume() {
        val strength = manual.copy(profile = Profile(goal = Goal.STRENGTH))
        val weeks = (1..4).map { count ->
            strength.copy(history = List(count) { session(3 + 7 * it) }.reversed())
        }
        weeks.forEachIndexed { index, state ->
            assertTrue(coachBrief(state, now).phase.startsWith("${index + 1}/4"))
        }
        assertEquals(27.5, weeks[1].tasks().first().kg, 0.0)
        assertEquals(3, weeks[2].tasks().size)
        assertTrue(weeks[2].tasks().all { it.kg == 25.0 && it.reps == 12 })
        assertEquals(25.0, weeks[3].tasks().single().kg, 0.0)
        val unconfirmed = weeks[2].copy(history = listOf(session(17), session(10), session(3, rir = null)))
        assertTrue(unconfirmed.tasks().size < 3)
    }

    @Test fun longBreakResetsCycleEvenAfterFirstReturn() {
        val before = manual.copy(history = listOf(session(40), session(25)))
        assertTrue(coachBrief(before, now).phase.contains("Возвращение"))
        val resumed = before.copy(history = before.history + session(3))
        assertTrue(coachBrief(resumed, now).phase.contains("Калибровка"))
        assertEquals(25.0, resumed.tasks().first().kg, 0.0)
    }

    @Test fun briefExplainsOnlyEligibleMovementsAndActualWork() {
        val state = manual.copy(history = listOf(session(3, skip = true)))
        val brief = coachBrief(state, now)
        assertTrue(brief.canTrain)
        assertTrue(brief.goal.contains(press.name))
        assertTrue(brief.comparisons.getValue(press.id).contains("12 повт. · 25 кг"))
        val blocked = coachBrief(state.copy(profile = Profile(banned = setOf(Move.PRESS))), now)
        assertFalse(blocked.canTrain)
        assertTrue(blocked.comparisons.isEmpty())
        val sore = coachBrief(state.copy(checks = listOf(CheckIn(now, sore = setOf(Muscle.CHEST)))), now)
        assertFalse(sore.canTrain)
        assertTrue(sore.reasons.any { it.contains("грудь") })
    }

    @Test fun poorSleepOverridesProgressionAndShortSetsStayShort() {
        val tired = manual.copy(history = listOf(session(10), session(3)), checks = listOf(CheckIn(now, sleep = 5.0)))
        assertTrue(coachBrief(tired, now).reasons.any { it.contains("Сон 5 ч") })
        assertEquals(22.5, tired.tasks().single().kg, 0.0)
        assertTrue(tired.copy(history = listOf(session(3, reps = 5))).tasks().single().reps <= 5)
    }

    @Test fun cardioGrowsInSmallSteps() {
        val bike = Coach.catalog.first { it.id == "bike" }
        val slot = Slot(bike, 180)
        val sessions = listOf(10, 3).map { days ->
            val at = now - days * day
            Session(at, listOf(slot), logs = listOf(Log(slot, at)), ended = at)
        }
        val s = State(profile = Profile(goal = Goal.ENDURANCE), history = sessions, template = listOf(bike.id))
        assertEquals(210, s.tasks().single().reps)
    }
}
