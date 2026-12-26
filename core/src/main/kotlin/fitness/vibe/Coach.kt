package fitness.vibe

import fitness.vibe.Gear.*
import fitness.vibe.Move.*
import fitness.vibe.Muscle.*
import kotlin.math.floor
import kotlin.math.round

/** Gym rules v2. The clock is supplied by the session owner on both platforms. */
object Coach {
    private const val HOUR = 3_600_000L
    private const val DAY = 24 * HOUR
    private const val WEEK = 7 * DAY
    private const val RETURN = 14 * DAY
    private const val MAX_INCREASE = 0.10
    private const val MIN_REPS = 8
    private const val MAX_REPS = 12

    val catalog = listOf(
        Exercise("machine_press", "Жим в тренажёре", PRESS, CHEST, MACHINE,
            "Рукояти на уровне груди. Прижми спину и плавно выжми вперёд.", 2.5),
        Exercise("db_press", "Жим гантелей лёжа", PRESS, CHEST, DUMBBELL,
            "Стопы на полу, лопатки на скамье. Подними гантели над грудью и плавно опусти.", 1.0,
            extra = setOf(BENCH), perHand = true),
        Exercise("bar_press", "Жим штанги лёжа", PRESS, CHEST, BAR,
            "Нужны страховка и подходящая стойка. Медленно опусти гриф к груди и выжми без отскока.",
            2.5, extra = setOf(BENCH)),
        Exercise("wall_press", "Отжимания от стены", PRESS, CHEST, BODY,
            "Ладони на стене на уровне груди. Сохраняя прямую линию тела, согни и выпрями руки."),
        Exercise("shoulder_press", "Жим вверх в тренажёре", OVERHEAD, SHOULDERS, MACHINE,
            "Прижми спину, начни с уровня плеч. Плавно подними рукояти без прогиба.", 2.5),
        Exercise("db_overhead", "Жим гантелей сидя", OVERHEAD, SHOULDERS, DUMBBELL,
            "Сядь с опорой под спиной. Подними гантели от плеч, сохраняя корпус неподвижным.",
            1.0, extra = setOf(BENCH), perHand = true),
        Exercise("row", "Тяга блока сидя", ROW, BACK, CABLE,
            "Тяни рукоять к нижним рёбрам, ведя локти назад. Не раскачивайся.", 2.5),
        Exercise("db_row", "Тяга гантели с опорой", ROW, BACK, DUMBBELL,
            "Упрись рукой в скамью. Тяни локоть к тазу без поворота корпуса. Повтори каждой рукой.",
            1.0, extra = setOf(BENCH), perHand = true),
        Exercise("pulldown", "Тяга верхнего блока", PULL, BACK, CABLE,
            "Зафиксируй бёдра, тяни рукоять к верху груди. Медленно распрями руки.", 2.5),
        Exercise("lever_pull", "Рычажная тяга сверху", PULL, BACK, MACHINE,
            "Отрегулируй сиденье. Тяни локти вниз, не отклоняясь назад.", 2.5),
        Exercise("leg_press", "Жим ногами", SQUAT, LEGS, MACHINE,
            "Стопы целиком на платформе. Согни колени без отрыва таза и плавно выжми.", 5.0),
        Exercise("squat", "Присед без веса", SQUAT, LEGS, BODY,
            "Согни ноги, отводя таз назад. Колени в направлении носков, пятки на полу."),
        Exercise("goblet", "Присед с гантелью", SQUAT, LEGS, DUMBBELL,
            "Удерживай одну гантель у груди. Опускайся до комфортной глубины с опорой на всю стопу.", 1.0),
        Exercise("hip_hinge", "Отведение таза в наклоне", HINGE, GLUTES, BODY,
            "Слегка согни колени. Отводи таз назад с ровной спиной и плавно вернись."),
        Exercise("rdl", "Румынская тяга с гантелями", HINGE, GLUTES, DUMBBELL,
            "Отводи таз назад, веди гантели вдоль ног. Остановись до округления спины.", 1.0, perHand = true),
        Exercise("db_curl", "Сгибание рук с гантелями", CURL, ARMS, DUMBBELL,
            "Локти держи у корпуса. Согни обе руки без раскачки и медленно опусти.", 1.0, perHand = true),
        Exercise("cable_curl", "Сгибание рук на блоке", CURL, ARMS, CABLE,
            "Тяни нижнюю рукоять к плечам, оставляя локти на месте.", 2.5),
        Exercise("pushdown", "Разгибание на блоке", EXTEND, ARMS, CABLE,
            "Прижми локти к бокам. Разогни руки вниз и подконтрольно вернись.", 2.5),
        Exercise("triceps", "Разгибание в тренажёре", EXTEND, ARMS, MACHINE,
            "Совмести локти с осью тренажёра. Плавно распрями руки, не поднимая плеч.", 2.5),
        Exercise("dead_bug", "Мёртвый жук", Move.CORE, Muscle.CORE, BODY,
            "Лёжа на спине, попеременно опускай противоположные руку и ногу без прогиба. Считай обе стороны."),
        Exercise("bird_dog", "Птица-собака", Move.CORE, Muscle.CORE, BODY,
            "На четвереньках вытягивай противоположные руку и ногу по очереди. Сохраняй таз ровным."),
        Exercise("hold", "Удержание гантелей", GRIP, FOREARMS, DUMBBELL,
            "Стой ровно с гантелями вдоль тела. Дыши свободно, опусти до утомления хвата.", 1.0,
            timed = true, perHand = true),
        Exercise("squeeze", "Сжатие эспандера", GRIP, FOREARMS, BAND,
            "Плавно сожми кистевой эспандер, затем ослабь хват. Повтори каждой рукой."),
        Exercise("bike", "Велотренажёр", CARDIO, LEGS, BIKE,
            "Настрой сиденье, оставив колено чуть согнутым внизу. Сохраняй разговорный темп.", timed = true),
        Exercise("walk", "Ходьба на дорожке", CARDIO, LEGS, TREADMILL,
            "Закрепи страховочную клипсу. Начни медленно, сохраняя возможность говорить.", timed = true),
        Exercise("circles", "Круги плечами", MOBILITY, SHOULDERS, BODY,
            "Расслабь руки и медленно опиши плечами небольшие круги в обе стороны.", timed = true),
        Exercise("slides", "Скольжения у стены", MOBILITY, SHOULDERS, BODY,
            "Мягко веди предплечья вдоль стены вверх и вниз, не выгибая спину.", timed = true),
        Exercise("ankle", "Перекаты стоп сидя", MOBILITY, LEGS, BENCH,
            "Сидя на скамье, плавно чередуй опору на пятки и носки.", timed = true),
        Exercise("ankle_circles", "Круги стопой", MOBILITY, LEGS, BENCH,
            "Сидя, слегка приподними одну стопу и медленно вращай. В середине смени ногу.", timed = true)
    )

    fun allowed(p: Profile, e: Exercise) = e.id !in p.blocked && e.move !in p.banned &&
        e.gear in p.gear && p.gear.containsAll(e.extra)

    /** Suggestions only. The profile stores the user's confirmed exclusions separately. */
    fun suggestions(limits: Set<Limit>): Set<Move> = limits.flatMapTo(mutableSetOf()) {
        when (it) {
            Limit.BACK -> listOf(HINGE, SQUAT, OVERHEAD)
            Limit.JOINTS -> listOf(SQUAT, OVERHEAD, PRESS)
            Limit.FEET -> listOf(SQUAT, CARDIO)
            Limit.HEART, Limit.BREATH -> listOf(CARDIO, GRIP, SQUAT, HINGE)
            Limit.INJURY, Limit.OTHER -> emptyList()
        }
    }

    private val CheckIn.lowEnergy get() = tired || (sleep != null && sleep < 6.0)
    private val Log.strained get() = !goodForm || (rir != null && rir <= 1)

    /** All dates refer to performed work. A skipped day never resets a break. */
    internal class Context(val s: State, val now: Long) {
        val p = s.profile
        val check = s.check(now)
        val options = (catalog + s.custom).distinctBy { it.id }.filter {
            allowed(p, it) && it.id !in s.active?.excluded.orEmpty()
        }
        val history = s.history.filter { it.started <= now && it.ended <= now }.sortedByDescending { it.started }
        val work = history.flatMap { it.work }.filter { it.at <= now }
        val week = work.filter { now - it.at < WEEK }
        val returning = work.isNotEmpty() && work.none { now - it.at < RETURN }
        // Anchor to real activity. A long break restarts calibration, even during a frozen XP streak.
        private val anchor = run {
            var start = now
            for (at in work.map { it.at }.sortedDescending()) {
                if (start - at >= RETURN) break
                start = at
            }
            start
        }
        val firstWeek = now - anchor < WEEK
        val cycleWeek = ((now - anchor) / WEEK % 4).toInt() + 1
        val building = cycleWeek == 2 || cycleWeek == 3
        val fatigued = history.filter { it.work.isNotEmpty() && now - it.started < WEEK }
            .take(2).count { session -> session.work.count { it.strained } * 2 >= session.work.size } == 2
        val gentle = returning || check.lowEnergy || fatigued || p.limits.isNotEmpty()
        val hold = !building || gentle || p.goal == Goal.MAINTAIN
        val recovery = Muscle.entries.associateWith { estimate(work, s, it, now) }

        fun ready(e: Exercise): Boolean {
            if (recovery.getValue(e.muscle).first >= 2) return false
            val sore = check.sore
            return when (e.move) {
                PRESS, OVERHEAD -> SHOULDERS !in sore && ARMS !in sore
                ROW, PULL -> ARMS !in sore && FOREARMS !in sore
                SQUAT, HINGE -> LEGS !in sore && GLUTES !in sore && BACK !in sore
                else -> true
            }
        }

        // Lower scores win. Preferences never override exclusions.
        fun preference(e: Exercise): Int {
            val known = work.count { it.exercise.id == e.id }.coerceAtMost(3)
            val skipped = history.firstOrNull()?.logs?.any { it.exercise.id == e.id && !it.done } == true
            return (if (e.id in p.favorites) -20 else 0) + (if (e.gear == p.preferred) -10 else 0) -
                known + (if (skipped) 5 else 0) + (if (e.gear == BAR && known == 0) 4 else 0)
        }

        fun selection(): List<Exercise> {
            val ready = options.filter { ready(it) && week.count { log -> log.exercise.muscle == it.muscle } < 10 }
            if (s.template.isNotEmpty()) return s.template.distinct().mapNotNull(ready.associateBy { it.id }::get)
            val main = listOf(SQUAT, PRESS, ROW, HINGE, PULL, OVERHEAD, Move.CORE)
            val rotation = (history.count { it.work.isNotEmpty() } / p.days.coerceIn(1, 7)) % 3
            fun score(e: Exercise): Int {
                val goal = when (p.goal) {
                    Goal.FLEX -> e.move == MOBILITY
                    Goal.ENDURANCE, Goal.WEIGHT -> e.move == CARDIO
                    else -> false
                }
                val previous = week.count { it.exercise.move == e.move && it.exercise.muscle == e.muscle }
                val order = when {
                    goal -> -15
                    e.move in main -> main.indexOf(e.move)
                    else -> 9 + (e.move.ordinal + rotation) % 3
                }
                return order + previous * 4 + if (e.id in p.favorites) -3 else 0
            }
            return ready.sortedBy(::preference).distinctBy { it.move to it.muscle }.sortedBy(::score)
                .distinctBy { it.muscle }
        }

        fun lastSession(e: Exercise) = history.firstOrNull { it.work.any { log -> log.exercise.id == e.id } }

        fun practice(e: Exercise): Boolean {
            if (gentle || cycleWeek != 3 || e.timed || p.goal !in listOf(Goal.STRENGTH, Goal.MUSCLE)) return false
            val last = lastSession(e) ?: return false
            val sets = last.work.filter { it.exercise.id == e.id }
            return sets.size == 2 && last.plan.count { it.phase == Phase.WORK && it.exercise.id == e.id } == 2 &&
                work.count { it.exercise.id == e.id } >= 4 &&
                sets.all { now - it.at in 0 until RETURN && it.reps >= MIN_REPS && it.kg == sets.first().kg &&
                    it.goodForm && (it.rir ?: 0) >= 2 && (e.step == 0.0 || it.kg > 0) }
        }

        fun prescription(e: Exercise): Slot {
            val last = lastSession(e)
            val sets = last?.work.orEmpty().filter { it.exercise.id == e.id }
            val fresh = sets.isEmpty() || sets.none { now - it.at in 0 until RETURN }
            val light = gentle || fresh || firstWeek
            val rest = when {
                e.timed -> 30
                p.goal == Goal.STRENGTH -> 150
                e.move in listOf(SQUAT, PRESS, ROW, HINGE, OVERHEAD, PULL) -> 120
                else -> 75
            }
            val note = when {
                returning -> "После перерыва начни заново с лёгкого варианта."
                gentle -> "Облегчённое занятие. Оставь большой запас сил."
                fresh || firstWeek -> "Калибровка. Выбери лёгкую нагрузку с запасом 4 повтора."
                else -> "Оставь 2–3 повтора в запасе."
            }
            if (e.timed) {
                val target = when (e.move) {
                    CARDIO -> when {
                        light -> 180
                        p.goal == Goal.ENDURANCE -> 600
                        else -> 300
                    }
                    GRIP -> if (light) 10 else 20
                    else -> if (light) 30 else 45
                }
                val previous = sets.minOfOrNull { it.reps }
                val seconds = when {
                    fresh || previous == null -> target
                    sets.any { it.strained } -> minOf(target, maxOf(1, previous * 3 / 4))
                    hold || e.move != CARDIO -> minOf(target, previous)
                    else -> minOf(target, previous + 30)
                }
                val kg = if (e.step > 0 && !light && !sets.any { it.strained }) sets.minOf { it.kg } else 0.0
                return Slot(e, seconds, kg, rest, note = "Комфортный темп. Остановись до утомления.")
            }
            if (fresh || returning) return Slot(e, MIN_REPS, rest = rest, note = note)
            val step = increment(p, e)
            val recent = history.mapNotNull { a ->
                val best = a.work.filter { it.exercise.id == e.id && it.goodForm && it.kg > 0 }
                    .maxWithOrNull(compareBy({ it.kg }, { it.reps })) ?: return@mapNotNull null
                a.started to (best.kg to best.reps)
            }.take(4)
            val plateau = recent.size == 4 && recent.first().first - recent.last().first >= 3 * WEEK &&
                recent.map { it.second }.distinct().size == 1 && p.goal != Goal.MAINTAIN
            val kg = aligned(sets.minOf { it.kg }, step)
            val reps = sets.minOf { it.reps }.coerceIn(MIN_REPS, MAX_REPS)
            val complete = last!!.plan.count { it.phase == Phase.WORK && it.exercise.id == e.id } == sets.size
            val confident = complete && sets.all { it.goodForm && (it.rir ?: 0) >= 2 && it.kg == kg }
            return when {
                gentle || sets.any { it.strained || it.reps < MIN_REPS } ->
                    Slot(e, minOf(MIN_REPS, sets.minOf { it.reps }), aligned(kg - step, step), rest,
                        note = if (gentle) note else "В прошлый раз было трудно. Снизь нагрузку.")
                plateau && !confident -> Slot(e, MIN_REPS, kg, rest,
                    note = "Четыре занятия без изменений. Проверь технику и восстановление. Можно выбрать замену.")
                practice(e) -> Slot(e, reps, kg, rest, note = "Знакомое движение с запасом. Сохрани вес и технику.")
                hold -> Slot(e, reps, kg, rest, note = note)
                !confident -> Slot(e, reps, kg, rest, note = when {
                    !complete -> "В прошлый раз выполнена часть плана. Оставим вес прежним."
                    sets.any { it.rir == null } -> "Без оценки запаса прибавки нет. Отметь, как прошёл подход."
                    else -> "Закрепи одинаковый комфортный вес во всех подходах."
                })
                reps < MAX_REPS -> Slot(e, minOf(MAX_REPS, reps + 2), kg, rest,
                    note = "Запас был во всех подходах. Если удобно, добавь повторы.")
                step > 0 && step <= kg * MAX_INCREASE ->
                    Slot(e, MIN_REPS, aligned(kg + step, step), rest, note = "Попробуй один шаг веса, если комфортно.")
                else -> Slot(e, reps, kg, rest,
                    note = if (step > 0 && kg > 0) "Следующий шаг веса слишком велик. Закрепи технику." else note)
            }
        }
    }

    private fun increment(p: Profile, e: Exercise): Double = if (e.step <= 0) 0.0 else
        p.steps[e.gear]?.takeIf { it.isFinite() && it > 0 } ?: e.step

    private fun aligned(kg: Double, step: Double): Double {
        if (step <= 0 || !kg.isFinite() || kg <= 0) return 0.0
        return round(floor(kg / step + 1e-8) * step * 1000) / 1000
    }

    fun plan(s: State, now: Long): List<Slot> = plan(Context(s, now))

    internal fun plan(ctx: Context): List<Slot> {
        val s = ctx.s
        if (s.away || s.profile.age < 18) return emptyList()
        val p = s.profile
        val budget = p.minutes.coerceIn(0, 180) * 60
        val bookend = minOf(300, budget / 4)
        var left = budget - 2 * bookend
        val slots = mutableListOf<Slot>()
        val limit = when {
            ctx.gentle -> 3
            s.template.isNotEmpty() -> 8
            ctx.firstWeek -> 4
            else -> (8 - p.days).coerceIn(4, 7)
        }
        for (e in ctx.selection().take(limit)) {
            val base = ctx.prescription(e)
            val count = when {
                e.timed || ctx.gentle || ctx.work.none { it.exercise.id == e.id && ctx.now - it.at < RETURN } -> 1
                ctx.practice(e) -> 3
                ctx.cycleWeek == 4 -> 1
                else -> 2
            }
            val available = 10 - ctx.week.count { it.exercise.muscle == e.muscle } -
                slots.count { it.exercise.muscle == e.muscle }
            val seconds = if (e.timed) base.reps else 45
            repeat(minOf(count, available.coerceAtLeast(0))) {
                if (left >= seconds + base.rest) {
                    slots += base.copy(id = uid())
                    left -= seconds + base.rest
                }
            }
        }
        if (slots.isEmpty()) return emptyList()
        val zones = slots.map { it.exercise.muscle.title.lowercase() }.distinct().joinToString()
        fun transition(e: Exercise, warm: Boolean): Slot {
            val cue = if (warm) "Начни спокойно. Мягко разомни зоны ($zones) и повтори движения плана без отягощения."
                else "Плавно снижай темп. Расслабь нагруженные мышцы ($zones), дыши спокойно."
            val task = e.copy(id = (if (warm) "warm_" else "cool_") + e.id,
                name = if (warm) "Разминка" else "Заминка", cue = cue, timed = true, step = 0.0, perHand = false,
                exampleId = null)
            return Slot(task, bookend, rest = 0, phase = if (warm) Phase.WARMUP else Phase.COOL, note = cue)
        }
        return listOf(transition(slots.first().exercise, true)) + slots + transition(slots.last().exercise, false)
    }

    fun alternatives(s: State, now: Long): List<Exercise> {
        val current = s.active?.current?.takeIf { it.phase == Phase.WORK }?.exercise ?: return emptyList()
        val ctx = Context(s, now)
        return ctx.options.filter {
            it.id != current.id && it.move == current.move && it.muscle == current.muscle && ctx.ready(it)
        }.sortedBy(ctx::preference)
    }

    fun replace(s: State, e: Exercise, now: Long): List<Slot> {
        val a = s.active ?: return emptyList()
        val current = a.current ?: return a.plan
        if (e !in alternatives(s, now)) return a.plan
        val ctx = Context(s, now)
        val base = ctx.prescription(e)
        val trial = ctx.work.none { it.exercise.id == e.id && now - it.at < RETURN }
        var used = false
        val next = a.plan.drop(a.logs.size).mapNotNull { slot ->
            if (slot.phase != Phase.WORK || slot.exercise.id != current.exercise.id) slot
            else if (used && (trial || e.timed)) null
            else {
                used = true
                base.copy(id = slot.id)
            }
        }
        return a.plan.take(a.logs.size) + next
    }

    fun adapt(s: State, now: Long): List<Slot> {
        val a = s.active ?: return emptyList()
        val log = a.logs.lastOrNull() ?: return a.plan
        val p = s.profile
        val e = log.exercise
        val step = increment(p, e)
        val shorten = a.work.takeLast(2).count { it.strained } == 2
        val increase = log.rir != null && log.rir >= 4 && !e.timed &&
            Context(s, now).let { !it.hold && !it.practice(e) }
        val next = a.plan.drop(a.logs.size).mapNotNull { slot ->
            when {
                !allowed(p, slot.exercise) || slot.exercise.id in a.excluded -> null
                slot.phase != Phase.WORK || !log.work -> slot
                shorten -> null
                slot.exercise.move == e.move && (log.rir == 0 || !log.goodForm) -> null
                slot.exercise.id != e.id -> slot
                log.strained || log.reps < slot.reps -> slot.copy(
                    reps = minOf(slot.reps, log.reps).coerceAtLeast(1),
                    kg = aligned(minOf(slot.kg, log.kg) - step, step),
                    note = "Снизь нагрузку. Можно завершить упражнение.")
                else -> slot.copy(kg = aligned(log.kg, step),
                    reps = if (increase)
                        minOf(MAX_REPS, slot.reps + 1) else slot.reps)
            }
        }
        return a.plan.take(a.logs.size) + next
    }

    fun recovery(s: State, m: Muscle, now: Long): Pair<Int, String> =
        estimate(s.history.flatMap { it.work }.filter { it.at <= now }, s, m, now)

    private fun estimate(work: List<Log>, s: State, m: Muscle, now: Long): Pair<Int, String> {
        val check = s.check(now)
        if (m in check.sore) return 2 to "Есть болезненность. Оцени самочувствие перед следующим занятием."
        val logs = work.filter { it.exercise.muscle == m }
        val last = logs.maxByOrNull { it.at } ?: return 0 to "Пока нет выполненных подходов"
        val recent = logs.filter { last.at - it.at < DAY }
        val seen = logs.count { it.exercise.id == last.exercise.id && last.at - it.at >= DAY }
        val lowSleep = s.history.any { session ->
            session.check.lowEnergy && session.work.any { it.id == last.id }
        }
        val oftenSore = s.checks.count { now - it.at in 0..(2 * WEEK) && m in it.sore } >= 2
        val base = if (recent.all { it.exercise.move in listOf(MOBILITY, CARDIO) }) 12 else 24
        val early = base + (if (seen < 3) 6 else 0) + (if (recent.size > 3) 6 else 0) +
            (if (recent.any { it.strained }) 12 else 0) +
            (if (lowSleep || check.lowEnergy || oftenSore) 12 else 0)
        val late = early + 12
        val elapsed = ((now - last.at) / HOUR).toInt()
        if (elapsed >= late) return 1 to "Вероятно восстановлено · ориентир $early–$late ч после нагрузки"
        val window = "ещё около ${maxOf(0, early - elapsed)}–${late - elapsed} ч"
        return if (elapsed < early / 2) 3 to "Недавняя нагрузка · $window"
            else 2 to "Восстановление · $window"
    }
}
