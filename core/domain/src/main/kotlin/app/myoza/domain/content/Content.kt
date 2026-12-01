package app.myoza.domain.content

import app.myoza.domain.MyozaJson
import app.myoza.domain.model.ExerciseDefinition
import app.myoza.domain.model.ExerciseSource
import app.myoza.domain.model.ExerciseText
import app.myoza.domain.model.ProgrammeDefinition
import app.myoza.domain.model.WorkoutTemplate
import app.myoza.domain.nutrition.Food
import app.myoza.domain.nutrition.MealPlan
import app.myoza.domain.nutrition.Recipe
import app.myoza.domain.nutrition.SavedMeal
import app.myoza.domain.nutrition.Supplement
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import java.security.MessageDigest

/**
 * One content model for fitness and nutrition. Every reusable thing (official, licensed, imported, forked, AI-assisted,
 * personal) is a typed payload plus provenance. Types keep their own payload classes; only provenance, visibility,
 * contribution and fork lineage are shared.
 */
@Serializable
enum class ContentKind { EXERCISE, WORKOUT, PROGRAMME, FOOD, RECIPE, MEAL, MEAL_PLAN, SUPPLEMENT, MEDICATION }

/** Where a personal item came from. */
@Serializable
enum class OriginKind { OFFICIAL, REPDB, PACK, IMPORT, AI, SCRATCH }

@Serializable
data class CustomExercise(val def: ExerciseDefinition, val text: ExerciseText)

/** Type-safe payload codecs (the library stores JSON). */
object Payloads {
    fun serializer(kind: ContentKind): KSerializer<*> = when (kind) {
        ContentKind.EXERCISE -> CustomExercise.serializer()
        ContentKind.WORKOUT -> WorkoutTemplate.serializer()
        ContentKind.PROGRAMME -> ProgrammeDefinition.serializer()
        ContentKind.FOOD -> Food.serializer()
        ContentKind.RECIPE -> Recipe.serializer()
        ContentKind.MEAL -> SavedMeal.serializer()
        ContentKind.MEAL_PLAN -> MealPlan.serializer()
        ContentKind.SUPPLEMENT, ContentKind.MEDICATION -> Supplement.serializer()
    }

    fun exercise(json: String) = MyozaJson.decodeFromString(CustomExercise.serializer(), json)
    fun workout(json: String) = MyozaJson.decodeFromString(WorkoutTemplate.serializer(), json)
    fun programme(json: String) = MyozaJson.decodeFromString(ProgrammeDefinition.serializer(), json)
    fun food(json: String) = MyozaJson.decodeFromString(Food.serializer(), json)
    fun recipe(json: String) = MyozaJson.decodeFromString(Recipe.serializer(), json)
    fun meal(json: String) = MyozaJson.decodeFromString(SavedMeal.serializer(), json)
    fun mealPlan(json: String) = MyozaJson.decodeFromString(MealPlan.serializer(), json)
    fun supplement(json: String) = MyozaJson.decodeFromString(Supplement.serializer(), json)

    fun encode(e: CustomExercise) = MyozaJson.encodeToString(CustomExercise.serializer(), e)
    fun encode(w: WorkoutTemplate) = MyozaJson.encodeToString(WorkoutTemplate.serializer(), w)
    fun encode(p: ProgrammeDefinition) = MyozaJson.encodeToString(ProgrammeDefinition.serializer(), p)
    fun encode(f: Food) = MyozaJson.encodeToString(Food.serializer(), f)
    fun encode(r: Recipe) = MyozaJson.encodeToString(Recipe.serializer(), r)
    fun encode(m: SavedMeal) = MyozaJson.encodeToString(SavedMeal.serializer(), m)
    fun encode(m: MealPlan) = MyozaJson.encodeToString(MealPlan.serializer(), m)
    fun encode(s: Supplement) = MyozaJson.encodeToString(Supplement.serializer(), s)

    /** Stable content hash used to avoid re-submitting unchanged items and to detect duplicates server-side. */
    fun hash(payload: String): String = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray()).joinToString("") { "%02x".format(it) }.take(32)
}

/** "Make it mine": copies a template into an independent personal version. Never copies history or health data. */
object Forks {
    fun newId(kind: ContentKind) = kind.name.lowercase() + "-" + java.util.UUID.randomUUID().toString().take(12)

    fun workout(original: WorkoutTemplate, newId: String, nameSuffix: String): WorkoutTemplate =
        original.copy(id = newId, name = original.name + nameSuffix)

    fun recipe(original: Recipe, newId: String, nameSuffix: String): Recipe =
        original.copy(id = newId, title = original.title + nameSuffix, titles = emptyMap(), stepsByLang = emptyMap(), pack = null, perServing = null)

    fun exercise(original: ExerciseDefinition, text: ExerciseText, newId: String): CustomExercise =
        CustomExercise(original.copy(id = newId, source = ExerciseSource.CUSTOM, custom = true, alternatives = original.alternatives + original.id), text)

    /** A new user-made exercise (marked unverified; no illustration so nothing misleading is shown). */
    fun newExercise(id: String, def: ExerciseDefinition, text: ExerciseText) = CustomExercise(def.copy(id = id, source = ExerciseSource.CUSTOM, custom = true, mediaId = null, mediaFrames = 0), text)
}
