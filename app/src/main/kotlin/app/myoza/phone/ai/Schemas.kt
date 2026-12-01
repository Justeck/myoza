package app.myoza.phone.ai

import app.myoza.domain.model.ProgrammeExercise
import app.myoza.domain.programme.ProgrammeChangeProposal
import app.myoza.domain.programme.ProgrammeOp
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*

/** Tiny JSON-schema DSL producing provider-friendly strict schemas (all fields required, nullable via type arrays). */
object S {
    fun str(desc: String? = null, nullable: Boolean = false) = prim("string", desc, nullable)
    fun int(desc: String? = null, nullable: Boolean = false) = prim("integer", desc, nullable)
    fun num(desc: String? = null, nullable: Boolean = false) = prim("number", desc, nullable)
    fun bool(desc: String? = null) = prim("boolean", desc, false)
    fun enum(values: List<String>, nullable: Boolean = false) = buildJsonObject {
        if (nullable) putJsonArray("type") { add("string"); add("null") } else put("type", "string")
        putJsonArray("enum") { values.forEach { add(it) }; if (nullable) add(JsonNull) }
    }
    fun arr(items: JsonObject, desc: String? = null) = buildJsonObject { put("type", "array"); put("items", items); desc?.let { put("description", it) } }
    fun obj(vararg props: Pair<String, JsonObject>, nullable: Boolean = false, desc: String? = null) = buildJsonObject {
        if (nullable) putJsonArray("type") { add("object"); add("null") } else put("type", "object")
        desc?.let { put("description", it) }
        putJsonObject("properties") { props.forEach { (k, v) -> put(k, v) } }
        putJsonArray("required") { props.forEach { add(it.first) } }
        put("additionalProperties", false)
    }
    private fun prim(t: String, desc: String?, nullable: Boolean) = buildJsonObject {
        if (nullable) putJsonArray("type") { add(t); add("null") } else put("type", t)
        desc?.let { put("description", it) }
    }
}

@Serializable data class MemoryUpdate(val key: String, val value: String)

@Serializable
data class WorkoutAiReport(
    val headline: String,
    val takeaway: String,
    val summary: String,
    val highlights: List<String>,
    val concerns: List<String>,
    val adjustments: List<String>,
    val deeperAnalysis: String,
    val memoryUpdates: List<MemoryUpdate> = emptyList(),
)

/** Flat wire form of [ProgrammeOp] that works with strict structured outputs on every provider. */
@Serializable
data class WireOp(
    val type: String,
    val workoutId: String? = null,
    val key: String? = null,
    val exerciseId: String? = null,
    val sets: Int? = null,
    val repMin: Int? = null,
    val repMax: Int? = null,
    val restSec: Int? = null,
    val targetRir: Int? = null,
    val position: Int? = null,
    val keys: List<String>? = null,
    val segmentIndex: Int? = null,
    val minutes: Int? = null,
) {
    fun toOp(): ProgrammeOp? = when (type) {
        "set_prescription" -> if (workoutId != null && key != null) ProgrammeOp.SetPrescription(workoutId, key, sets, repMin, repMax, restSec, targetRir) else null
        "replace_exercise" -> if (workoutId != null && key != null && exerciseId != null) ProgrammeOp.ReplaceExercise(workoutId, key, exerciseId) else null
        "add_exercise" -> if (workoutId != null && exerciseId != null) ProgrammeOp.AddExercise(workoutId, ProgrammeExercise(key ?: exerciseId.take(12), exerciseId, sets ?: 2, repMin ?: 8, repMax ?: 12, restSec ?: 90, targetRir ?: 2), position) else null
        "remove_exercise" -> if (workoutId != null && key != null) ProgrammeOp.RemoveExercise(workoutId, key) else null
        "reorder" -> if (workoutId != null && keys != null) ProgrammeOp.Reorder(workoutId, keys) else null
        "set_cardio_minutes" -> if (workoutId != null && segmentIndex != null && minutes != null) ProgrammeOp.SetCardioMinutes(workoutId, segmentIndex, minutes) else null
        else -> null
    }
}

@Serializable
data class WireProposal(val summary: String, val rationale: String, val magnitude: String, val ops: List<WireOp>) {
    fun toProposal() = ProgrammeChangeProposal(summary, rationale, ops.mapNotNull { it.toOp() }, if (magnitude == "MAJOR") ProgrammeChangeProposal.Magnitude.MAJOR else ProgrammeChangeProposal.Magnitude.MINOR, "coach")
}

@Serializable
data class WeeklyAiReport(
    val headline: String,
    val takeaway: String,
    val summary: String,
    val wins: List<String>,
    val concerns: List<String>,
    val trends: List<String>,
    val nextWeekFocus: List<String>,
    val deeperAnalysis: String,
    val proposal: WireProposal? = null,
    val memoryUpdates: List<MemoryUpdate> = emptyList(),
)

@Serializable
data class CoachReply(val reply: String, val proposal: WireProposal? = null, val memoryUpdates: List<MemoryUpdate> = emptyList(), val escalate: Boolean = false)

object AiSchemas {
    private val memory = S.arr(S.obj("key" to S.str("short snake_case key"), "value" to S.str("one concise fact")), "Durable coaching facts worth remembering (0-3 items)")
    private val wireOp = S.obj(
        "type" to S.enum(listOf("set_prescription", "replace_exercise", "add_exercise", "remove_exercise", "reorder", "set_cardio_minutes")),
        "workoutId" to S.str(nullable = true), "key" to S.str(nullable = true), "exerciseId" to S.str(nullable = true),
        "sets" to S.int(nullable = true), "repMin" to S.int(nullable = true), "repMax" to S.int(nullable = true),
        "restSec" to S.int(nullable = true), "targetRir" to S.int(nullable = true), "position" to S.int(nullable = true),
        "keys" to buildJsonObject { putJsonArray("type") { add("array"); add("null") }; putJsonObject("items") { put("type", "string") } },
        "segmentIndex" to S.int(nullable = true), "minutes" to S.int(nullable = true),
    )
    val proposal = S.obj(
        "summary" to S.str("One sentence describing the change"), "rationale" to S.str("Why, citing the data"),
        "magnitude" to S.enum(listOf("MINOR", "MAJOR")), "ops" to S.arr(wireOp), nullable = true,
        desc = "Programme change, or null when no change is warranted",
    )

    val workoutReport = S.obj(
        "headline" to S.str("<= 8 words"), "takeaway" to S.str("The single most important takeaway, one sentence"),
        "summary" to S.str("2 short paragraphs, readable in ~1 minute"), "highlights" to S.arr(S.str()), "concerns" to S.arr(S.str()),
        "adjustments" to S.arr(S.str(), "Concrete changes for next time (loads, reps, technique)"),
        "deeperAnalysis" to S.str("Markdown, exercise-by-exercise detail, ~200-350 words"), "memoryUpdates" to memory,
    )
    val weeklyReport = S.obj(
        "headline" to S.str(), "takeaway" to S.str(), "summary" to S.str("2-3 short paragraphs"),
        "wins" to S.arr(S.str()), "concerns" to S.arr(S.str()), "trends" to S.arr(S.str()), "nextWeekFocus" to S.arr(S.str()),
        "deeperAnalysis" to S.str("Markdown, ~250-450 words"), "proposal" to proposal, "memoryUpdates" to memory,
    )
    val coachReply = S.obj("reply" to S.str("Conversational answer, concise"), "proposal" to proposal, "memoryUpdates" to memory,
        "escalate" to S.bool("true only if a careful answer needs deeper judgement (programme changes, pain or injury, plateaus, conflicting data, weight strategy); false for greetings, quick facts, form cues"))
}
