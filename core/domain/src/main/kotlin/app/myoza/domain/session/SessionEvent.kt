package app.myoza.domain.session

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class Stage { PREPARE, WEIGH_IN, WARMUP, LIFTING, CARDIO, COOLDOWN, WELLNESS, SUMMARY }

@Serializable
enum class SetKind { WARMUP, WORKING, EXTRA }

@Serializable
enum class Discomfort { NONE, MILD, PAIN }

/** Which device produced an event. */
@Serializable
enum class Origin { PHONE, WATCH, IMPORT, TEST }

/**
 * Every change to a live workout is an immutable event. Both devices keep the full log and derive
 * state with [SessionReducer]; this makes offline recording, duplicate delivery and replays safe.
 *
 * Ordering: (lamport, origin, id). Lamport = max(seen)+1 on the producing device.
 */
@Serializable
sealed class SessionEvent {
    abstract val id: String
    abstract val sessionId: String
    abstract val at: Long
    abstract val lamport: Long
    abstract val origin: Origin

    @Serializable @SerialName("started")
    data class Started(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin, val plan: SessionPlan) : SessionEvent()

    @Serializable @SerialName("stage")
    data class StageChanged(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin, val stage: Stage) : SessionEvent()

    @Serializable @SerialName("select")
    data class ExerciseSelected(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin, val key: String) : SessionEvent()

    @Serializable @SerialName("postpone")
    data class ExercisePostponed(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin, val key: String, val reason: String? = null) : SessionEvent()

    @Serializable @SerialName("skip")
    data class ExerciseSkipped(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin, val key: String) : SessionEvent()

    @Serializable @SerialName("restore")
    data class ExerciseRestored(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin, val key: String) : SessionEvent()

    @Serializable @SerialName("substitute")
    data class ExerciseSubstituted(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin, val key: String, val exerciseId: String, val weightKg: Double? = null, val incrementKg: Double? = null) : SessionEvent()

    @Serializable @SerialName("machine")
    data class MachineChanged(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin, val key: String, val machineId: String?, val incrementKg: Double? = null) : SessionEvent()

    @Serializable @SerialName("weight")
    data class WeightChanged(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin, val key: String, val weightKg: Double?, val fromSetIndex: Int = 0) : SessionEvent()

    @Serializable @SerialName("reps")
    data class RepsChanged(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin, val key: String, val repMin: Int, val repMax: Int) : SessionEvent()

    @Serializable @SerialName("rest_cfg")
    data class RestConfigChanged(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin, val key: String, val restSec: Int) : SessionEvent()

    @Serializable @SerialName("set_add")
    data class SetAdded(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin, val key: String) : SessionEvent()

    @Serializable @SerialName("set_remove")
    data class SetRemoved(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin, val key: String) : SessionEvent()

    @Serializable @SerialName("set_start")
    data class SetStarted(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin, val key: String, val setId: String, val kind: SetKind = SetKind.WORKING, val weightKg: Double? = null) : SessionEvent()

    @Serializable @SerialName("set_end")
    data class SetEnded(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin, val setId: String, val sensorReps: Int? = null, val sensorConfidence: Double? = null, val avgHr: Int? = null, val maxHr: Int? = null) : SessionEvent()

    /** Sensor observations attached to a set after it ended (e.g. watch data when the phone ended the set). */
    @Serializable @SerialName("set_observed")
    data class SetObserved(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin, val setId: String, val sensorReps: Int? = null, val sensorConfidence: Double? = null, val avgHr: Int? = null, val maxHr: Int? = null) : SessionEvent()

    @Serializable @SerialName("set_confirm")
    data class SetConfirmed(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin, val setId: String, val reps: Int, val weightKg: Double?, val difficulty: Int?, val discomfort: Discomfort = Discomfort.NONE, val notes: String? = null) : SessionEvent()

    /** Manual entry of a set that was not timed (e.g. forgot to press start). */
    @Serializable @SerialName("set_log")
    data class SetLogged(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin, val key: String, val setId: String, val kind: SetKind, val reps: Int, val weightKg: Double?, val difficulty: Int?, val discomfort: Discomfort = Discomfort.NONE, val notes: String? = null) : SessionEvent()

    @Serializable @SerialName("set_delete")
    data class SetDeleted(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin, val setId: String) : SessionEvent()

    @Serializable @SerialName("rest_adjust")
    data class RestAdjusted(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin, val deltaSec: Int) : SessionEvent()

    @Serializable @SerialName("rest_skip")
    data class RestSkipped(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin) : SessionEvent()

    @Serializable @SerialName("pause")
    data class Paused(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin) : SessionEvent()

    @Serializable @SerialName("resume")
    data class Resumed(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin) : SessionEvent()

    @Serializable @SerialName("cardio_start")
    data class CardioStarted(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin) : SessionEvent()

    @Serializable @SerialName("cardio_end")
    data class CardioEnded(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin, val minutes: Double? = null, val avgRpm: Int? = null, val avgHr: Int? = null, val maxHr: Int? = null, val distanceKm: Double? = null, val kcal: Int? = null, val difficulty: Int? = null) : SessionEvent()

    @Serializable @SerialName("wellness_start")
    data class WellnessStarted(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin) : SessionEvent()

    @Serializable @SerialName("wellness_end")
    data class WellnessEnded(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin, val minutes: Double? = null) : SessionEvent()

    @Serializable @SerialName("note")
    data class NoteAdded(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin, val text: String) : SessionEvent()

    @Serializable @SerialName("weigh_in")
    data class WeighInRecorded(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin, val weightKg: Double, val measurementId: String? = null) : SessionEvent()

    @Serializable @SerialName("ended")
    data class Ended(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin, val early: Boolean = false) : SessionEvent()

    @Serializable @SerialName("discarded")
    data class Discarded(override val id: String, override val sessionId: String, override val at: Long, override val lamport: Long, override val origin: Origin) : SessionEvent()
}

val sessionEventOrder: Comparator<SessionEvent> =
    compareBy<SessionEvent>({ it.lamport }, { it.origin.ordinal }, { it.at }, { it.id })
