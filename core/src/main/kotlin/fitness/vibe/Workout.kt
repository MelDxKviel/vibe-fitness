package fitness.vibe

/** All workout transitions go through the owner. Transport checks expected revision first. */
fun reduce(s: State, action: Action, side: Side, now: Long): State {
    if (s.profile.name.isBlank()) return s
    if (action.kind == Kind.EFFECT) {
        if (action.option !in setOf("done", "skip", "later") || s.effects.any { it.key == action.id }) return s
        if (Progress.stats(s, now).cards.none { it.id == action.value && !it.active }) return s
        return s.copy(effects = s.effects + Effect(action.value, now, action.option, action.id))
    }
    if (action.kind == Kind.START) {
        if (s.active != null || s.away || s.history.any { it.id == action.id } || action.id in s.deleted) return s
        val plan = Coach.plan(s, now)
        if (plan.none { it.phase == Phase.WORK } || plan.any {
                it.phase == Phase.WORK && !Coach.allowed(s.profile, it.exercise)
            }) return s
        return s.copy(active = Session(now, plan, side, id = action.id, check = s.check(now)))
    }
    val a = s.active ?: return s
    if (a.owner != side || a.logs.any { it.id == action.id }) return s
    val current = a.current ?: return s
    val e = current.exercise
    fun finish(base: State, session: Session, reason: String): State {
        val ended = session.copy(ended = now, stop = reason, rev = a.rev + 1,
            timerSeconds = 0, timerUntil = 0, restUntil = 0, pausedAt = 0, pausedMs = session.pausedMs +
                if (session.pausedAt > 0) (now - session.pausedAt).coerceAtLeast(0) else 0)
        val result = ended.copy(earnedXp = Progress.award(base, ended), balanceVersion = Progress.VERSION)
        val snapshot = Progress.stats(base.copy(history = base.history + result,active = null),now)
        val recorded = result.copy(levelAfter = snapshot.level,
            unlocked = snapshot.badges.filter { it.unlocked }.map { it.title }.toSet())
        return base.copy(history = base.history + recorded, active = null)
    }
    fun save(base: State, session: Session, reason: String = ""): State {
        if (session.current == null) return finish(base, session, reason)
        return base.copy(active = session.copy(rev = a.rev + 1))
    }

    when (action.kind) {
        Kind.PAIN -> if (action.value == "previous" && a.logs.lastOrNull()?.work == true) {
            val log = a.logs.last()
            val edit = PreferenceEdit(action.id, log.exercise.id, banned = log.exercise.move)
            val next = a.copy(logs = a.logs.dropLast(1) + log.copy(goodForm = false),
                preferences = a.preferences + edit)
            return finish(s.copy(profile = edit.applyTo(s.profile)), next, "Боль после подхода")
        }
        Kind.FINISH -> return finish(s, a, action.value.ifBlank { "Досрочно" })
        Kind.ALERT -> return finish(s, a, "Плохое самочувствие")
        Kind.PAUSE -> {
            val pause = (now - a.pausedAt).coerceAtLeast(0)
            return save(s, if (a.pausedAt == 0L) a.copy(pausedAt = now)
                else a.copy(pausedAt = 0, pausedMs = a.pausedMs + pause,
                    timerUntil = if (a.timerUntil > a.pausedAt) a.timerUntil + pause else a.timerUntil,
                    restUntil = if (a.restUntil > a.pausedAt) a.restUntil + pause else 0))
        }
        Kind.REST_END -> return if (a.pausedAt == 0L) save(s, a.copy(restUntil = 0)) else s
        else -> Unit
    }
    if (action.kind != Kind.PAIN && (a.pausedAt > 0 || a.restUntil > now)) return s
    if (action.kind == Kind.TIMER) {
        val seconds = action.reps ?: return s
        if (!e.timed || seconds !in 0..7200) return s
        if (seconds == 0) return if (a.timerUntil == 0L) s else save(s, a.copy(timerUntil = 0))
        if (a.timerUntil > 0L) return s
        return save(s, a.copy(timerSeconds = seconds, timerUntil = now + seconds * 1000L, restUntil = 0))
    }
    if (action.kind == Kind.SWAP) {
        val other = Coach.alternatives(s, now).find { it.id == action.value } ?: return s
        if (other.id in a.excluded || !Coach.allowed(s.profile, other)) return s
        val plan = Coach.replace(s, other, now)
        if (plan.getOrNull(a.logs.size)?.exercise?.id != other.id) return s
        val edit = when (action.option) {
            "favorite" -> PreferenceEdit(action.id, e.id, favorite = other.id)
            "block" -> PreferenceEdit(action.id, e.id)
            else -> null
        }
        val profile = edit?.applyTo(s.profile) ?: s.profile
        val excluded = if (action.option in listOf("session", "block")) a.excluded + e.id else a.excluded
        return save(s.copy(profile = profile), a.copy(plan = plan, excluded = excluded, timerSeconds = 0, timerUntil = 0,
            preferences = a.preferences + listOfNotNull(edit)))
    }
    val pain = action.kind == Kind.PAIN
    val skip = when (action.kind) {
        Kind.SKIP, Kind.SKIP_EXERCISE -> action.value.ifBlank { "Пропуск" }
        Kind.PAIN -> "Боль"
        Kind.DONE -> null
        else -> return s
    }
    val reps = action.reps ?: a.timerSeconds.takeIf { it > 0 } ?: current.reps
    val kg = if (e.step > 0) action.kg ?: current.kg else 0.0
    if (skip == null && (reps !in 1..(if (e.timed) 7200 else 200) || kg !in 0.0..999.0 ||
                action.rir?.let { it !in 0..4 } == true || !Coach.allowed(s.profile, e) && current.phase == Phase.WORK)) return s
    val log = Log(current, now, if (skip == null) reps else 0, if (skip == null) kg else 0.0,
        action.rir, action.goodForm, skip, action.id)
    val raw = a.copy(logs = a.logs + log, restUntil = 0, timerUntil = 0, timerSeconds = 0)
    if (pain || action.kind == Kind.SKIP_EXERCISE) {
        val blockedId = e.id.removePrefix("warm_").removePrefix("cool_")
        val edit = if (pain) PreferenceEdit(action.id, blockedId, banned = e.move) else null
        val base = if (edit != null) s.copy(profile = edit.applyTo(s.profile)) else s
        // Keep skipped slots in the denominator. A skip must never complete a quest.
        val removed = a.plan.drop(raw.logs.size).filter {
            if (pain) it.exercise.move == e.move || it.exercise.muscle == e.muscle
            else it.exercise.id == e.id
        }
        val remaining = a.plan.drop(raw.logs.size) - removed.toSet()
        val reordered = a.plan.take(raw.logs.size) + removed + remaining
        val next = raw.copy(plan = reordered, preferences = a.preferences + listOfNotNull(edit),
            logs = raw.logs + removed.map { Log(it, now, 0, 0.0, skip = skip) },
            excluded = a.excluded + blockedId)
        if (pain && remaining.none { it.phase == Phase.WORK }) return finish(base, next, "Боль")
        return save(base, next, if (pain) "Боль" else "")
    }
    val adapted = if (current.phase == Phase.WORK) Coach.adapt(s.copy(active = raw), now) else raw.plan
    val rest = if (log.work && current.rest > 0) now + current.rest * 1000L else 0
    return save(s, raw.copy(plan = adapted, restUntil = rest))
}

fun Session.duration(now: Long) =
    (((ended.takeIf { it > 0 } ?: pausedAt.takeIf { it > 0 } ?: now) - started - pausedMs) / 1000).coerceAtLeast(0)

fun Session.timerLeft(now: Long): Long =
    ((timerUntil - (pausedAt.takeIf { it > 0 } ?: now) + 999) / 1000).coerceIn(0, timerSeconds.toLong())

fun Session.position(): String {
    val index = logs.size
    val groups = plan.indices.filter { it == 0 || plan[it - 1].exercise.id != plan[it].exercise.id ||
        plan[it - 1].phase != plan[it].phase }
    if (current == null) return "Готово"
    val i = groups.indexOfLast { it <= index }
    val count = (groups.getOrNull(i + 1) ?: plan.size) - groups[i]
    return "Этап ${i+1}/${groups.size}  ·  Подход ${index-groups[i]+1}/$count"
}
