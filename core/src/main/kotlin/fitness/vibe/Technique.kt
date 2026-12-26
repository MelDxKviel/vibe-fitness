package fitness.vibe

import kotlinx.serialization.Serializable

@Serializable data class GuideSource(val label: String, val url: String)

@Serializable data class Technique(
    val setup: String, val move: String, val reset: String,
    val check: String, val avoid: String, val sources: List<GuideSource>
)

private val warmAndCool = GuideSource("AHA · Разминка и заминка",
    "https://www.heart.org/en/healthy-living/exercise-and-physical-activity/fitness-basics/warm-up-cool-down")
private val common = GuideSource("Mayo Clinic · Техника и безопасность",
    "https://www.mayoclinic.org/healthy-lifestyle/fitness/in-depth/weight-training/art-20045842")
private val evidence = GuideSource("ACSM · Обзор исследований силовых тренировок",
    "https://pubmed.ncbi.nlm.nih.gov/41843416/")

private fun study(id: String, title: String) = GuideSource(title, "https://pubmed.ncbi.nlm.nih.gov/$id/")
private val studies = mapOf(
    "db_press" to study("21225489", "Сравнение трёх вариантов жима лёжа"),
    "db_overhead" to study("23096062", "Положение тела и снаряд при жиме над головой"),
    "row" to study("15228624", "Работа мышц спины в тягах сидя и сверху"),
    "leg_press" to study("32605065", "Обзор работы мышц в вариантах жима ногами"),
    "db_curl" to study("24150552", "Положение плеча при сгибаниях с гантелями"),
    "pushdown" to study("35819335", "Положение плеча и адаптация трицепса при разгибании на блоке")
)

private val transitions = mapOf(
    "warm" to Technique(
        "Начни с лёгкой ходьбы на месте или по залу. Опусти плечи, смотри вперёд.",
        "Постепенно ускорь шаг. Руки двигаются свободно, в такт противоположной ноге.",
        "Перед рабочими подходами повтори знакомые движения без отягощения.",
        "Разогревайся постепенно. Ориентир для лёгкой ходьбы перед нагрузкой — 5–10 минут.",
        "Не начинай сразу с рабочего веса и не разминайся через боль.",
        listOf(warmAndCool, common)
    ),
    "cool" to Technique(
        "После нагрузки перейди на спокойную ходьбу. Плечи расслаблены, взгляд вперёд.",
        "Постепенно укороти шаг и сбавляй темп. Дыши свободно.",
        "Заверши ходьбу, когда дыхание успокоится.",
        "После кардионагрузки снижению темпа обычно отводят 5–10 минут.",
        "Не обрывай кардионагрузку резко. При недомогании остановись и обратись за помощью.",
        listOf(warmAndCool)
    )
)

// The professional instructions are primary. A review of training outcomes is
// listed separately from guidance about the mechanics of a specific machine.
val techniqueGuides: Map<String, Technique> by lazy {
    (upperGuides + strengthGuides + movementGuides).mapValues { (id, t) ->
        val extra = if (id in upperGuides || id in strengthGuides) listOf(common, evidence) else emptyList()
        t.copy(sources = (t.sources + listOfNotNull(studies[id]) + extra)
            .distinctBy { it.url }.sortedBy { it.url.startsWith("https://pubmed.ncbi.nlm.nih.gov/") })
    } + transitions
}

/** A synthetic bookend carries a copied exercise, never prescribe that lift for a warm-up. */
fun Exercise.guideKey(): String? = when {
    id.startsWith("warm_") -> "warm"
    id.startsWith("cool_") -> "cool"
    Coach.catalog.any { it.id == id } -> id
    else -> exampleId?.takeIf { key -> Coach.catalog.any { it.id == key } }
}
