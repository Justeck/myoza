package app.myoza.phone.ai

import app.myoza.domain.model.MetricKind
import app.myoza.phone.AppContainer
import kotlinx.serialization.Serializable

/**
 * Photo → form fields. The cheapest current model reads the photos, then uses the provider's web
 * search to look up the exact model's specs. Unknown values stay empty: nothing is guessed.
 */
object PhotoScan {

    @Serializable
    data class Machine(
        val name: String? = null,
        val manufacturer: String? = null,
        val model: String? = null,
        val seatPosition: String? = null,
        val backrest: String? = null,
        val padPosition: String? = null,
        val grip: String? = null,
        val incrementKg: Double? = null,
        val weightStepKg: Double? = null,
        val minWeightKg: Double? = null,
        val maxWeightKg: Double? = null,
        val notes: String? = null,
    )

    @Serializable
    data class Scale(
        val name: String? = null,
        val brand: String? = null,
        val model: String? = null,
        val metrics: List<String> = emptyList(),
        val otherMetrics: List<String> = emptyList(),
        val notes: String? = null,
    )

    private val machineSchema = S.obj(
        "name" to S.str("Machine name exactly as printed on it (keep its language); else a short descriptive name", nullable = true),
        "manufacturer" to S.str(nullable = true), "model" to S.str("Model name or code only (no serial number)", nullable = true),
        "seatPosition" to S.str("Only if a seat setting/number is clearly visible", nullable = true),
        "backrest" to S.str(nullable = true), "padPosition" to S.str(nullable = true), "grip" to S.str(nullable = true),
        "incrementKg" to S.num("Smallest weight step available (stack plate or add-on), kg", nullable = true),
        "weightStepKg" to S.num("Main weight-stack plate weight, kg", nullable = true),
        "minWeightKg" to S.num(nullable = true), "maxWeightKg" to S.num("Total stack in kg", nullable = true),
        "notes" to S.str("At most 2 short lines of useful specs, with the source website", nullable = true),
    )

    private val metricChoices = listOf(
        MetricKind.WEIGHT, MetricKind.BODY_FAT_PERCENT, MetricKind.FAT_MASS, MetricKind.MUSCLE_MASS, MetricKind.SKELETAL_MUSCLE_MASS,
        MetricKind.BONE_MASS, MetricKind.BODY_WATER_PERCENT, MetricKind.VISCERAL_FAT, MetricKind.BMI, MetricKind.BMR, MetricKind.METABOLIC_AGE, MetricKind.PROTEIN_PERCENT,
    ).map { it.name }

    private val scaleSchema = S.obj(
        "name" to S.str("Short name: brand + model", nullable = true),
        "brand" to S.str(nullable = true), "model" to S.str(nullable = true),
        "metrics" to S.arr(S.enum(metricChoices), "Measurements this exact scale reports, per its specs"),
        "otherMetrics" to S.arr(S.str(), "Other measurements it reports that are not in the list (short names)"),
        "notes" to S.str("Key specs in at most 3 short lines: capacity, graduation, electrodes/BIA type, connectivity/app, source website", nullable = true),
    )

    suspend fun machine(c: AppContainer, exerciseId: String, images: List<ByteArray>): AiOutcome<Machine> {
        val s = c.settings.current()
        val exercise = c.texts.name(exerciseId, "en")
        val user = "These photos show a gym machine I use for $exercise. Read every visible label: brand, model, name plate, instruction placard, " +
            "weight-stack numbers (convert lb to kg) and any visible seat/back/pad/handle setting. Then search the web for this manufacturer + model's official specs " +
            "(weight stack total, plate size, add-on/half weights) to fill the weight fields. " +
            (if (s.machineLanguage != "off") "My gym labels machines in ${CoachContext.languageName(s.machineLanguage)}. " else "") +
            "Return null for anything you can't read or confirm — never guess."
        return c.ai.run(AiTask.PHOTO_SCAN, "You read gym equipment photos and fill a form. Answer in JSON.", listOf(AiMessage("user", user)), machineSchema, Machine.serializer(), "machine", images, webSearch = true)
            .also { if (app.myoza.phone.BuildConfig.DEBUG && it is AiOutcome.Ok) android.util.Log.d(AiService.TAG, "machine scan: ${it.value}") }
    }

    suspend fun scale(c: AppContainer, images: List<ByteArray>): AiOutcome<Scale> {
        val user = "These photos show my bathroom/body-composition scale (and maybe its box, label or app screen). Identify the brand and exact model from what is visible, " +
            "then search the web for its official specs: which measurements it reports, capacity, graduation, electrode/BIA type, connectivity. " +
            "Always give the brand if a logo is visible. If the exact model can't be confirmed, pick the most likely model from its visible design " +
            "(shape, display, electrodes) and the brand's current range, fill the fields for that model, and start the notes with 'Likely model - please check'. " +
            "Only list measurements that model really reports."
        return c.ai.run(AiTask.PHOTO_SCAN, "You identify body scales from photos and fill a form. Answer in JSON.", listOf(AiMessage("user", user)), scaleSchema, Scale.serializer(), "scale", images, webSearch = true)
            .also { if (app.myoza.phone.BuildConfig.DEBUG && it is AiOutcome.Ok) android.util.Log.d(AiService.TAG, "scale scan: ${it.value}") }
    }
}
