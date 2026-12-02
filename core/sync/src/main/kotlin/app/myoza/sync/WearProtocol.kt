package app.myoza.sync

import app.myoza.domain.session.PlannedExercise
import app.myoza.domain.session.SessionPlan
import kotlinx.serialization.Serializable

/**
 * Wearable Data Layer protocol (version 1).
 *
 *  /rm/ev/{sessionId}/{eventId}   DataItem, both directions — one immutable SessionEvent (JSON).
 *                                 Replicated by Play services with store-and-forward, so
 *                                 disconnections never lose events. Duplicates are ignored by id.
 *  /rm/today                      DataItem, phone → watch — [TodayPayload] (plan for today, settings).
 *  /rm/evf                        Message, both directions — the same SessionEvent sent directly for
 *                                 low latency while connected. Best effort; the DataItem stays the
 *                                 source of truth, and duplicates are ignored by id.
 *  /rm/hr                         Message, watch → phone — live heart rate (non-persistent).
 *  /rm/ping                       Message, either way — connectivity probe, answered with /rm/pong.
 *
 * Capabilities: phone advertises "myoza_phone", watch advertises "myoza_watch".
 */
object WearPaths {
    const val PREFIX = "/rm"
    const val EVENT_PREFIX = "/rm/ev/"
    const val TODAY = "/rm/today"
    const val EVENT_FAST = "/rm/evf"
    const val HEART_RATE = "/rm/hr"
    const val PING = "/rm/ping"
    const val PONG = "/rm/pong"
    const val OPEN_PHONE = "/rm/open"
    /** Watch → phone food actions (water, repeat a usual item, take a supplement). */
    const val FOOD = "/rm/food"
    const val CAP_PHONE = "myoza_phone"
    const val CAP_WATCH = "myoza_watch"
    const val PROTOCOL_VERSION = 1

    fun eventPath(sessionId: String, eventId: String) = "$EVENT_PREFIX$sessionId/$eventId"
}

@Serializable
data class WatchSettings(
    val units: String = "KG",
    val repDetection: Boolean = true,
    val haptics: Boolean = true,
    val themeId: String = "ember",
    val language: String = "en",
    val machineLanguage: String = "off",
)

/** Localised exercise strings the watch needs (it has no catalogue text of its own). */
@Serializable
data class WatchExerciseText(val name: String, val machineName: String? = null, val mistake: String = "", val cue: String = "")

@Serializable
data class TodayPayload(
    val protocol: Int = WearPaths.PROTOCOL_VERSION,
    val date: String,
    val isRestDay: Boolean,
    val workoutName: String? = null,
    val focus: String? = null,
    /** Pre-planned session (recommended weights included) so the watch can start offline. */
    val plan: SessionPlan? = null,
    val nextWorkoutLabel: String? = null,
    val estimatedMinutes: Int? = null,
    val activeSessionId: String? = null,
    val texts: Map<String, WatchExerciseText> = emptyMap(),
    val settings: WatchSettings = WatchSettings(),
    val generatedAt: Long,
    /** Today's food summary for the watch food page (null when nutrition is not used yet). */
    val nutrition: WatchNutrition? = null,
)

@Serializable
data class WatchUsual(val entryId: String, val name: String, val kcal: Int)

@Serializable
data class WatchNutrition(
    val kcal: Int, val kcalTarget: Int, val protein: Int, val proteinTarget: Int, val waterMl: Int, val waterTargetMl: Int,
    val showNumbers: Boolean = true, val usual: List<WatchUsual> = emptyList(), val supplementsDue: List<WatchUsual> = emptyList(),
)

/** action = WATER (ml), REPEAT (entryId), SUPPLEMENT (entryId = library id). */
@Serializable
data class WatchFoodAction(val action: String, val ml: Int = 0, val entryId: String = "")

@Serializable
data class HeartRateSample(val bpm: Int, val at: Long)

fun SessionPlan.exerciseIds(): Set<String> = exercises.map(PlannedExercise::exerciseId).toSet()
