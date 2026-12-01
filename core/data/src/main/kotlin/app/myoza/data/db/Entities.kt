package app.myoza.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Generic key/value store for settings, profile and other small JSON documents. */
@Entity(tableName = "kv")
data class KvEntity(@PrimaryKey val key: String, val value: String, val updatedAt: Long)

@Entity(tableName = "programme_versions", indices = [Index("programmeId"), Index("active")])
data class ProgrammeVersionEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val programmeId: String,
    val version: Int,
    val json: String,
    val createdAt: Long,
    /** user, coach, import, template, onboarding, revert */
    val source: String,
    val summary: String = "",
    val rationale: String = "",
    val active: Boolean,
)

/** Append-only workout event log (source of truth for sessions). */
@Entity(tableName = "session_events", indices = [Index("sessionId")])
data class SessionEventEntity(
    @PrimaryKey val eventId: String,
    val sessionId: String,
    val lamport: Long,
    val origin: String,
    val at: Long,
    val json: String,
    /** Has this event been acknowledged by the paired device? */
    val synced: Boolean = false,
)

@Entity(tableName = "sessions", indices = [Index("date"), Index("status")])
data class SessionEntity(
    @PrimaryKey val sessionId: String,
    val date: String,
    val workoutId: String,
    val workoutName: String,
    val programmeId: String,
    val programmeVersion: Int,
    /** ACTIVE, COMPLETED, DISCARDED */
    val status: String,
    val startedAt: Long,
    val endedAt: Long?,
    val completedSets: Int = 0,
    val plannedSets: Int = 0,
    val volumeKg: Double = 0.0,
    val durationMin: Int = 0,
    val cardioMin: Double? = null,
    val summaryJson: String? = null,
)

/** Projection of confirmed sets for fast history/analytics queries. Rebuilt from events. */
@Entity(tableName = "set_records", indices = [Index("exerciseId"), Index("sessionId"), Index("epochDay")])
data class SetRecordEntity(
    @PrimaryKey val setId: String,
    val sessionId: String,
    val epochDay: Long,
    val exerciseKey: String,
    val exerciseId: String,
    val machineId: String?,
    val kind: String,
    val ordinal: Int,
    val weightKg: Double?,
    val reps: Int,
    val difficulty: Int?,
    val discomfort: String,
    val startedAt: Long?,
    val endedAt: Long?,
    val sensorReps: Int?,
    val avgHr: Int?,
    val maxHr: Int?,
    val notes: String?,
)

@Entity(tableName = "machines", indices = [Index("exerciseId")])
data class MachineEntity(
    @PrimaryKey val id: String,
    val exerciseId: String,
    val name: String,
    val manufacturer: String = "",
    val model: String = "",
    val area: String = "",
    val photoPath: String? = null,
    val seatPosition: String = "",
    val backrest: String = "",
    val padPosition: String = "",
    val grip: String = "",
    val incrementKg: Double? = null,
    val weightStepKg: Double? = null,
    val minWeightKg: Double = 0.0,
    val maxWeightKg: Double? = null,
    val notes: String = "",
    val isDefault: Boolean = true,
    val archived: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(tableName = "measurements", indices = [Index("kind"), Index("takenAt")])
data class MeasurementEntity(
    @PrimaryKey val id: String,
    val takenAt: Long,
    val kind: String,
    val value: Double,
    val customLabel: String? = null,
    val scaleProfileId: String? = null,
    /** MANUAL, HEALTH_CONNECT, SCALE_IMPORT */
    val source: String = "MANUAL",
    val sessionId: String? = null,
    val groupId: String? = null,
    val notes: String? = null,
)

@Entity(tableName = "scale_profiles")
data class ScaleProfileEntity(@PrimaryKey val id: String, val json: String, val archived: Boolean, val createdAt: Long)

@Entity(tableName = "progress_photos", indices = [Index("takenAt")])
data class ProgressPhotoEntity(@PrimaryKey val id: String, val takenAt: Long, val path: String, val pose: String, val notes: String? = null)

@Entity(tableName = "reports", indices = [Index(value = ["type", "refId"], unique = true)])
data class ReportEntity(
    @PrimaryKey val id: String,
    /** WORKOUT, WEEKLY_FRIDAY, WEEKLY_MONDAY */
    val type: String,
    val refId: String,
    val createdAt: Long,
    val language: String,
    val localJson: String,
    val aiText: String? = null,
    val aiModel: String? = null,
    /** PENDING, DONE, FAILED, SKIPPED */
    val aiStatus: String = "PENDING",
    val aiError: String? = null,
    val attempts: Int = 0,
    val read: Boolean = false,
)

@Entity(tableName = "ai_usage", indices = [Index("at")])
data class AiUsageEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val at: Long,
    val provider: String,
    val model: String,
    val purpose: String,
    val inputTokens: Int,
    val outputTokens: Int,
    val cachedTokens: Int = 0,
    val costUsd: Double,
    val success: Boolean,
    val latencyMs: Long = 0,
)

@Entity(tableName = "coach_memory")
data class CoachMemoryEntity(@PrimaryKey val key: String, val value: String, val updatedAt: Long)

@Entity(tableName = "chat_messages", indices = [Index("threadId")])
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val threadId: String,
    /** user, assistant, system */
    val role: String,
    val content: String,
    val at: Long,
)

/** Cached daily health metrics (sleep, hrv, resting HR, steps...) from Health Connect or the watch. */
@Entity(tableName = "health_metrics", indices = [Index(value = ["type", "epochDay"], unique = true)])
data class HealthMetricEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val type: String,
    val epochDay: Long,
    val value: Double,
    val source: String,
    val updatedAt: Long,
)

/**
 * Personal library: reusable content the user created, forked ("Make it mine") or imported — exercises, workouts,
 * programmes, foods, recipes, meals, meal plans, supplements, medications. [payload] is the type-specific JSON
 * (see app.myoza.domain.content). History never lives here: forking copies only the template.
 */
@Entity(tableName = "library_items", indices = [Index("kind"), Index("originId"), Index("updatedAt")])
data class LibraryItemEntity(
    @PrimaryKey val id: String,
    /** EXERCISE, WORKOUT, PROGRAMME, FOOD, RECIPE, MEAL, MEAL_PLAN, SUPPLEMENT, MEDICATION */
    val kind: String,
    val title: String,
    val payload: String,
    /** Official/catalogue/content-pack id this was made from (fork), null when created from scratch. */
    val originId: String? = null,
    val originVersion: String? = null,
    /** OFFICIAL, REPDB, PACK, IMPORT, AI, SCRATCH */
    val originKind: String = "SCRATCH",
    /** Excluded from automatic contributions (user chose "keep private"). */
    val keepPrivate: Boolean = false,
    /** Hash of the payload last sent to the owner's review queue (avoids re-sending unchanged items). */
    val contributedHash: String? = null,
    /** Token of a private share link, if the user created one. */
    val shareToken: String? = null,
    val favorite: Boolean = false,
    val useCount: Int = 0,
    val lastUsedAt: Long? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
)

/** One diary line (food, recipe portion, meal, quick calories, water, supplement, medication, drink). */
@Entity(tableName = "food_log", indices = [Index("day"), Index("refId"), Index("loggedAt")])
data class FoodLogEntity(
    @PrimaryKey val id: String,
    /** Local calendar day, yyyy-MM-dd. */
    val day: String,
    /** BREAKFAST, LUNCH, DINNER, SNACK */
    val meal: String,
    /** FOOD, RECIPE, MEAL, QUICK, WATER, SUPPLEMENT, MEDICATION, DRINK */
    val kind: String,
    val refId: String? = null,
    val name: String,
    val amount: Double,
    /** g, ml, serving, piece, tbsp, … */
    val unit: String,
    /** Resolved weight (or ml for drinks); null when unknown. */
    val grams: Double? = null,
    /** JSON snapshot of this entry's nutrients (missing key = unknown, never zero). */
    val nutrients: String,
    /** EXACT, LABEL, ESTIMATE, PHOTO */
    val confidence: String = "EXACT",
    val photoPath: String? = null,
    val note: String = "",
    val loggedAt: Long,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
)

/** Packaged products fetched online (barcode lookups) or from downloaded region packs, cached for offline use. */
@Entity(tableName = "food_cache", indices = [Index("barcode")])
data class FoodCacheEntity(
    @PrimaryKey val id: String,
    val barcode: String? = null,
    val name: String,
    val brand: String? = null,
    /** JSON app.myoza.domain.nutrition.Food */
    val payload: String,
    /** OFF, USDA_BRANDED, LABEL_OCR, USER */
    val source: String,
    val fetchedAt: Long,
)
