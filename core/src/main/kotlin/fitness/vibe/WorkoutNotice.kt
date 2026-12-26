package fitness.vibe

/** Device-local timestamps for Android's chronometer and alarm manager. */
data class WorkoutNotice(
    val paused: Boolean,
    val start: Long,
    val deadline: Long?,
    val rest: Boolean,
    val token: String?
) {
    fun shouldAlert(armed: String?, now: Long) =
        deadline != null && token != null && token == armed && now - deadline in 0..60_000
}

fun Session.notice(localNow: Long, sessionNow: Long): WorkoutNotice {
    val offset = sessionNow - localNow
    val rest = restUntil > 0
    val end = if (rest) restUntil else timerUntil
    val paused = pausedAt > 0
    val deadline = end.takeIf { it > 0 && !paused && ended == 0L }
    return WorkoutNotice(paused, started + pausedMs - offset, deadline?.minus(offset), rest,
        deadline?.let { "$id/$rev/$it" })
}
