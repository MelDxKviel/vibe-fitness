package fitness.vibe

import kotlinx.serialization.Serializable

@Serializable
data class PreferenceEdit(val id: String, val previous: String, val favorite: String? = null, val banned: Move? = null) {
    fun applyTo(p: Profile): Profile = when {
        favorite != null -> p.copy(favorites = p.favorites - previous + favorite)
        banned != null -> p.copy(blocked = p.blocked + previous, banned = p.banned + banned)
        else -> p.copy(blocked = p.blocked + previous)
    }
}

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
    // Keep device-local edits until the phone has seen that specific operation.
    // A later manual profile edit on the phone must be able to clear the restriction.
    val replica = if (watch) local else incoming
    val phoneSessions = (phone.history + listOfNotNull(phone.active)).associateBy { it.id }
    val edits = (replica.history + listOfNotNull(replica.active))
        .filter { it.owner == Side.WATCH && it.id !in deleted }
        .flatMap { session ->
            val known = phoneSessions[session.id]
            if (known != null && known.rev >= session.rev) emptyList()
            else session.preferences.filter { edit ->
                known?.preferences?.none { it.id == edit.id } != false
            }
        }
    return phone.copy(
        profile = edits.fold(phone.profile) { profile, edit -> edit.applyTo(profile) },
        revision = local.revision,
        history = history.values.sortedWith(compareBy({ it.started }, { it.id })),
        effects = (local.effects + incoming.effects).distinctBy { it.key }
            .sortedWith(compareBy({ it.at }, { it.key })),
        active = active
    )
}
