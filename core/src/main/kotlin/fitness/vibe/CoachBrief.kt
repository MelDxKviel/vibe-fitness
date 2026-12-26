package fitness.vibe

import java.util.Locale

data class CoachBrief(
    val title: String, val message: String, val phase: String, val canTrain: Boolean,
    val reasons: List<String>, val goal: String, val comparisons: Map<String, String>
)

/** Reuse the planner's evidence. Read-only, with no XP, health data or UI dependencies required. */
fun coachBrief(s: State, now: Long): CoachBrief {
    val ctx = Coach.Context(s, now)
    val p = s.profile
    val a = s.active
    val plan = a?.plan?.drop(a.logs.size) ?: Coach.plan(ctx)
    val tasks = plan.filter { it.phase == Phase.WORK }
    val next = tasks.firstOrNull()
    val canTrain = a != null || next != null
    val phase = when {
        s.away -> "Перерыв"
        ctx.returning -> "1/4 · Возвращение"
        ctx.firstWeek -> "1/4 · Калибровка"
        ctx.cycleWeek == 1 -> "1/4 · Техника"
        ctx.cycleWeek == 2 -> "2/4 · Прогресс"
        ctx.cycleWeek == 3 -> "3/4 · Практика"
        else -> "4/4 · Закрепление"
    }
    val matching = ctx.options.filter { s.template.isEmpty() || it.id in s.template }
    val recovering = ctx.recovery.filterValues { it.first >= 2 }.keys
    val rested = matching.filter { ctx.ready(it) }
    val recent = ctx.work.filter { now - it.at < 86_400_000L }
    val previous = ctx.history.firstOrNull()
    val safetyStop = previous?.stop == "Плохое самочувствие" && a == null
    val lastLog = a?.logs?.lastOrNull()
    val comparisons = tasks.distinctBy { it.exercise.id }.associate { task ->
        val e = task.exercise
        val last = ctx.history.firstOrNull { it.work.any { log -> log.exercise.id == e.id } }
        val sets = last?.work.orEmpty().filter { it.exercise.id == e.id }
        val details = if (sets.isEmpty()) "Первое знакомство с упражнением" else {
            val units = if (e.timed) " с" else " повт."
            val numbers = sets.joinToString(" / ") { it.reps.toString() }
            val weight = sets.map { it.kg }.distinct().singleOrNull()?.takeIf { it > 0.0 }
            val load = when {
                weight == null -> ""
                s.settings.pounds -> " · %.1f фунт.".format(Locale.ROOT, weight * 2.20462262)
                else -> " · ${weight.toString().removeSuffix(".0")} кг"
            }
            "В прошлый раз · $numbers$units$load"
        }
        e.id to details
    }
    val reasons = buildList {
        when {
            s.away -> add("Игровой прогресс на паузе.")
            safetyStop -> add("Последнее занятие остановлено из-за самочувствия.")
            ctx.returning -> add("Перерыв ${(now - ctx.work.maxOf { it.at }) / 86_400_000L} дн. Вес подбираем заново.")
            ctx.firstWeek -> add("Семь дней на знакомство с нагрузкой. Уровень героя на вес не влияет.")
            ctx.cycleWeek == 4 -> add("Для закрепления оставляем по одному подходу без прибавки.")
            ctx.cycleWeek == 1 -> add("Новый цикл. Сохраняем комфортную нагрузку и проверяем технику.")
            ctx.cycleWeek == 3 -> add("Дополнительный подход возможен только в знакомых движениях для силы или роста мышц.")
            else -> add("Прибавка возможна после всех подходов с хорошей техникой и запасом.")
        }
        if (ctx.check.tired) add("Ты отметил усталость. Сократили объём.")
        ctx.check.sleep?.takeIf { it < 6.0 }?.let { add("Сон ${it.toString().removeSuffix(".0")} ч. Сегодня без прибавок.") }
        if (ctx.fatigued) add("Два тяжёлых занятия подряд. Снижаем нагрузку.")
        if (p.limits.isNotEmpty()) add("Из-за ограничений оставляем максимум три упражнения по одному подходу.")
        if (recovering.isNotEmpty()) add("Отдыхают · " + recovering.joinToString { it.title.lowercase() })
        if (s.template.isNotEmpty()) add("Сохраняем порядок твоего плана. Допуски проверяем перед стартом.")
        if (canTrain) add("${p.goal.title} · ${p.minutes} мин. За неделю выполнено подходов · ${ctx.week.size}.")
    }
    val (title, message) = when {
        a != null && a.pausedAt != 0L -> "Пауза" to "Продолжай только при хорошем самочувствии."
        a != null && lastLog?.skip == "Боль" -> "Движение исключено" to "При боли остановись. Не возвращай упражнение до пересмотра ограничений."
        a != null && lastLog?.work == true && (!lastLog.goodForm || lastLog.rir == 0) ->
            "Снижаем нагрузку" to "Остановили движение. При усталости можно закончить занятие."
        a != null && a.restUntil > now -> "Пауза между подходами" to "Отдохни. Следующий этап · ${a.current?.exercise?.name ?: "завершение"}."
        a != null -> "В работе" to (a.current?.note?.ifBlank { "Сохраняй комфортный темп." } ?: "Занятие завершено.")
        s.away -> "План на паузе" to "Вернись к занятиям через настройки, когда будешь готов."
        p.age < 18 -> "Возраст" to "Программа рассчитана на взрослых."
        safetyStop -> "Сначала самочувствие" to "Перед возвращением проконсультируйся со специалистом. При острых симптомах нужна экстренная помощь."
        matching.isEmpty() -> "Нет доступных упражнений" to "Проверь снаряды и состав плана. Сохрани медицинские ограничения."
        rested.isEmpty() -> "Время восстановиться" to "Запланированные зоны отдыхают. Пропущенную нагрузку восполнять не нужно."
        !canTrain && rested.all { e -> ctx.week.count { it.exercise.muscle == e.muscle } >= 10 } ->
            "Объём недели набран" to "Оставь время на отдых. Позже тренер пересчитает доступный объём."
        !canTrain -> "Мало времени" to "Не хватает времени на работу и отдых. Проверь длительность занятия."
        recent.isNotEmpty() -> "Работа сделана" to "За сутки выполнено подходов · ${recent.size}. Сегодня можно отдохнуть."
        ctx.returning -> "Входим в ритм" to "Короткое занятие без прежних весов. Пропуски не нужно догонять."
        ctx.gentle -> "Лёгкий день" to "Один подход на упражнение. При усталости выбери отдых."
        ctx.firstWeek -> "Ищем свой темп" to "Начни с лёгкого варианта. Отметь, сколько повторов осталось в запасе."
        ctx.cycleWeek == 4 -> "Закрепляем навык" to "Сохрани знакомый темп и вес. На этой неделе объём меньше."
        else -> "Фокус дня" to "${next!!.exercise.name}. ${next.note}"
    }
    val goal = when {
        !canTrain || safetyStop || (recent.isNotEmpty() && a == null) -> "Отдохни и отметь самочувствие перед возвращением."
        next == null -> "Заверши заминку в комфортном темпе."
        next.exercise.timed -> "${next.exercise.name} · до ${next.reps} с в комфортном темпе."
        else -> "${next.exercise.name} · до ${next.reps} повторов с запасом. Остановись при потере техники."
    }
    return CoachBrief(title, message, phase, canTrain, reasons, goal, comparisons)
}
