package fitness.vibe

import kotlinx.serialization.json.Json

/** Validate a whole snapshot before allowing it to replace a live database. */
fun validateBackup(text: String): State {
    val s = Json.decodeFromString<State>(text)
    val p = s.profile
    require(s.version == 1 && s.epoch.isNotBlank() && p.name.isNotBlank())
    require(s.revision in 0..Long.MAX_VALUE / 2)
    require(p.age in 18..120 && p.days in 1..7 && p.minutes in 15..180 && p.weight in 20.0..500.0)
    require(p.startLevel in 0..100 && p.steps.values.all { it in 0.01..100.0 })
    require(s.settings.hour in 0..23 && s.settings.theme in 0..2)
    require(s.look.outfit in -1..2 && s.look.scene in -1..3)
    require(s.custom.all { it.step in 0.0..100.0 && it.name.isNotBlank() })
    val sessions = s.history + listOfNotNull(s.active)
    require(sessions.distinctBy { it.id }.size == sessions.size)
    require(s.history.all { it.ended >= it.started && it.ended > 0 })
    s.active?.let { require(it.ended == 0L && it.current != null) }
    sessions.forEach { a ->
        require(a.started > 0 && a.earnedXp in 0..1000 && a.logs.size <= a.plan.size)
        require(a.timerSeconds in 0..7200 && a.timerUntil >= 0)
        if (a.timerSeconds != 0 || a.timerUntil != 0L)
            require(a.ended == 0L && a.current?.exercise?.timed == true && a.timerSeconds > 0 && a.restUntil == 0L)
        require(a.plan.size <= 500 && a.plan.all { it.reps in 1..7200 && it.kg in 0.0..999.0 && it.rest in 0..3600 })
        require(a.logs.all { it.kg in 0.0..999.0 && it.reps in 0..7200 })
    }
    Progress.stats(s,System.currentTimeMillis())
    return s
}
