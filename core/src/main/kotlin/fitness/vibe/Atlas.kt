package fitness.vibe

import java.time.Instant
import java.time.ZoneId

data class Best(val log: Log, val previous: Log?, val curve: List<Log>, val weighted: Boolean)
data class ZoneTrail(val last: List<Log>, val days: List<Pair<Long, Int>>, val sets: List<Int>)

object Atlas {
    private fun State.finished() = history.filter { it.ended > 0L }.distinctBy { it.id }.sortedBy { it.ended }
    private fun day(t: Long) = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).toLocalDate()

    /** One best effort per session. A tie keeps the earliest date. */
    fun records(s: State): List<Best> {
        val sessions = s.finished().map { a -> a.work.distinctBy { it.slot.id }.filter { it.goodForm } }
        val logs = sessions.flatten().groupBy { it.exercise.id }
        val byLift = sessions.flatMap { work -> work.groupBy { it.exercise.id }.values }
            .groupBy { it.first().exercise.id }
        return logs.map { (id, entries) ->
            val weighted = entries.any { it.kg > 0 }
            val compare = compareBy<Log> { it.kg }.thenBy { it.reps }
            val curve = byLift.getValue(id).map { it.maxWith(compare) }
            val best = curve.maxWith(compare)
            Best(best, curve.takeWhile { it !== best }.maxWithOrNull(compare), curve, weighted)
        }.sortedByDescending { it.log.at }
    }

    fun trail(s: State, zone: Muscle, now: Long): ZoneTrail {
        val work = s.finished().filter { it.ended <= now }.map { a ->
            a.work.filter { it.at <= now && it.exercise.muscle == zone }.distinctBy { it.slot.id }
        }.filter { it.isNotEmpty() }
        val today = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
        val days = (6 downTo 0).map { ago ->
            val at = if (ago == 0) now else today.toLocalDate().minusDays(ago - 1L)
                .atStartOfDay(today.zone).toInstant().toEpochMilli() - 1
            at to Coach.recovery(s, zone, at).first
        }
        return ZoneTrail(work.lastOrNull().orEmpty(), days, work.takeLast(12).map { it.size })
    }

    fun practice(s: State, move: Move): List<Int> = s.finished().filter { a ->
        a.work.any { it.exercise.move == move && it.goodForm }
    }.distinctBy { day(it.ended) }.indices.map { Progress.mastery(it + 1) }

    fun firstAwards(s: State): Map<String, Long> = buildMap {
        for (a in s.finished()) for (badge in a.unlocked) putIfAbsent(badge, a.ended)
    }
}
