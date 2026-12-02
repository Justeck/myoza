package app.myoza.phone.workout

import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import app.myoza.data.repo.InvalidProgrammeException
import app.myoza.data.settings.WeightUnit
import app.myoza.domain.MyozaJson
import app.myoza.domain.connect.MyozaBundle
import app.myoza.domain.connect.MyozaConnect
import app.myoza.domain.connect.ParsedImport
import app.myoza.domain.model.ProgrammeDefinition
import app.myoza.domain.model.WorkoutTemplate
import app.myoza.domain.programme.BuiltInProgrammes
import app.myoza.domain.programme.SessionEstimator
import app.myoza.domain.session.MachineInfo
import app.myoza.domain.session.PlannerContext
import app.myoza.domain.session.SessionPlan
import app.myoza.domain.session.SessionPlanner
import app.myoza.phone.AppContainer
import app.myoza.sync.TodayPayload
import app.myoza.sync.WatchExerciseText
import app.myoza.sync.WatchSettings
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.UUID

data class TodayInfo(
    val date: LocalDate,
    val programme: ProgrammeDefinition?,
    val workout: WorkoutTemplate?,
    val nextDate: LocalDate?,
    val nextWorkout: WorkoutTemplate?,
    val completedSessions: Int,
    val inAdaptation: Boolean,
    val adaptationTotal: Int?,
    val estimatedMinutes: Int?,
    val doneToday: Boolean,
) {
    val isRestDay get() = workout == null
}

/** Decides what happens today and turns the programme into a concrete session plan. */
class TodayPlanner(private val c: AppContainer) {

    suspend fun info(date: LocalDate = LocalDate.now()): TodayInfo {
        val p = c.programmes.current()
        val completed = p?.let { c.sessions.completedCount(it.id) } ?: 0
        val workout = p?.workoutFor(date.dayOfWeek.value)
        var next: Pair<LocalDate, WorkoutTemplate>? = null
        if (p != null) for (i in 1..7) {
            val d = date.plusDays(i.toLong())
            p.workoutFor(d.dayOfWeek.value)?.let { next = d to it; break }
        }
        val adapting = p?.let { SessionPlanner.inAdaptation(it, completed) } ?: false
        val doneToday = c.sessions.completedBetween(date, date).isNotEmpty()
        val est = workout?.let { SessionEstimator.totalMinutes(it, includeWellness = false, maxSets = if (adapting) p.adaptation?.maxSetsPerExercise else null) }
        return TodayInfo(date, p, workout, next?.first, next?.second, completed, adapting, p?.adaptation?.sessions, est, doneToday)
    }

    private fun overridesKey(date: LocalDate, workoutId: String) = "preworkout.$date.$workoutId"
    private val overridesSer = MapSerializer(String.serializer(), Double.serializer().nullable)

    suspend fun overrides(date: LocalDate, workoutId: String): Map<String, Double?> = c.kv.get(overridesKey(date, workoutId), overridesSer) ?: emptyMap()
    suspend fun setOverride(date: LocalDate, workoutId: String, key: String, kg: Double?) {
        val m = overrides(date, workoutId).toMutableMap(); m[key] = kg
        c.kv.put(overridesKey(date, workoutId), overridesSer, m)
        publishToday()
    }

    /** Starts a workout from My library as a one-off session (progression, machines and readiness still apply). */
    suspend fun startLibraryWorkout(template: app.myoza.domain.model.WorkoutTemplate): String? {
        c.sessions.activeSession()?.let { return it.sessionId }
        val base = c.programmes.current() ?: return null
        val plan = plan(LocalDate.now(), template.id, programmeOverride = base.copy(workouts = base.workouts.filter { it.id != template.id } + template)) ?: return null
        c.workout.start(plan)
        ContextCompat.startForegroundService(c.appContext, Intent(c.appContext, WorkoutService::class.java))
        publishToday()
        return plan.sessionId
    }

    suspend fun plan(date: LocalDate, workoutId: String, sessionId: String = UUID.randomUUID().toString(), programmeOverride: app.myoza.domain.model.ProgrammeDefinition? = null): SessionPlan? {
        val p = programmeOverride ?: c.programmes.current() ?: return null
        if (p.workout(workoutId) == null) return null
        val completed = c.sessions.completedCount(p.id)
        val machineCache = mutableMapOf<String, MachineInfo?>()
        val history = p.workouts.flatMap { it.exercises }.map { it.exerciseId }.distinct().associateWith { c.sessions.exposures(it) }
        val previous = p.workouts.flatMap { it.exercises }.map { it.exerciseId }.distinct().associateWith { c.sessions.previous(it) }
        for (ex in p.workouts.flatMap { it.exercises }) {
            machineCache.getOrPut(ex.exerciseId) { c.machines.defaultFor(ex.exerciseId)?.let { m -> MachineInfo(m.id, m.incrementKg, m.weightStepKg, m.minWeightKg) } }
        }
        val readiness = runCatching { c.healthManager.readinessToday()?.score }.getOrNull()
        return SessionPlanner.plan(
            PlannerContext(
                programme = p, workoutId = workoutId, date = date.toString(), completedSessions = completed,
                history = { history[it] ?: emptyList() }, previous = { previous[it] }, machine = { machineCache[it] },
                readiness = readiness, weightOverrides = overrides(date, workoutId),
            ),
            sessionId,
        )
    }

    /** Starts today's (or a manually chosen) workout and the foreground workout service. */
    suspend fun startWorkout(date: LocalDate, workoutId: String): String? {
        c.sessions.activeSession()?.let { return it.sessionId }
        val plan = plan(date, workoutId) ?: return null
        c.workout.start(plan)
        ContextCompat.startForegroundService(c.appContext, Intent(c.appContext, WorkoutService::class.java))
        publishToday()
        return plan.sessionId
    }

    /** Sends today's plan and settings to the watch. Safe to call often. */
    private suspend fun watchNutrition(day: String): app.myoza.sync.WatchNutrition? {
        val entries = c.food.day(day)
        val usualMeal = c.nutrition.usual(c.nutrition.mealForNow(), 3)
        val supps = c.supplements.mine()
        if (entries.isEmpty() && usualMeal.isEmpty() && supps.isEmpty()) return null
        val t = c.nutrition.targetsFor(day)
        val tot = c.nutrition.totals(entries)
        val taken = c.supplements.takenToday(day)
        return app.myoza.sync.WatchNutrition(
            kcal = (tot.nutrients.kcal ?: 0.0).toInt(), kcalTarget = t.kcal.toInt(), protein = (tot.nutrients.protein ?: 0.0).toInt(), proteinTarget = t.protein.toInt(),
            waterMl = tot.waterMl.toInt(), waterTargetMl = t.waterMl.toInt(), showNumbers = c.settings.current().nutritionNumbers,
            usual = usualMeal.map { app.myoza.sync.WatchUsual(it.id, it.name.take(28), (c.food.nutrientsOf(it).kcal ?: 0.0).toInt()) },
            supplementsDue = supps.filter { it.first !in taken && it.second.schedule != "AS_NEEDED" }.take(3).map { app.myoza.sync.WatchUsual(it.first, it.second.name.take(24), 0) },
        )
    }

    suspend fun publishToday() {
        try {
            val s = c.settings.current()
            val date = LocalDate.now()
            val info = info(date)
            val active = c.sessions.activeSession()
            val plan = when {
                active != null -> c.sessions.state(active.sessionId)?.plan
                info.workout != null && !info.doneToday -> plan(date, info.workout.id)
                else -> null
            }
            val lang = app.myoza.phone.i18n.ExerciseTexts.normalize(if (s.uiLanguage == "system") java.util.Locale.getDefault().toLanguageTag() else s.uiLanguage)
            val ids = buildSet {
                plan?.exercises?.forEach { add(it.exerciseId); addAll(app.myoza.domain.model.ExerciseCatalog.alternativesFor(it.exerciseId).take(4).map { a -> a.id }) }
            }
            val texts = ids.associateWith { id ->
                val t = c.texts.text(id, lang)
                WatchExerciseText(t?.shortName ?: c.texts.name(id, lang), c.texts.machineName(id, lang, s.machineLanguage), t?.commonMistake ?: "", t?.cues?.firstOrNull() ?: "")
            }
            c.wearSync.publishToday(
                TodayPayload(
                    date = date.toString(), isRestDay = info.isRestDay && active == null,
                    workoutName = plan?.workoutName ?: info.workout?.name, focus = info.workout?.focus,
                    plan = plan, nextWorkoutLabel = info.nextWorkout?.let { "${info.nextDate?.dayOfWeek?.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.forLanguageTag(lang))?.uppercase(java.util.Locale.forLanguageTag(lang))} · ${it.name}" },
                    // Unscheduled sessions ("train anyway", library workouts): estimate from the workout actually running.
                    estimatedMinutes = info.estimatedMinutes ?: plan?.let { pl ->
                        c.programmes.current()?.workouts?.firstOrNull { it.id == pl.workoutId }?.let { SessionEstimator.totalMinutes(it, includeWellness = false) }
                    }, activeSessionId = active?.sessionId, texts = texts,
                    settings = WatchSettings(units = s.units.name, repDetection = s.repDetection, haptics = s.haptics, themeId = s.themeId, language = lang, machineLanguage = s.machineLanguage),
                    generatedAt = System.currentTimeMillis(),
                    nutrition = runCatching { watchNutrition(date.toString()) }.getOrNull(),
                    phone = app.myoza.sync.PeerInfo(app.myoza.sync.WearPaths.PROTOCOL_VERSION, app.myoza.sync.WearPaths.MIN_PEER_PROTOCOL,
                        app.myoza.phone.BuildConfig.VERSION_CODE, app.myoza.phone.BuildConfig.VERSION_NAME, app.myoza.domain.compat.Compat.DATA_VERSION),
                ),
            )
        } catch (t: Throwable) {
            Log.w("Myoza", "publishToday failed", t)
        }
    }

    // ----------------------------------------------------------------- setup / seeding

    /** Personal configuration bundled from ~/.myoza/personal-assets (owner's builds only). */
    fun personalSeed(): MyozaBundle? = runCatching {
        c.appContext.assets.open("seed/personal.myoza").bufferedReader().use { it.readText() }
    }.getOrNull()?.let { (MyozaConnect.parse(it) as? ParsedImport.Bundle)?.bundle }

    /** Applies a validated bundle: profile, preferences, programme (falls back to the built-in template). */
    suspend fun applyBundle(bundle: MyozaBundle, source: String, defaultProgramme: ProgrammeDefinition? = null): Result<Unit> {
        bundle.profile?.let { c.profiles.set(it) }
        bundle.scaleProfiles.forEach { c.body.saveScale(it) }
        val programme = bundle.programme ?: defaultProgramme
        if (programme != null) {
            val strict = c.profiles.current().constraints.filter { it.strict }
            val r = c.programmes.activate(programme, source, bundle.title.ifBlank { programme.name }, bundle.notes, strict)
            if (r.isFailure) return Result.failure(r.exceptionOrNull() ?: InvalidProgrammeException(app.myoza.domain.programme.ValidationResult(emptyList())))
        }
        // Preferences last: a language change recreates the activity.
        bundle.preferences?.let { pref ->
            c.settings.update { s ->
                s.copy(
                    uiLanguage = pref.uiLanguage ?: s.uiLanguage, machineLanguage = pref.machineLanguage ?: s.machineLanguage,
                    themeId = pref.themeId ?: s.themeId, discreetMode = pref.discreetMode ?: s.discreetMode,
                    units = pref.units?.let { u -> runCatching { WeightUnit.valueOf(u) }.getOrNull() } ?: s.units,
                )
            }
        }
        publishToday()
        return Result.success(Unit)
    }

    suspend fun applyPersonalSeed(): Boolean {
        val seed = personalSeed() ?: return false
        android.util.Log.i("Myoza", "Applying personal seed")
        val r = applyBundle(seed.copy(preferences = null), "personal_seed", BuiltInProgrammes.upperLowerAesthetic)
        if (r.isSuccess) {
            c.settings.update { it.copy(personalSeedApplied = true, onboardingComplete = true) }
            seed.preferences?.let { applyBundle(MyozaBundle(preferences = it), "personal_seed") }
        }
        if (r.isFailure) android.util.Log.w("Myoza", "seed failed", r.exceptionOrNull()) else android.util.Log.i("Myoza", "Personal seed applied")
        return r.isSuccess
    }

    companion object {
        fun isWeekend(d: LocalDate) = d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY
        @Suppress("unused") private val json = MyozaJson
    }
}
