package app.myoza.domain.connect

import app.myoza.domain.MyozaJson
import app.myoza.domain.model.*
import app.myoza.domain.programme.ProgrammeChangeProposal
import app.myoza.domain.programme.ProgrammeValidator
import app.myoza.domain.programme.ValidationIssue
import app.myoza.domain.programme.ValidationResult
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Myoza Connect interchange document (file extension ".myoza", MIME application/vnd.myoza+json).
 * Anything — an external AI assistant, the MCP bridge, a coach, a backup of a programme — can
 * produce one of these; Myoza validates and previews it before applying.
 *
 * Versioning: [version] increments on breaking changes; unknown fields are ignored.
 */
@Serializable
data class MyozaBundle(
    @SerialName("\$schema") val schema: String = SCHEMA_ID,
    val format: String = FORMAT,
    val version: Int = 1,
    val title: String = "",
    val createdBy: String = "",
    val profile: UserProfile? = null,
    val programme: ProgrammeDefinition? = null,
    val proposal: ProgrammeChangeProposal? = null,
    val scaleProfiles: List<ScaleProfile> = emptyList(),
    val preferences: BundlePreferences? = null,
    val notes: String = "",
    // Personal content (version 1, additive): imported into My library, never into official content.
    val workouts: List<WorkoutTemplate> = emptyList(),
    val exercises: List<app.myoza.domain.content.CustomExercise> = emptyList(),
    val recipes: List<app.myoza.domain.nutrition.Recipe> = emptyList(),
    val foods: List<app.myoza.domain.nutrition.Food> = emptyList(),
    val meals: List<app.myoza.domain.nutrition.SavedMeal> = emptyList(),
    val mealPlans: List<app.myoza.domain.nutrition.MealPlan> = emptyList(),
    val supplements: List<app.myoza.domain.nutrition.Supplement> = emptyList(),
) {
    /** Number of personal-content items (shown in the import preview). */
    val contentCount get() = workouts.size + exercises.size + recipes.size + foods.size + meals.size + mealPlans.size + supplements.size

    companion object {
        const val FORMAT = "myoza.bundle"
        const val SCHEMA_ID = "https://myoza.app/schema/bundle.v1.json"
        const val MIME = "application/vnd.myoza+json"
    }
}

@Serializable
data class BundlePreferences(
    val uiLanguage: String? = null,
    val machineLanguage: String? = null,
    val themeId: String? = null,
    val discreetMode: Boolean? = null,
    val units: String? = null,
)

sealed class ParsedImport {
    data class Bundle(val bundle: MyozaBundle, val validation: ValidationResult?) : ParsedImport()
    data class Failure(val message: String) : ParsedImport()
}

object MyozaConnect {

    /**
     * Accepts a bundle, a bare programme, or JSON embedded in a chat reply (```json fences or
     * surrounding prose) — assistants rarely return perfectly clean files.
     */
    fun parse(raw: String, userConstraints: List<Constraint> = emptyList()): ParsedImport {
        val json = extractJson(raw) ?: return ParsedImport.Failure("No JSON object found")
        val obj = runCatching { MyozaJson.parseToJsonElement(json).jsonObject }.getOrElse { return ParsedImport.Failure("Invalid JSON: ${it.message}") }
        val bundle = runCatching {
            when {
                obj.isBundle() -> MyozaJson.decodeFromJsonElement(MyozaBundle.serializer(), obj)
                obj.containsKey("workouts") && obj.containsKey("schedule") ->
                    MyozaBundle(programme = MyozaJson.decodeFromJsonElement(ProgrammeDefinition.serializer(), obj), title = obj["name"]?.jsonPrimitive?.content ?: "")
                obj.containsKey("ops") -> MyozaBundle(proposal = MyozaJson.decodeFromJsonElement(ProgrammeChangeProposal.serializer(), obj))
                // A bare recipe, as assistants often return it.
                obj.containsKey("ingredients") && obj.containsKey("title") ->
                    MyozaBundle(recipes = listOf(MyozaJson.decodeFromJsonElement(app.myoza.domain.nutrition.Recipe.serializer(),
                        if (obj.containsKey("id")) obj else JsonObject(obj + ("id" to kotlinx.serialization.json.JsonPrimitive("import-" + obj.hashCode().toUInt().toString(16)))))),
                        title = obj["title"]?.jsonPrimitive?.content ?: "")
                else -> return ParsedImport.Failure("JSON is not a Myoza bundle or programme")
            }
        }.getOrElse { return ParsedImport.Failure("Could not read Myoza data: ${it.message?.take(300)}") }
        val constraints = userConstraints + (bundle.profile?.constraints ?: emptyList())
        val validation = bundle.programme?.let { ProgrammeValidator.validate(it, constraints.filter { c -> c.strict }) }
        val profileIssues = bundle.profile?.let { validateProfile(it) } ?: emptyList()
        val merged = if (validation == null && profileIssues.isEmpty()) null else ValidationResult((validation?.issues ?: emptyList()) + profileIssues)
        return ParsedImport.Bundle(bundle, merged)
    }

    private fun JsonObject.isBundle() = this["format"]?.jsonPrimitive?.content == MyozaBundle.FORMAT || containsKey("programme") || containsKey("profile") ||
        (!containsKey("schedule") && listOf("recipes", "foods", "workouts", "mealPlans", "supplements", "exercises", "meals").any { containsKey(it) })

    private fun validateProfile(p: UserProfile): List<ValidationIssue> {
        val out = mutableListOf<ValidationIssue>()
        p.heightCm?.let { if (it !in 100.0..250.0) out += ValidationIssue(ValidationIssue.Severity.ERROR, "profile.heightCm", "range", "Height must be 100–250 cm") }
        p.birthYear?.let { if (it !in 1900..2025) out += ValidationIssue(ValidationIssue.Severity.ERROR, "profile.birthYear", "range", "Birth year looks wrong") }
        if (p.targetWeightMinKg != null && p.targetWeightMaxKg != null && p.targetWeightMinKg > p.targetWeightMaxKg)
            out += ValidationIssue(ValidationIssue.Severity.ERROR, "profile.targetWeight", "order", "Target weight min > max")
        return out
    }

    fun extractJson(raw: String): String? {
        val fence = Regex("```(?:json|myoza)?\\s*(\\{[\\s\\S]*?\\})\\s*```").find(raw)
        if (fence != null) return fence.groupValues[1]
        val start = raw.indexOf('{')
        if (start < 0) return null
        var depth = 0
        var inString = false
        var escape = false
        for (i in start until raw.length) {
            val c = raw[i]
            if (inString) {
                if (escape) escape = false else if (c == '\\') escape = true else if (c == '"') inString = false
                continue
            }
            when (c) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> { depth--; if (depth == 0) return raw.substring(start, i + 1) }
            }
        }
        return null
    }

    fun encode(bundle: MyozaBundle): String = app.myoza.domain.MyozaPrettyJson.encodeToString(MyozaBundle.serializer(), bundle)
}
