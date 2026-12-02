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
    /**
     * Phone↔watch protocol. Messages only ever gain optional fields, so both sides stay compatible; bump only for a
     * breaking change, and raise [MIN_PEER_PROTOCOL] to the oldest peer protocol this build still works with.
     */
    const val PROTOCOL_VERSION = 1
    const val MIN_PEER_PROTOCOL = 1

    fun eventPath(sessionId: String, eventId: String) = "$EVENT_PREFIX$sessionId/$eventId"
}

/** Version of the app on the other device (watch → phone in PING, phone → watch in [TodayPayload]). */
@Serializable
data class PeerInfo(
    val protocol: Int = 1,
    val minPeerProtocol: Int = 1,
    val build: Int = 0,
    val version: String = "",
    val dataVersion: Int = 1,
) {
    /** This device should be updated: the peer no longer works with our protocol. */
    fun requiresUpdateOfMe(): Boolean = WearPaths.PROTOCOL_VERSION < minPeerProtocol
    /** The peer should be updated: we no longer work with its protocol. */
    fun requiresUpdateOfPeer(): Boolean = protocol < WearPaths.MIN_PEER_PROTOCOL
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
    /** The phone app's version (null from phones older than 0.5.1). */
    val phone: PeerInfo? = null,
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
