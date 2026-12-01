package app.myoza.cli

import app.myoza.domain.MyozaPrettyJson
import app.myoza.domain.connect.ParsedImport
import app.myoza.domain.connect.MyozaConnect
import app.myoza.domain.model.Constraint
import app.myoza.domain.model.ExerciseCatalog
import app.myoza.domain.programme.SessionEstimator
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.*
import java.io.File
import kotlin.system.exitProcess

/**
 * Myoza Connect CLI — the same validator the app uses, for tools such as the MCP bridge.
 *
 *   myoza-connect exercises                 JSON list of exercise ids and metadata
 *   myoza-connect validate <file|->         validate a bundle/programme (stdin with "-")
 *   myoza-connect validate <file> --constraints <constraints.json>
 */
fun main(args: Array<String>) {
    when (args.firstOrNull()) {
        "exercises" -> println(exercises())
        "validate" -> {
            val src = args.getOrNull(1) ?: usage()
            val text = if (src == "-") generateSequence(::readLine).joinToString("\n") else File(src).readText()
            val constraints = args.indexOf("--constraints").takeIf { it > 0 }?.let { i ->
                MyozaPrettyJson.decodeFromString(ListSerializer(Constraint.serializer()), File(args[i + 1]).readText())
            } ?: emptyList()
            val (json, ok) = validate(text, constraints)
            println(json)
            exitProcess(if (ok) 0 else 2)
        }
        else -> usage()
    }
}

private fun usage(): Nothing {
    System.err.println("usage: myoza-connect exercises | validate <file|-> [--constraints file]")
    exitProcess(64)
}

fun exercises(): String = buildJsonArray {
    ExerciseCatalog.all.forEach { e ->
        addJsonObject {
            put("id", e.id); put("equipment", e.equipment.name); put("pattern", e.pattern.name)
            putJsonArray("primary") { e.primary.forEach { add(it.name) } }
            putJsonArray("secondary") { e.secondary.forEach { add(it.name) } }
            put("loadType", e.loadType.name); putJsonArray("alternatives") { e.alternatives.forEach { add(it) } }
        }
    }
}.toString()

fun validate(text: String, constraints: List<Constraint>): Pair<String, Boolean> = when (val r = MyozaConnect.parse(text, constraints)) {
    is ParsedImport.Failure -> buildJsonObject { put("ok", false); put("error", r.message) }.toString() to false
    is ParsedImport.Bundle -> {
        val ok = r.validation?.ok ?: true
        buildJsonObject {
            put("ok", ok)
            put("title", r.bundle.title)
            r.bundle.programme?.let { p ->
                putJsonObject("programme") {
                    put("id", p.id); put("name", p.name)
                    putJsonObject("schedule") { p.schedule.forEach { (d, w) -> put(d.toString(), w) } }
                    putJsonArray("workouts") {
                        p.workouts.forEach { w -> addJsonObject { put("id", w.id); put("name", w.name); put("exercises", w.exercises.size); put("workingSets", w.workingSets); put("estimatedLiftingMinutes", SessionEstimator.liftingMinutes(w)) } }
                    }
                }
            }
            putJsonArray("issues") {
                r.validation?.issues?.forEach { i -> addJsonObject { put("severity", i.severity.name); put("path", i.path); put("code", i.code); put("message", i.message) } }
            }
        }.toString() to ok
    }
}
