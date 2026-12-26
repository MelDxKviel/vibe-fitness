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
    val replica = if (watch) local else incoming
    val deleted = phone.deleted
    // Only the phone edits archived logs. A watch can add offline results, but
    // cannot replace an archived correction, even by echoing a higher revision.
    val history = phone.history.filter { it.ended > 0L }.associateBy { it.id }.toMutableMap()
    for (session in replica.history) {
        if (session.ended <= 0L || session.id in history || (!watch && session.owner != Side.WATCH)) continue
        if (phone.active?.owner == Side.PHONE && phone.active.id == session.id) continue
        history[session.id] = session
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
    val phoneSessions = (phone.history + listOfNotNull(phone.active)).associateBy { it.id }
    val edits = (replica.history + listOfNotNull(replica.active))
        .filter { it.owner == Side.WATCH && it.id !in deleted }
        .flatMap { session ->
            val known = phoneSessions[session.id]
            if (known != null && (known.owner != Side.WATCH || known.ended > 0L || known.rev >= session.rev))
                return@flatMap emptyList()
            // While two devices lead independent sessions the phone cannot
            // remember the hidden session's edit IDs. Defer favourites until
            // its snapshot is retained, but honour safety restrictions now.
            val retained = watch || session.id == active?.id || session.id in history
            session.preferences.filter { edit ->
                (retained || edit.favorite == null) && known?.preferences?.none { it.id == edit.id } != false
            }
        }
    return phone.copy(
        profile = edits.fold(phone.profile) { profile, edit -> edit.applyTo(profile) },
        revision = local.revision,
        history = history.values.sortedWith(compareBy({ it.started }, { it.id })),
        effects = (phone.effects + replica.effects).distinctBy { it.key }
            .sortedWith(compareBy({ it.at }, { it.key })),
        active = active
    )
}
