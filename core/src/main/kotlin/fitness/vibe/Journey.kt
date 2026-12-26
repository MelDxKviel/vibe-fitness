package fitness.vibe

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Appearance is independent of the measurements used by the trainer. -1 follows new unlocks. */
@Serializable data class Look(val female: Boolean? = null, val outfit: Int = -1, val scene: Int = -1)

data class Discovery(
    val title: String, val category: String, val icon: String, val have: Int, val need: Int,
    val rule: String, val outfit: Int? = null, val scene: Int? = null
) {
    val unlocked get() = have >= need
    val progress get() = (have.toFloat() / need).coerceIn(0f,1f)
}

data class Journey(
    val weekDays: Int, val weekGoal: Int, val seasonWeeks: Int, val seasonGoal: Int,
    val rank: String, val week: List<Boolean>, val today: Int, val activeWeeks: Int,
    val bestRun: Int, val careDays: Int, val season: String, val seasonEnd: LocalDate,
    val trophies: List<String>, val discoveries: List<Discovery>, val todayCheck: CheckIn?,
    val workedToday: Boolean, val caredToday: Boolean, val previousDays: Int
) {
    val next get() = discoveries.firstOrNull { !it.unlocked }
    fun outfit(selection: Int): Int = pick(selection, discoveries.filter { it.unlocked }.mapNotNull { it.outfit })
    fun scene(selection: Int): Int = pick(selection, discoveries.filter { it.unlocked }.mapNotNull { it.scene })
    private fun pick(selection: Int, options: List<Int>) = when (selection) {
        -1 -> options.maxOrNull() ?: 0
        in options -> selection
        else -> 0
    }
}

private fun Long.dateAt(zone: ZoneId) = Instant.ofEpochMilli(this).atZone(zone).toLocalDate()
private fun LocalDate.monday() = minusDays(dayOfWeek.value - 1L)
private fun LocalDate.seasonIndex() = year * 4 + (monthValue - 1)/3
private val names = listOf("Океан", "Бриз", "Пальмы", "Закат")
private fun seasonLabel(i: Int) = "${names[i%4]} · ${i/4}"

fun journey(s: State, now: Long, zone: ZoneId = ZoneId.systemDefault()): Journey {
    val today = now.dateAt(zone)
    val monday = today.monday()
    val dates = s.history.asSequence().filter { it.ended in 1..now && it.work.isNotEmpty() }
        .distinctBy { it.id }.map { it.ended.dateAt(zone) }.toSet()
    val weeks = dates.map { it.monday() }.distinct().sorted()
    val goal = s.profile.days.coerceIn(1,7)
    val week = (0L..6L).map { monday.plusDays(it) in dates }
    val quarter = today.seasonIndex()
    val seasons = dates.groupBy { it.seasonIndex() }.mapValues { (_, days) -> days.map { it.monday() }.distinct().size }
    val checkIns = s.checks.filter { it.at in 1..now && it.daily }
    val checks = checkIns.map { it.at.dateAt(zone) }.toSet()
    val care = s.effects.filter { it.action == "done" && it.id in setOf("water","meal","rest") && it.at in 1..now }
        .map { it.at.dateAt(zone) }.toSet()
    var best = 0
    var run = 0
    weeks.forEachIndexed { index, weekStart ->
        run = if (index > 0 && weekStart == weeks[index-1].plusWeeks(1)) run + 1 else 1
        best = maxOf(run,best)
    }
    val count = weeks.size
    val seasonalGoal = 6
    val awards = listOf(
        Discovery("Лагуна","Локация","water",dates.size,1,"Первый день с рабочим подходом",scene = 1),
        Discovery("Прибой","Костюм","shoe",maxOf(if (care.isNotEmpty()) 2 else 0,checks.size),2,
            "Выполни рекомендацию или отметь самочувствие в два разных дня",outfit = 1),
        Discovery("Неоновая крыша","Локация","rest",count,3,"Три недели с тренировками",scene = 2),
        Discovery("Над облаками","Локация","star",count,6,"Шесть недель с тренировками",scene = 3),
        Discovery("Золото побережья","Костюм","medal",count,12,"Двенадцать недель с тренировками",outfit = 2),
        Discovery("Легенда залива","Звание","trophy",count,26,"Двадцать шесть активных недель")
    )
    val rank = when {
        count >= 26 -> "Легенда залива"
        count >= 12 -> "Чемпион"
        count >= 6 -> "На высоте"
        count >= 3 -> "Ночной ритм"
        count > 0 -> "На волне"
        else -> "На старте"
    }
    val quarterEnd = today.withDayOfMonth(1).withMonth((quarter % 4)*3 + 1).plusMonths(3).minusDays(1)
    return Journey(week.count { it },goal,seasons[quarter] ?: 0,seasonalGoal,rank,week,
        today.dayOfWeek.value-1,count,best,(checks + care).size,seasonLabel(quarter),quarterEnd,
        seasons.filterValues { it >= seasonalGoal }.keys.sortedDescending().map { seasonLabel(it) },
        awards, checkIns.lastOrNull { it.at.dateAt(zone) == today },today in dates,today in care,
        dates.count { it >= monday.minusWeeks(1) && it < monday })
}

/** Only an explicit tap records a check-in. Never infer that soreness has passed. */
fun checkIn(s: State, now: Long, tired: Boolean, zone: ZoneId = ZoneId.systemDefault()): State {
    if (s.away || s.active != null || s.profile.name.isBlank()) return s
    val today = now.dateAt(zone)
    val check = CheckIn(at = now, tired = tired, daily = true, source = "Самочувствие")
    return s.copy(checks = s.checks.filterNot { it.daily && it.at.dateAt(zone) == today } + check)
}

data class Win(val icon: String, val title: String, val detail: String)
fun wins(s: State, a: Session, now: Long): List<Win> {
    val previousState = s.copy(history = s.history.filterNot { it.id == a.id })
    val old = Progress.stats(previousState,now)
    val stats = Progress.stats(s,now)
    val past = journey(previousState,now)
    val current = journey(s,now)
    return buildList {
        if (stats.level > old.level) add(Win("xp","Уровень ${stats.level}", Progress.title(stats.level)))
        current.discoveries.filter { d -> d.unlocked && past.discoveries.none { it.title == d.title && it.unlocked } }
            .forEach { add(Win(it.icon,it.title,"Награда · ${it.category.lowercase()}")) }
        (current.trophies - past.trophies.toSet()).forEach { add(Win("trophy",it,"Сезонный кубок")) }
        stats.perks.filter { p -> p.score >= p.required && old.perks.none { it.id == p.id && it.score >= p.required } }
            .forEach { add(Win("star",it.title,"Новый перк · ${it.skill}")) }
        stats.badges.filter { b -> b.unlocked && old.badges.none { it.title == b.title && it.unlocked } }
            .forEach { add(Win("medal",it.title,it.detail)) }
        val best = previousState.history.flatMap { it.work }.filter { it.goodForm && it.kg > 0 }
            .groupBy { it.exercise.id }.mapValues { (_, logs) -> logs.maxOf { it.kg } }
        a.work.filter { it.goodForm && it.kg > 0 }.groupBy { it.exercise.id }.forEach { (id, sets) ->
            if (best[id]?.let { previous -> sets.any { it.kg > previous } } == true)
                add(Win("strength",sets.first().exercise.name,"Личный рекорд"))
        }
        stats.mastery.forEach { (move,n) ->
            val start = old.mastery[move] ?: 0
            if (n > start) add(Win("energy",move.title,"Мастерство · $start → $n"))
        }
    }
}
