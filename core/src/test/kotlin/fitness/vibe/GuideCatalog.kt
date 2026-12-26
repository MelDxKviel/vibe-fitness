package fitness.vibe

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import java.io.File
import java.util.Base64

// Package the same artwork and instructions for offline review outside Android.
object GuideCatalog {
    @JvmStatic fun main(args: Array<String>) {
        val root = File(args.single())
        val art = root.resolve("shared/src/main/res/drawable-nodpi")
        val exercises = Coach.catalog.associateBy { it.id }
        val items = (exercises.keys + listOf("warm","cool")).map { id ->
            val t = techniqueGuides.getValue(id)
            val e = exercises[id]
            buildJsonObject {
                put("id",id)
                put("name", e?.name ?: if (id == "warm") "Разминка" else "Заминка")
                put("muscle", e?.muscle?.title ?: "Этапы занятия")
                put("gear", e?.gear?.title ?: "Ходьба")
                Json.encodeToJsonElement(t).jsonObject.forEach { (key,value) -> put(key,value) }
                for (suffix in listOf("a","b")) {
                    val bytes = art.resolve("guide_${id}_$suffix.png").readBytes()
                    require(bytes.size > 2000)
                    put(suffix,"data:image/png;base64," + Base64.getEncoder().encodeToString(bytes))
                }
            }
        }
        val template = root.resolve("docs/guides.html").readText()
        require("__GUIDE_JSON__" in template)
        val html = template.replace("__GUIDE_JSON__", Json.encodeToString(items).replace("<","\\u003c"))
        root.resolve("core/build/guides.html").writeText(html)
    }
}
