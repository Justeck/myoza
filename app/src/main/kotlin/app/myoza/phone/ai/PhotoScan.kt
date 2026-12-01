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

    /** Photos of one machine: machines/<id>.jpg (cover) then machines/<id>_2.jpg … */
    fun machinePhotos(ctx: android.content.Context, id: String): List<java.io.File> {
        val dir = java.io.File(ctx.filesDir, "machines")
        return (listOf(java.io.File(dir, "$id.jpg")) + (2..8).map { java.io.File(dir, "${id}_$it.jpg") }).filter { it.exists() }
    }

    fun scalePhotos(ctx: android.content.Context, id: String): List<java.io.File> =
        (1..4).map { java.io.File(ctx.filesDir, "scales/${id}_$it.jpg") }.filter { it.exists() }

    private fun aiJpegs(files: List<java.io.File>) = files.takeLast(4).mapNotNull { app.myoza.phone.photos.Images.loadFile(it, 1600) }.map { app.myoza.phone.photos.Images.jpegForAi(it) }

    /** Fills only empty fields of [x] (the default exercise name counts as empty). */
    fun merge(x: app.myoza.data.db.MachineEntity, r: Machine, defaultName: String): app.myoza.data.db.MachineEntity {
        fun keep(cur: String, v: String?) = if (cur.isBlank() && !v.isNullOrBlank()) v.trim() else cur
        return x.copy(
            name = if ((x.name.isBlank() || x.name == defaultName) && !r.name.isNullOrBlank()) r.name.trim() else x.name,
            manufacturer = keep(x.manufacturer, r.manufacturer), model = keep(x.model, r.model),
            seatPosition = keep(x.seatPosition, r.seatPosition), backrest = keep(x.backrest, r.backrest),
            padPosition = keep(x.padPosition, r.padPosition), grip = keep(x.grip, r.grip),
            incrementKg = r.incrementKg?.takeIf { it > 0 } ?: x.incrementKg,
            weightStepKg = x.weightStepKg ?: r.weightStepKg?.takeIf { it > 0 },
            minWeightKg = if (x.minWeightKg == 0.0) r.minWeightKg ?: 0.0 else x.minWeightKg,
            maxWeightKg = x.maxWeightKg ?: r.maxWeightKg?.takeIf { it > 0 },
            notes = if (x.notes.isBlank()) r.notes?.trim().orEmpty() else x.notes,
        )
    }

    /** Queue handler for a machine photographed while offline. */
    suspend fun applyQueuedMachine(c: AppContainer, machineId: String, exerciseId: String): Boolean {
        val m = c.machines.byId(machineId) ?: return true // never saved: nothing to fill
        val imgs = aiJpegs(machinePhotos(c.appContext, machineId)).ifEmpty { return true }
        return when (val r = machine(c, exerciseId, imgs)) {
            is AiOutcome.Ok -> { c.machines.save(merge(m, r.value, c.texts.name(exerciseId, "en"))); true }
            is AiOutcome.Unavailable -> r.reason != AiOutcome.Reason.OFFLINE
        }
    }

    /** Queue handler for a scale photographed while offline. */
    suspend fun applyQueuedScale(c: AppContainer, scaleId: String): Boolean {
        val sp = c.body.scaleList().firstOrNull { it.id == scaleId } ?: return true
        val imgs = aiJpegs(scalePhotos(c.appContext, scaleId)).ifEmpty { return true }
        return when (val r = scale(c, imgs)) {
            is AiOutcome.Ok -> {
                val v = r.value
                val kinds = v.metrics.mapNotNull { k -> runCatching { MetricKind.valueOf(k) }.getOrNull() }
                c.body.saveScale(sp.copy(
                    metrics = (sp.metrics + kinds).distinct().sortedBy { it.ordinal },
                    customLabels = (sp.customLabels + v.otherMetrics.take(6)).distinct(),
                    notes = sp.notes.ifBlank { v.notes?.trim().orEmpty() },
                ))
                true
            }
            is AiOutcome.Unavailable -> r.reason != AiOutcome.Reason.OFFLINE
        }
    }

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
