package app.myoza.phone.health

import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.*
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import app.myoza.data.db.HealthMetricEntity
import app.myoza.data.repo.HealthRepository
import app.myoza.domain.readiness.ReadinessEstimate
import app.myoza.domain.readiness.ReadinessInputs
import app.myoza.domain.readiness.ReadinessModel
import app.myoza.phone.AppContainer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Health Connect integration (Samsung Health syncs into Health Connect on Galaxy devices).
 * Capability detection first; every metric is optional. Only aggregated daily values are cached.
 */
class HealthManager(private val c: AppContainer) {

    enum class Status { AVAILABLE, NEEDS_UPDATE, UNAVAILABLE }

    val readPermissions: Set<String> = setOf(
        HealthPermission.getReadPermission(SleepSessionRecord::class),
        HealthPermission.getReadPermission(HeartRateVariabilityRmssdRecord::class),
        HealthPermission.getReadPermission(RestingHeartRateRecord::class),
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(WeightRecord::class),
        HealthPermission.getReadPermission(BodyFatRecord::class),
        HealthPermission.getReadPermission(OxygenSaturationRecord::class),
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(HeartRateRecord::class),
    )
    val writePermissions: Set<String> = setOf(
        HealthPermission.getWritePermission(ExerciseSessionRecord::class),
        HealthPermission.getWritePermission(WeightRecord::class),
        HealthPermission.getWritePermission(NutritionRecord::class),
        HealthPermission.getWritePermission(HydrationRecord::class),
    )
    /** Debug-only permissions used to insert SIMULATED test data (declared in src/debug manifest). */
    val debugWritePermissions: Set<String> = setOf(
        HealthPermission.getWritePermission(SleepSessionRecord::class),
        HealthPermission.getWritePermission(HeartRateVariabilityRmssdRecord::class),
        HealthPermission.getWritePermission(RestingHeartRateRecord::class),
        HealthPermission.getWritePermission(StepsRecord::class),
        HealthPermission.getWritePermission(MenstruationPeriodRecord::class),
    )
    val allPermissions get() = readPermissions + writePermissions + if (app.myoza.phone.BuildConfig.DEBUG) debugWritePermissions else emptySet()

    // ------------------------------------------------------------------ menstrual cycle (read only, opt-in)

    /** Asked for separately, only from the Cycle screen. History lets the import reach further back than 30 days. */
    suspend fun cyclePermissions(): Set<String> {
        val base = setOf(HealthPermission.getReadPermission(MenstruationPeriodRecord::class), HealthPermission.getReadPermission(MenstruationFlowRecord::class))
        val history = runCatching {
            client()?.features?.getFeatureStatus(androidx.health.connect.client.HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_HISTORY) ==
                androidx.health.connect.client.HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
        }.getOrDefault(false)
        return if (history) base + HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY else base
    }

    suspend fun hasCyclePermission(): Boolean = HealthPermission.getReadPermission(MenstruationPeriodRecord::class) in granted()

    data class CycleImport(val periods: List<Pair<LocalDate, LocalDate?>>, val flowDays: Map<LocalDate, app.myoza.domain.cycle.Flow?>)

    /** Reads periods and flow from Health Connect (default: last two years). Null when unavailable or not permitted. */
    suspend fun readCycle(days: Long = 730): CycleImport? {
        val hc = client() ?: return null
        if (!hasCyclePermission()) return null
        val zone = ZoneId.systemDefault()
        val range = TimeRangeFilter.between(Instant.now().minusSeconds(days * 86_400), Instant.now())
        val periods = readAll(hc, MenstruationPeriodRecord::class, range).map { r ->
            r.startTime.atZone(zone).toLocalDate() to r.endTime.minusMillis(1).atZone(zone).toLocalDate()
        }.map { (s, e) -> s to (if (e.isBefore(s)) s else e) as LocalDate? }
        val flows = HashMap<LocalDate, app.myoza.domain.cycle.Flow?>()
        readAll(hc, MenstruationFlowRecord::class, range).forEach { r ->
            val f = when (r.flow) {
                MenstruationFlowRecord.FLOW_LIGHT -> app.myoza.domain.cycle.Flow.LIGHT
                MenstruationFlowRecord.FLOW_MEDIUM -> app.myoza.domain.cycle.Flow.MEDIUM
                MenstruationFlowRecord.FLOW_HEAVY -> app.myoza.domain.cycle.Flow.HEAVY
                else -> null
            }
            val day = r.time.atZone(zone).toLocalDate()
            val prev = flows[day]
            flows[day] = if (prev == null || (f != null && f.ordinal > prev.ordinal)) f ?: prev else prev
        }
        Log.i("MyozaHealth", "cycle read: ${periods.size} periods, ${flows.size} flow days")
        return CycleImport(periods, flows)
    }

    private suspend fun <T : Record> readAll(hc: HealthConnectClient, type: kotlin.reflect.KClass<T>, range: TimeRangeFilter): List<T> {
        val out = mutableListOf<T>()
        var token: String? = null
        do {
            val res = hc.readRecords(ReadRecordsRequest(type, range, pageSize = 1000, pageToken = token))
            out += res.records
            token = res.pageToken
        } while (token != null && out.size < 20_000)
        return out
    }

    /** Debug builds only: writes three clearly SIMULATED past periods (for emulator testing; never used on real devices). */
    suspend fun insertSimulatedCycle(): Int {
        val hc = client() ?: return 0
        val zone = ZoneId.systemDefault()
        val meta = Metadata.manualEntry()
        val records = mutableListOf<Record>()
        listOf(85L, 57L, 29L).forEach { ago ->
            val start = LocalDate.now().minusDays(ago)
            val s = start.atStartOfDay(zone).toInstant(); val e = start.plusDays(5).atStartOfDay(zone).toInstant()
            records += MenstruationPeriodRecord(startTime = s, startZoneOffset = zone.rules.getOffset(s), endTime = e, endZoneOffset = zone.rules.getOffset(e), metadata = meta)
            (0 until 5).forEach { d ->
                val t = start.plusDays(d.toLong()).atTime(9, 0).atZone(zone).toInstant()
                records += MenstruationFlowRecord(time = t, zoneOffset = zone.rules.getOffset(t), flow = listOf(2, 3, 2, 1, 1)[d], metadata = meta)
            }
        }
        hc.insertRecords(records)
        return records.size
    }

    /** Inserts 7 days of clearly SIMULATED recovery data (debug builds) to exercise the real read path. */
    suspend fun insertSimulatedData(): Int {
        val hc = client() ?: return 0
        val zone = ZoneId.systemDefault()
        val meta = Metadata.manualEntry()
        val records = mutableListOf<Record>()
        for (d in 1..7) {
            val day = LocalDate.now().minusDays((d - 1).toLong())
            val nowI = Instant.now().minusSeconds(120)
            val wake = minOf(day.atTime(5, 30).atZone(zone).toInstant(), nowI)
            val hours = listOf(7.6, 6.4, 8.1, 7.2, 5.9, 7.8, 8.3)[d - 1]
            val start = wake.minusSeconds((hours * 3600).toLong())
            val off = zone.rules.getOffset(wake)
            records += SleepSessionRecord(startTime = start, startZoneOffset = off, endTime = wake, endZoneOffset = off, title = "SIMULATED", metadata = meta)
            records += HeartRateVariabilityRmssdRecord(time = wake, zoneOffset = off, heartRateVariabilityMillis = listOf(58.0, 49.0, 62.0, 55.0, 44.0, 60.0, 64.0)[d - 1], metadata = meta)
            records += RestingHeartRateRecord(time = wake, zoneOffset = off, beatsPerMinute = listOf(54L, 58L, 52L, 55L, 60L, 53L, 51L)[d - 1], metadata = meta)
            val stepsStart = day.atTime(9, 0).atZone(zone).toInstant()
            if (stepsStart.isBefore(nowI)) records += StepsRecord(startTime = stepsStart, startZoneOffset = off, endTime = minOf(day.atTime(20, 0).atZone(zone).toInstant(), nowI), endZoneOffset = off, count = 6000L + d * 900L, metadata = meta)
        }
        hc.insertRecords(records)
        return records.size
    }

    fun status(): Status = when (HealthConnectClient.getSdkStatus(c.appContext)) {
        HealthConnectClient.SDK_AVAILABLE -> Status.AVAILABLE
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> Status.NEEDS_UPDATE
        else -> Status.UNAVAILABLE
    }

    private fun client(): HealthConnectClient? = if (status() == Status.AVAILABLE) HealthConnectClient.getOrCreate(c.appContext) else null

    suspend fun granted(): Set<String> = runCatching { client()?.permissionController?.getGrantedPermissions() ?: emptySet() }.getOrDefault(emptySet())

    /** Pulls the last [days] days of daily metrics into the local cache. */
    suspend fun sync(days: Int = 14): Int {
        if (!c.settings.current().healthConnect) return 0
        val hc = client() ?: return 0
        val granted = granted()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now()
        val out = mutableListOf<HealthMetricEntity>()
        val now = System.currentTimeMillis()
        fun add(type: String, day: LocalDate, v: Double) { out += HealthMetricEntity(type = type, epochDay = day.toEpochDay(), value = v, source = "health_connect", updatedAt = now) }
        val start = today.minusDays(days.toLong()).atStartOfDay(zone).toInstant()
        val range = TimeRangeFilter.between(start, Instant.now())
        try {
            if (HealthPermission.getReadPermission(SleepSessionRecord::class) in granted) {
                hc.readRecords(ReadRecordsRequest(SleepSessionRecord::class, range)).records.groupBy { it.endTime.atZone(zone).toLocalDate() }.forEach { (day, list) ->
                    val asleepMin = list.sumOf { s ->
                        if (s.stages.isEmpty()) java.time.Duration.between(s.startTime, s.endTime).toMinutes()
                        else s.stages.filter { it.stage !in setOf(SleepSessionRecord.STAGE_TYPE_AWAKE, SleepSessionRecord.STAGE_TYPE_OUT_OF_BED, SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED) }
                            .sumOf { java.time.Duration.between(it.startTime, it.endTime).toMinutes() }
                    }
                    add(HealthRepository.SLEEP_HOURS, day, asleepMin / 60.0)
                    val deep = list.flatMap { it.stages }.filter { it.stage == SleepSessionRecord.STAGE_TYPE_DEEP }.sumOf { java.time.Duration.between(it.startTime, it.endTime).toMinutes() }
                    val rem = list.flatMap { it.stages }.filter { it.stage == SleepSessionRecord.STAGE_TYPE_REM }.sumOf { java.time.Duration.between(it.startTime, it.endTime).toMinutes() }
                    if (deep > 0) add(HealthRepository.SLEEP_DEEP_MIN, day, deep.toDouble())
                    if (rem > 0) add(HealthRepository.SLEEP_REM_MIN, day, rem.toDouble())
                }
            }
            if (HealthPermission.getReadPermission(HeartRateVariabilityRmssdRecord::class) in granted) {
                hc.readRecords(ReadRecordsRequest(HeartRateVariabilityRmssdRecord::class, range)).records.groupBy { it.time.atZone(zone).toLocalDate() }
                    .forEach { (d, l) -> add(HealthRepository.HRV_MS, d, l.map { it.heartRateVariabilityMillis }.average()) }
            }
            if (HealthPermission.getReadPermission(RestingHeartRateRecord::class) in granted) {
                hc.readRecords(ReadRecordsRequest(RestingHeartRateRecord::class, range)).records.groupBy { it.time.atZone(zone).toLocalDate() }
                    .forEach { (d, l) -> add(HealthRepository.RESTING_HR, d, l.map { it.beatsPerMinute.toDouble() }.average()) }
            }
            if (HealthPermission.getReadPermission(OxygenSaturationRecord::class) in granted) {
                hc.readRecords(ReadRecordsRequest(OxygenSaturationRecord::class, range)).records.groupBy { it.time.atZone(zone).toLocalDate() }
                    .forEach { (d, l) -> add(HealthRepository.SPO2, d, l.map { it.percentage.value }.average()) }
            }
            if (HealthPermission.getReadPermission(StepsRecord::class) in granted) {
                for (i in 0..days) {
                    val d = today.minusDays(i.toLong())
                    val agg = hc.aggregate(AggregateRequest(setOf(StepsRecord.COUNT_TOTAL), TimeRangeFilter.between(d.atStartOfDay(zone).toInstant(), d.plusDays(1).atStartOfDay(zone).toInstant())))
                    agg[StepsRecord.COUNT_TOTAL]?.let { add(HealthRepository.STEPS, d, it.toDouble()) }
                }
            }
        } catch (t: Throwable) {
            Log.w("MyozaHealth", "sync failed: ${t.message}")
        }
        c.health.putAll(out)
        return out.size
    }

    /** Writes a completed Myoza workout to Health Connect (if permitted). */
    suspend fun writeWorkout(startMs: Long, endMs: Long, title: String) {
        val hc = client() ?: return
        if (HealthPermission.getWritePermission(ExerciseSessionRecord::class) !in granted()) return
        runCatching {
            hc.insertRecords(listOf(ExerciseSessionRecord(
                startTime = Instant.ofEpochMilli(startMs), startZoneOffset = ZoneOffset.systemDefault().rules.getOffset(Instant.ofEpochMilli(startMs)),
                endTime = Instant.ofEpochMilli(endMs), endZoneOffset = ZoneOffset.systemDefault().rules.getOffset(Instant.ofEpochMilli(endMs)),
                exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, title = title,
                metadata = Metadata.manualEntry(),
            )))
        }
    }

    /**
     * Mirrors a diary line to Health Connect (Samsung Health reads it from there). clientRecordId = diary id, so edits
     * replace the record and deletions remove it. Unknown nutrients are left out, never written as zero.
     */
    suspend fun writeFood(e: app.myoza.data.db.FoodLogEntity) {
        val hc = client() ?: return
        if (!c.settings.current().healthConnect) return
        val g = granted()
        val at = Instant.ofEpochMilli(e.loggedAt)
        val off = ZoneOffset.systemDefault().rules.getOffset(at)
        runCatching {
            if (e.deletedAt != null) {
                hc.deleteRecords(if (e.kind == "WATER") HydrationRecord::class else NutritionRecord::class, emptyList(), listOf(e.id)); return
            }
            if (e.kind == "WATER") {
                if (HealthPermission.getWritePermission(HydrationRecord::class) !in g) return
                hc.insertRecords(listOf(HydrationRecord(startTime = at, startZoneOffset = off, endTime = at.plusSeconds(60), endZoneOffset = off,
                    volume = androidx.health.connect.client.units.Volume.milliliters(e.grams ?: e.amount), metadata = Metadata.manualEntry(clientRecordId = e.id, clientRecordVersion = e.updatedAt))))
                return
            }
            if (HealthPermission.getWritePermission(NutritionRecord::class) !in g) return
            val n = c.food.nutrientsOf(e)
            val grams = androidx.health.connect.client.units.Mass::grams
            val milli = androidx.health.connect.client.units.Mass::milligrams
            val micro = androidx.health.connect.client.units.Mass::micrograms
            hc.insertRecords(listOf(NutritionRecord(
                startTime = at, startZoneOffset = off, endTime = at.plusSeconds(60), endZoneOffset = off, name = e.name,
                mealType = when (e.meal) { "BREAKFAST" -> MealType.MEAL_TYPE_BREAKFAST; "LUNCH" -> MealType.MEAL_TYPE_LUNCH; "DINNER" -> MealType.MEAL_TYPE_DINNER; else -> MealType.MEAL_TYPE_SNACK },
                energy = n.kcal?.let { androidx.health.connect.client.units.Energy.kilocalories(it) },
                protein = n.protein?.let(grams), totalCarbohydrate = n.carbs?.let(grams), totalFat = n.fat?.let(grams),
                dietaryFiber = n[app.myoza.domain.nutrition.N.FIBER]?.let(grams), sugar = n[app.myoza.domain.nutrition.N.SUGAR]?.let(grams),
                saturatedFat = n[app.myoza.domain.nutrition.N.SAT_FAT]?.let(grams), sodium = n[app.myoza.domain.nutrition.N.SODIUM]?.let(milli),
                potassium = n[app.myoza.domain.nutrition.N.POTASSIUM]?.let(milli), calcium = n[app.myoza.domain.nutrition.N.CALCIUM]?.let(milli),
                iron = n[app.myoza.domain.nutrition.N.IRON]?.let(milli), magnesium = n[app.myoza.domain.nutrition.N.MAGNESIUM]?.let(milli),
                vitaminC = n[app.myoza.domain.nutrition.N.VIT_C]?.let(milli), vitaminD = n[app.myoza.domain.nutrition.N.VIT_D]?.let(micro),
                vitaminB12 = n[app.myoza.domain.nutrition.N.VIT_B12]?.let(micro), caffeine = n[app.myoza.domain.nutrition.N.CAFFEINE]?.let(milli),
                metadata = Metadata.manualEntry(clientRecordId = e.id, clientRecordVersion = e.updatedAt),
            )))
        }
    }

    suspend fun readinessToday(): ReadinessEstimate? {
        val today = LocalDate.now().toEpochDay()
        val sleep = c.health.range(HealthRepository.SLEEP_HOURS, today, today).firstOrNull()?.value
        val hrv = c.health.range(HealthRepository.HRV_MS, today - 1, today).lastOrNull()?.value
        val rhr = c.health.range(HealthRepository.RESTING_HR, today - 1, today).lastOrNull()?.value
        val sessions = c.sessions.completed()
        val lastTwo = sessions.take(2).flatMap { c.sessions.setsForSession(it.sessionId) }.mapNotNull { it.difficulty }
        val daysSince = sessions.firstOrNull()?.let { (today - LocalDate.parse(it.date).toEpochDay()).toInt() }
        val discomfort = sessions.filter { LocalDate.parse(it.date).toEpochDay() >= today - 7 }.flatMap { c.sessions.setsForSession(it.sessionId) }.count { it.discomfort != "NONE" }
        val inputs = ReadinessInputs(
            sleepHours = sleep, sleepTargetHours = c.profiles.current().sleepTargetHours ?: 8.0,
            hrvMs = hrv, hrvBaselineMs = c.health.baseline(HealthRepository.HRV_MS, today),
            restingHr = rhr, restingHrBaseline = c.health.baseline(HealthRepository.RESTING_HR, today),
            recentDifficulty = lastTwo.takeIf { it.isNotEmpty() }?.average(), daysSinceLastSession = daysSince, recentDiscomfortReports = discomfort,
        )
        val est = ReadinessModel.estimate(inputs)
        return if (est.coverage == 0.0) null else est
    }
}
