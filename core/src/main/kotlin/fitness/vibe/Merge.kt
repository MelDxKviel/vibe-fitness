package fitness.vibe

import kotlinx.serialization.Serializable

@Serializable
data class Command(val sessionId: String, val expectedRev: Long, val action: Action) {
    fun appliesTo(state: State, side: Side): Boolean {
        val s = state.active ?: return false
        return s.id == sessionId && s.rev == expectedRev && s.owner == side &&
            action.kind != Kind.START && action.kind != Kind.EFFECT
    }
}

/** Revisions of the phone's profile and revisions of individual sessions are independent. */
fun mergeReplica(local: State, incoming: State, side: Side, knownPhoneRev: Long): State {
    if (incoming.version != local.version) return local
    val watch = side == Side.WATCH
    if (watch && incoming.revision < knownPhoneRev) return local
    if (incoming.epoch != local.epoch) return if (watch) incoming else local
    val phone = if (watch) incoming else local
    val deleted = phone.deleted
    val history = local.history.associateBy { it.id }.toMutableMap()
    for (session in incoming.history) {
        if (session.ended == 0L || (!watch && session.owner != Side.WATCH)) continue
        val old = history[session.id]
        if (old == null || session.rev > old.rev || (watch && session.rev == old.rev)) {
            history[session.id] = session
        }
    }
    history.keys.removeAll(deleted)
    fun Session.open() = id !in history && id !in deleted && ended == 0L
    val current = local.active?.takeIf { it.open() }
    val candidate = incoming.active?.takeIf { it.owner != side && it.open() }
    val active = when {
        current == null -> candidate
        current.owner == side || candidate == null -> current
        current.id != candidate.id -> current
        candidate.rev > current.rev -> candidate
        else -> current
    }
    // Keep device-local pain exclusions until the phone has seen that specific log.
    // A later manual profile edit on the phone must be able to clear the restriction.
    val replica = if (watch) local else incoming
    val phoneSessions = (phone.history + listOfNotNull(phone.active)).associateBy { it.id }
    val pain = (replica.history + listOfNotNull(replica.active))
        .filter { it.owner == Side.WATCH && it.id !in deleted }
        .flatMap { session ->
            val known = phoneSessions[session.id]
            if (known != null && known.rev >= session.rev) emptyList()
            else session.logs.filter { log ->
                log.skip == "Боль" && known?.logs?.none { it.id == log.id } != false
            }
        }
    val blocked = pain.map { it.exercise.id.removePrefix("warm_").removePrefix("cool_") }
        .filter { it in replica.profile.blocked }
    val banned = pain.map { it.exercise.move }.filter { it in replica.profile.banned }
    return phone.copy(
        profile = phone.profile.copy(blocked = phone.profile.blocked + blocked, banned = phone.profile.banned + banned),
        revision = local.revision,
        history = history.values.sortedWith(compareBy({ it.started }, { it.id })),
        effects = (local.effects + incoming.effects).distinctBy { it.key }
            .sortedWith(compareBy({ it.at }, { it.key })),
        active = active
    )
}
