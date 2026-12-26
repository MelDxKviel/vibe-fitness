package fitness.vibe

import java.time.Instant
import java.time.ZoneId
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class Stats(
    val level: Int, val peak: Int, val xp: Int, val within: Int, val need: Int,
    val locked: Int, val warning: String, val mastery: Map<Move, Int>, val skills: List<Skill>,
    val perks: List<Perk>, val badges: List<Badge>, val quests: List<String>, val cards: List<CardInfo>
)
data class Skill(val title: String, val score: Int?, val detail: String)
data class Perk(val id: String, val title: String, val skill: String, val required: Int, val score: Int)
data class Badge(val title: String, val detail: String, val unlocked: Boolean)
data class CardInfo(val id: String, val title: String, val detail: String, val active: Boolean)

/** Pure projections. Earned session XP is journalled once and never repriced here. */
object Progress {
    const val VERSION = 1
    private const val HOUR = 3_600_000L
    private const val DAY = 24 * HOUR
    private val ranks = listOf("Новичок", "Начинающий", "Подготовленный", "Спортивный",
        "Атлетичный", "Опытный атлет", "Продвинутый атлет", "Продвинутый атлет", "Элита", "Элита", "Легенда")

    fun title(level: Int) = ranks[level.coerceIn(0, 100) / 10]
    fun mastery(days: Int) = (10 * sqrt(days.coerceAtLeast(0).toDouble())).toInt().coerceAtMost(100)
    fun masteryTitle(level: Int) = when {
        level >= 100 -> "Мастер"
        level >= 75 -> "Эксперт"
        level >= 50 -> "Опытный"
        level >= 25 -> "Ученик"
        level >= 10 -> "Новичок"
        else -> "Необученный"
    }

    fun recommendLevel(months: Int, days: Int, gapDays: Int): Int {
        val activity = when (gapDays) { in 0..14 -> 1.0; in 15..60 -> 0.8; else -> 0.6 }
        return (sqrt(months.coerceAtLeast(0).toDouble()) * 6 * days.coerceIn(0, 3) / 3 * activity)
            .toInt().coerceAtMost(80)
    }

    private fun threshold(l: Int) = 250 * l + 10 * l * (l - 1)
    private fun level(xp: Int) = (100 downTo 0).first { xp >= threshold(it) }
    private fun date(time: Long) = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate()
    private fun Session.date() = date(ended)
    private fun Session.valid() = work.distinctBy { it.slot.id }.filter { it.goodForm }
    private fun State.records(now: Long) = history.asSequence()
        .filter { it.ended in 1..now && it.work.isNotEmpty() }.distinctBy { it.id }.sortedBy { it.ended }.toList()

    /** A day has one reward budget, independent of weights, retries and extra volume. */
    fun award(s: State, finished: Session): Int {
        val plan = finished.plan.filter { it.phase == Phase.WORK }.associateBy { it.id }
        if (plan.isEmpty() || s.history.any { it.id == finished.id }) return 0
        val logs = finished.valid().filter { it.slot.id in plan }
        if (logs.isEmpty()) return 0
        val day = finished.date()
        val monday = day.minusDays(day.dayOfWeek.value - 1L)
        val previous = s.records(finished.ended)
        val days = previous.filter { it.earnedXp > 0 }.map { it.date() }.toSet()
        if (day in days || days.count { it >= monday } >= s.profile.days.coerceIn(1, 7)) return 0
        val base = 250 * logs.size / plan.size
        if (logs.size < plan.size) return base
        val regular = if (days.any { it >= monday }) 20 else 0
        val past = previous.flatMap { it.valid() }.groupBy { it.exercise.id }
        val progress = logs.any { log ->
            val prior = past[log.exercise.id]
            prior == null || (!log.exercise.timed && log.rir != null && log.rir >= 2 &&
                log.kg == log.slot.kg && log.reps >= log.slot.reps &&
                prior.none { it.kg >= log.slot.kg && it.reps >= log.slot.reps })
        }
        return base + 30 + regular + if (progress || days.size + 1 in listOf(10, 100)) 20 else 0
    }

    private fun inactiveDays(from: Long, until: Long, breaks: List<Break>): Long {
        var cursor = from
        var elapsed = 0L
        for (pause in breaks.sortedBy { it.start }) {
            val end = if (pause.end == 0L) until else minOf(until, pause.end)
            if (pause.start >= until || end <= cursor || end <= pause.start) continue
            elapsed += (pause.start - cursor).coerceAtLeast(0)
            cursor = end
        }
        return (elapsed + until - cursor).coerceAtLeast(0) / DAY
    }

    private data class Rust(val xp: Int, val locked: Int, val warning: String, val returned: Boolean)

    private fun rust(s: State, records: List<Session>, now: Long): Rust {
        var earned = threshold(s.profile.startLevel.coerceIn(0, 100))
        var last: Long? = null
        var locked = 0
        var cameBack = false
        val recovery = s.effects.filter {
            it.action == "done" && it.at <= now && it.id in setOf("water", "meal", "rest")
        }.sortedBy { it.at }.distinctBy { date(it.at) }
        var index = 0
        fun addBonus(until: Long) {
            while (index < recovery.size && recovery[index].at <= until) {
                earned += 10
                index++
            }
        }
        fun decay(days: Long): Int = earned * when {
            days >= 61 -> 10
            days >= 31 -> 7
            days >= 22 -> 4
            days >= 15 -> 2
            else -> 0
        } / 100
        var credited = 0
        for (session in records) {
            addBonus(session.ended)
            last?.let { before ->
                if (date(before) != session.date()) {
                    credited = 0
                    val gap = inactiveDays(before, session.ended, s.breaks)
                    if (gap >= 15) cameBack = true
                    locked = if (gap >= 22) decay(gap) / 2 else 0
                }
            }
            // Both devices may independently finish a session while offline.
            earned += (session.earnedXp - credited).coerceAtLeast(0)
            credited = maxOf(credited, session.earnedXp)
            last = session.ended
        }
        addBonus(now)
        val days = last?.let { inactiveDays(it, now, s.breaks) } ?: 0L
        locked = maxOf(locked, decay(days))
        val message = when {
            s.away -> "Ржавчина на паузе · ${s.breaks.last().reason}"
            locked > 0 -> "Ржавчина · ${locked} XP вернутся за " +
                if (days >= 22) "два занятия" else "одно занятие"
            days in 12..14 -> "Через ${15 - days} дн. часть XP временно заблокируется"
            else -> ""
        }
        return Rust(earned - locked, locked, message, cameBack)
    }

    private fun Double.score() = roundToInt().coerceIn(0, 100)

    private fun strength(records: List<Session>, mass: Double): Skill {
        val weighted = records.flatMap { it.valid() }.filter {
            it.kg > 0 && it.kg.isFinite() && !it.exercise.timed &&
                it.exercise.move !in listOf(Move.MOBILITY, Move.CARDIO)
        }.groupBy { it.exercise.id }
        if (weighted.isEmpty() || mass <= 0) return Skill("Сила", null, "Добавьте рабочий вес и повторения.")
        fun Log.index() = kg * (1 + minOf(reps, 12) / 30.0) / mass
        val scores = weighted.values.map { logs ->
            val best = logs.groupBy { date(it.at) }.values.map { day -> day.maxOf { it.index() } }
            val relative = best.last()
            60 * relative / (relative + 0.6) + 60 * (relative / best.first() - 1)
        }
        val log = weighted.values.flatten().maxBy { it.at }
        return Skill("Сила", scores.average().score(),
            "Оценка по рабочему весу относительно массы тела ($mass кг) и динамике каждого упражнения. " +
                "${log.exercise.name} · ${log.kg} кг × ${log.reps}. Вариантов: ${scores.size}.")
    }

    private fun endurance(p: Profile, checks: List<CheckIn>): Skill {
        val vo2 = checks.mapNotNull { it.vo2 }.lastOrNull { it.isFinite() && it > 0 }
        val times = checks.mapNotNull { it.cardioSeconds }.filter { it > 0 }
        val pulse = checks.mapNotNull { it.pulse }.lastOrNull { it > 0 }
        val scores = mutableListOf<Double>()
        val details = mutableListOf<String>()
        if (vo2 != null) {
            details += "VO₂max $vo2 мл/кг/мин"
            if (p.age in 20..79 && p.male != null) {
                val reference = (if (p.male) 30.8 else 25.0) / 0.91.pow(7 - p.age / 10)
                scores += 50 * vo2 / reference
                details += "ориентир по возрасту и полу ≈ ${reference.roundToInt()} для 50 баллов"
            }
        }
        if (times.isNotEmpty()) details += "контрольное время ${times.last()} с"
        if (times.size >= 2) {
            scores += 50.0 * times.first() / times.last()
            details += "старт ${times.first()} с на той же дистанции"
        }
        if (pulse != null) details += "пульс $pulse уд/мин для справки"
        if (scores.isEmpty()) details += "Для оценки нужны два замера одной дистанции или VO₂max с возрастом 20–79 и полом."
        return Skill("Выносливость", scores.takeIf { it.isNotEmpty() }?.average()?.score(), details.joinToString(" · "))
    }

    fun mobilityTests(p: Profile): Map<Muscle, String> {
        if (Move.MOBILITY in p.banned || p.limits.any { it in setOf(Limit.INJURY, Limit.JOINTS, Limit.HEART, Limit.BREATH, Limit.OTHER) })
            return emptyMap()
        return buildMap {
            if (Limit.BACK !in p.limits) put(Muscle.BACK, "Наклон вперёд")
            put(Muscle.SHOULDERS, "Подвижность плеч")
            if (Limit.FEET !in p.limits) {
                put(Muscle.LEGS, "Подвижность голеностопа")
                if (Limit.BACK !in p.limits && Move.SQUAT !in p.banned) put(Muscle.GLUTES, "Присед")
            }
        }
    }

    private fun flexibility(p: Profile, checks: List<CheckIn>): Skill {
        val tests = mobilityTests(p)
        val values = tests.keys.mapNotNull { muscle ->
            checks.asReversed().firstNotNullOfOrNull { it.mobility[muscle]?.takeIf { grade -> grade in 0..2 } }
        }
        val detail = when {
            tests.isEmpty() -> "Пробы исключены по ограничениям."
            values.isEmpty() -> "Оцените комфортную амплитуду в доступных пробах."
            else -> "Доступные пробы · ${values.size} из ${tests.size}. Сумма ${values.sum()} из ${2 * values.size}. " +
                "Оценка приблизительная."
        }
        return Skill("Гибкость", values.takeIf { it.isNotEmpty() }?.let { (50 * it.average()).score() }, detail)
    }

    private fun perks(skills: List<Skill>): List<Perk> {
        val names = listOf(
            listOf("Пакеты с покупками", "Тяжёлый рюкзак", "Переезд"),
            listOf("Долгая прогулка", "Пятый этаж", "Дальний маршрут"),
            listOf("Завязать шнурки", "Верхняя полка", "Свобода движений")
        )
        return skills.flatMapIndexed { i, skill ->
            names[i].mapIndexed { j, name -> Perk("p$i-$j", name, skill.title, 25 * (j + 1), skill.score ?: 0) }
        }
    }

    private fun cards(s: State, records: List<Session>, checks: List<CheckIn>, now: Long): List<CardInfo> = buildList {
        fun suggest(id: String, trigger: Long, hours: Int, title: String, detail: String) {
            if (now - trigger !in 0 until hours * HOUR) return
            val mark = s.effects.filter { it.id == id && it.at in trigger..now }.maxByOrNull { it.at }
            if (mark?.action == "skip" || (mark?.action == "later" && now - mark.at < HOUR)) return
            add(CardInfo(id, title, "$detail · $hours ч от события", mark?.action == "done"))
        }
        records.lastOrNull()?.let { session ->
            suggest("water", session.ended, 8, "Восполнение жидкости", "После занятия ориентируйтесь на жажду")
            if (session.work.any { it.exercise.move !in setOf(Move.CARDIO, Move.MOBILITY) })
                suggest("meal", session.ended, 6, "Белковая поддержка", "Если пора поесть, включите в приём пищи привычный источник белка")
        }
        val fatigue = checks.lastOrNull()?.takeIf { it.tired }?.at
        val shortSleep = checks.lastOrNull { !it.daily }?.takeIf { (it.sleep ?: 8.0) < 7 }?.at
        listOfNotNull(fatigue, shortSleep).maxOrNull()?.let { at ->
            suggest("rest", at, 24, "Полноценный отдых", "При усталости выделите время на отдых")
        }
        if (records.filter { now - it.ended < 7 * DAY }.distinctBy { it.date() }.size >= 2)
            add(CardInfo("rhythm", "В ритме", "Два тренировочных дня за последние семь дней", true))
    }

    fun stats(s: State, now: Long): Stats {
        val records = s.records(now)
        val checks = s.checks.filter { it.at <= now }.sortedBy { it.at }
        val rust = rust(s, records, now)
        val current = level(rust.xp)
        val atCap = current == 100
        val practice = mutableMapOf<Move, MutableSet<java.time.LocalDate>>()
        for (session in records) {
            val date = session.date()
            for (log in session.valid()) practice.getOrPut(log.exercise.move) { mutableSetOf() }.add(date)
        }
        val mastery = Move.entries.associateWith { move ->
            mastery(practice[move].orEmpty().size)
        }
        val p = s.profile
        val weight = checks.mapNotNull { it.weight }.lastOrNull { it > 0 && it.isFinite() } ?: p.weight
        val skills = listOf(strength(records, weight), endurance(p, checks), flexibility(p, checks))
        val days = records.map { it.date() }.toSet()
        val today = date(now)
        val monday = today.minusDays(today.dayOfWeek.value - 1L)
        val goal = p.days.coerceIn(1, 7)
        val week = days.count { it >= monday }
        val season = today.withMonth(1 + 3 * ((today.monthValue - 1) / 3)).withDayOfMonth(1)
        val weeks = days.filter { it >= season }.distinctBy { it.minusDays(it.dayOfWeek.value - 1L) }.size
        val savedBadges = records.flatMap { it.unlocked }.toSet()
        val badges = listOf(
            Badge("Первые шаги", "Первое занятие", days.isNotEmpty()),
            Badge("Своя десятка", "10 тренировочных дней", days.size >= 10),
            Badge("Новый навык", "Мастерство движения 25", mastery.values.any { it >= 25 }),
            Badge("Новая волна", "Вернуться после перерыва в 15 дней", rust.returned),
            Badge("Сотня", "100 тренировочных дней", days.size >= 100),
            Badge("Легенда", "Достичь 100 уровня", rust.xp + rust.locked >= threshold(100))
        ).map { if (it.title in savedBadges) it.copy(unlocked = true) else it }
        val quests = if (s.away || (Coach.catalog + s.custom).none { Coach.allowed(p, it) })
            listOf("Пауза · уделите время восстановлению")
        else listOf(
            when {
                today in days -> "Сегодня · работа записана, время отдыха"
                week >= goal || s.check(now).tired -> "Сегодня · восстановление"
                else -> "Сегодня · следуйте плану, если готовы"
            },
            "Неделя · ${week.coerceAtMost(goal)} из $goal тренировочных дней",
            "Сезон · ${weeks.coerceAtMost(6)} из 6 активных недель"
        )
        return Stats(current, level(rust.xp + rust.locked), rust.xp,
            if (atCap) 1 else rust.xp - threshold(current),
            if (atCap) 1 else threshold(current + 1) - threshold(current),
            rust.locked, rust.warning, mastery, skills, perks(skills), badges, quests, cards(s, records, checks, now))
    }
}
