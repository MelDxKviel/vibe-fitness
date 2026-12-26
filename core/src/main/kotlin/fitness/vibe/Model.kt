package fitness.vibe

import kotlinx.serialization.Serializable
import java.util.UUID

fun uid() = UUID.randomUUID().toString()

enum class Gear(val title: String) {
    MACHINE("Тренажёры"), CABLE("Блоки"), DUMBBELL("Гантели"), BAR("Штанга"),
    BODY("Свой вес"), BENCH("Скамья"), BAND("Эспандер"), BIKE("Велотренажёр"), TREADMILL("Дорожка")
}
enum class Move(val title: String) {
    PRESS("Горизонтальный жим"), OVERHEAD("Вертикальный жим"), ROW("Горизонтальная тяга"),
    PULL("Вертикальная тяга"), SQUAT("Приседания"), HINGE("Тазовый шарнир"), CURL("Сгибание рук"),
    EXTEND("Разгибание рук"), CORE("Стабилизация"), GRIP("Хват"), CARDIO("Кардио"), MOBILITY("Подвижность")
}
enum class Muscle(val title: String) {
    CHEST("Грудь"), BACK("Спина"), SHOULDERS("Плечи"), ARMS("Руки"), FOREARMS("Предплечья"),
    CORE("Корпус"), LEGS("Ноги"), GLUTES("Ягодицы")
}
enum class Goal(val title: String) {
    FIT("Общая подготовка"), MAINTAIN("Поддержание формы"), MUSCLE("Рост мышц"),
    STRENGTH("Сила"), WEIGHT("Снижение веса"), ENDURANCE("Выносливость"), FLEX("Гибкость")
}
enum class Limit(val title: String) {
    BACK("Спина и позвоночник"), JOINTS("Суставы"), FEET("Стопы"), HEART("Сердце и сосуды"),
    BREATH("Дыхание"), INJURY("После травмы"), OTHER("Другие ограничения")
}
enum class Phase { WARMUP, WORK, COOL }
enum class Side { PHONE, WATCH }

@Serializable data class Exercise(
    val id: String, val name: String, val move: Move, val muscle: Muscle, val gear: Gear,
    val cue: String, val step: Double = 0.0, val timed: Boolean = false,
    val extra: Set<Gear> = emptySet(), val perHand: Boolean = false,
    val exampleId: String? = null
)
@Serializable data class Profile(
    val name: String = "", val age: Int = 30, val male: Boolean? = null, val height: Int = 175,
    val weight: Double = 70.0, val fat: Double? = null, val experienceMonths: Int = 0,
    val goal: Goal = Goal.FIT, val days: Int = 3, val minutes: Int = 45, val startLevel: Int = 0,
    val gear: Set<Gear> = Gear.entries.toSet(), val preferred: Gear? = null,
    val limits: Set<Limit> = emptySet(), val blocked: Set<String> = emptySet(),
    val banned: Set<Move> = emptySet(), val favorites: Set<String> = emptySet(),
    val steps: Map<Gear, Double> = emptyMap(), val created: Long = 0L
)
@Serializable data class CheckIn(
    val at: Long = 0, val sleep: Double? = null, val tired: Boolean = false,
    val sore: Set<Muscle> = emptySet(), val vo2: Double? = null, val pulse: Int? = null,
    val mobility: Map<Muscle, Int> = emptyMap(), val weight: Double? = null,
    val steps: Long? = null, val distanceKm: Double? = null, val calories: Double? = null,
    val fat: Double? = null, val workouts: Int? = null, val stages: String = "",
    val source: String = "Вручную", val cardioSeconds: Int? = null, val daily: Boolean = false
)
@Serializable data class Slot(
    val exercise: Exercise, val reps: Int, val kg: Double = 0.0, val rest: Int = 60,
    val phase: Phase = Phase.WORK, val note: String = "", val id: String = uid()
)
@Serializable data class Log(
    val slot: Slot, val at: Long, val reps: Int = slot.reps, val kg: Double = slot.kg,
    val rir: Int? = null, val goodForm: Boolean = true, val skip: String? = null, val id: String = uid()
) {
    val done get() = skip == null && reps > 0
    val work get() = done && slot.phase == Phase.WORK
    val exercise get() = slot.exercise
}
@Serializable data class Session(
    val started: Long, val plan: List<Slot>, val owner: Side = Side.PHONE,
    val id: String = uid(), val rev: Long = 1, val logs: List<Log> = emptyList(),
    val restUntil: Long = 0, val pausedAt: Long = 0, val pausedMs: Long = 0,
    val ended: Long = 0, val stop: String = "", val earnedXp: Int = 0, val balanceVersion: Int = 1,
    val check: CheckIn = CheckIn(), val excluded: Set<String> = emptySet(),
    val preferences: List<PreferenceEdit> = emptyList(),
    val levelAfter: Int? = null, val unlocked: Set<String> = emptySet(),
    val timerSeconds: Int = 0, val timerUntil: Long = 0
) {
    val current get() = plan.getOrNull(logs.size)
    val work get() = logs.filter { it.work }
}
@Serializable data class Effect(val id: String, val at: Long, val action: String, val key: String = uid())
@Serializable data class Break(val start: Long, val end: Long = 0, val reason: String = "Отпуск")
@Serializable data class Settings(
    val theme: Int = 0, val sound: Boolean = true, val vibration: Boolean = true, val motion: Boolean = true,
    val pounds: Boolean = false, val reminders: Boolean = false, val hour: Int = 18,
    val workoutNotifications: Boolean = false
)
@Serializable data class State(
    val profile: Profile = Profile(), val history: List<Session> = emptyList(),
    val active: Session? = null, val checks: List<CheckIn> = emptyList(),
    val custom: List<Exercise> = emptyList(), val template: List<String> = emptyList(),
    val effects: List<Effect> = emptyList(), val confirmed: Set<String> = emptySet(),
    val breaks: List<Break> = emptyList(), val settings: Settings = Settings(), val version: Int = 1,
    val revision: Long = 0, val epoch: String = "", val deleted: Set<String> = emptySet(),
    val look: Look = Look()
) {
    val away get() = breaks.lastOrNull()?.end == 0L
    fun check(now: Long): CheckIn {
        val recent = checks.lastOrNull { now - it.at in 0..86400000L } ?: return CheckIn()
        if (!recent.daily) return recent
        // A quick tap changes only fatigue. Never turn yesterday's measurements into new entries.
        val measured = checks.lastOrNull { !it.daily && now - it.at in 0..86400000L }
        return recent.copy(sleep = measured?.sleep, sore = measured?.sore.orEmpty())
    }
}
enum class Kind { START, DONE, SKIP, SKIP_EXERCISE, SWAP, REST_END, PAUSE, FINISH, PAIN, ALERT, EFFECT, TIMER }
@Serializable data class Action(
    val kind: Kind, val id: String = uid(), val kg: Double? = null, val reps: Int? = null,
    val rir: Int? = null, val goodForm: Boolean = true, val value: String = "", val option: String = ""
)
