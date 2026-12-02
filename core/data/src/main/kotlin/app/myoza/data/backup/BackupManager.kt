package app.myoza.data.backup

import androidx.room.withTransaction
import app.myoza.data.db.*
import app.myoza.domain.MyozaJson
import kotlinx.serialization.Serializable

/**
 * Full local backup as one JSON document (".myoza-backup"). Progress photos are referenced by
 * path only; the app copies image files alongside when exporting to a folder/zip.
 * Import is additive and idempotent (primary keys are preserved; events are deduplicated).
 */
@Serializable
data class BackupV1(
    val format: String = "myoza-backup",
    val formatVersion: Int = 1,
    val dbVersion: Int,
    val createdAt: Long,
    val appVersion: String,
    val kv: List<KvRow>,
    val programmeVersions: List<ProgrammeRow>,
    val events: List<EventRow>,
    val machines: List<MachineRow>,
    val measurements: List<MeasurementRow>,
    val scaleProfiles: List<ScaleRow>,
    val photos: List<PhotoRow>,
    val reports: List<ReportRow>,
    val coachMemory: List<KvRow>,
    val chat: List<ChatRow>,
    val health: List<HealthRow>,
    val library: List<LibraryRow> = emptyList(),
    val foodLog: List<FoodLogRow> = emptyList(),
    val userFoods: List<FoodCacheRow> = emptyList(),
)

@Serializable data class KvRow(val key: String, val value: String, val updatedAt: Long)
@Serializable data class ProgrammeRow(val programmeId: String, val version: Int, val json: String, val createdAt: Long, val source: String, val summary: String, val rationale: String, val active: Boolean)
@Serializable data class EventRow(val eventId: String, val sessionId: String, val lamport: Long, val origin: String, val at: Long, val json: String)
@Serializable data class MachineRow(val id: String, val exerciseId: String, val name: String, val manufacturer: String, val model: String, val area: String, val photoPath: String?, val seatPosition: String, val backrest: String, val padPosition: String, val grip: String, val incrementKg: Double?, val weightStepKg: Double?, val minWeightKg: Double, val maxWeightKg: Double?, val notes: String, val isDefault: Boolean, val archived: Boolean, val createdAt: Long, val updatedAt: Long)
@Serializable data class MeasurementRow(val id: String, val takenAt: Long, val kind: String, val value: Double, val customLabel: String?, val scaleProfileId: String?, val source: String, val sessionId: String?, val groupId: String?, val notes: String?)
@Serializable data class ScaleRow(val id: String, val json: String, val archived: Boolean, val createdAt: Long)
@Serializable data class PhotoRow(val id: String, val takenAt: Long, val path: String, val pose: String, val notes: String?)
@Serializable data class ReportRow(val id: String, val type: String, val refId: String, val createdAt: Long, val language: String, val localJson: String, val aiText: String?, val aiModel: String?, val aiStatus: String, val read: Boolean)
@Serializable data class ChatRow(val id: String, val threadId: String, val role: String, val content: String, val at: Long)
@Serializable data class LibraryRow(val id: String, val kind: String, val title: String, val payload: String, val originId: String?, val originVersion: String?, val originKind: String, val keepPrivate: Boolean, val contributedHash: String?, val shareToken: String?, val favorite: Boolean, val useCount: Int, val lastUsedAt: Long?, val createdAt: Long, val updatedAt: Long, val deletedAt: Long?)
@Serializable data class FoodLogRow(val id: String, val day: String, val meal: String, val kind: String, val refId: String?, val name: String, val amount: Double, val unit: String, val grams: Double?, val nutrients: String, val confidence: String, val photoPath: String?, val note: String, val loggedAt: Long, val createdAt: Long, val updatedAt: Long, val deletedAt: Long?)
@Serializable data class FoodCacheRow(val id: String, val barcode: String?, val name: String, val brand: String?, val payload: String, val source: String, val fetchedAt: Long)
@Serializable data class HealthRow(val type: String, val epochDay: Long, val value: Double, val source: String, val updatedAt: Long)

class BackupManager(private val db: MyozaDatabase, private val appVersion: String, private val clock: () -> Long = System::currentTimeMillis) {

    /** Keys never included in backups (device-specific or secret). */
    private val excludedKeys = setOf("ai_keys", "device_id")

    suspend fun export(): String {
        val b = BackupV1(
            dbVersion = db.openHelper.readableDatabase.version,
            createdAt = clock(), appVersion = appVersion,
            kv = db.kv().all().filter { it.key !in excludedKeys && !it.key.startsWith("secret.") }.map { KvRow(it.key, it.value, it.updatedAt) },
            programmeVersions = db.programmes().all().reversed().map { ProgrammeRow(it.programmeId, it.version, it.json, it.createdAt, it.source, it.summary, it.rationale, it.active) },
            events = db.sessions().allEvents().map { EventRow(it.eventId, it.sessionId, it.lamport, it.origin, it.at, it.json) },
            machines = db.machines().all().map { MachineRow(it.id, it.exerciseId, it.name, it.manufacturer, it.model, it.area, it.photoPath, it.seatPosition, it.backrest, it.padPosition, it.grip, it.incrementKg, it.weightStepKg, it.minWeightKg, it.maxWeightKg, it.notes, it.isDefault, it.archived, it.createdAt, it.updatedAt) },
            measurements = db.body().measurements().map { MeasurementRow(it.id, it.takenAt, it.kind, it.value, it.customLabel, it.scaleProfileId, it.source, it.sessionId, it.groupId, it.notes) },
            scaleProfiles = db.body().scales().map { ScaleRow(it.id, it.json, it.archived, it.createdAt) },
            photos = db.body().photos().map { PhotoRow(it.id, it.takenAt, it.path, it.pose, it.notes) },
            reports = db.reports().all().map { ReportRow(it.id, it.type, it.refId, it.createdAt, it.language, it.localJson, it.aiText, it.aiModel, it.aiStatus, it.read) },
            coachMemory = db.reports().memory().map { KvRow(it.key, it.value, it.updatedAt) },
            chat = db.reports().allMessages().map { ChatRow(it.id, it.threadId, it.role, it.content, it.at) },
            health = db.health().all().map { HealthRow(it.type, it.epochDay, it.value, it.source, it.updatedAt) },
            library = db.library().all().map { LibraryRow(it.id, it.kind, it.title, it.payload, it.originId, it.originVersion, it.originKind, it.keepPrivate, it.contributedHash, it.shareToken, it.favorite, it.useCount, it.lastUsedAt, it.createdAt, it.updatedAt, it.deletedAt) },
            foodLog = db.food().all().map { FoodLogRow(it.id, it.day, it.meal, it.kind, it.refId, it.name, it.amount, it.unit, it.grams, it.nutrients, it.confidence, it.photoPath, it.note, it.loggedAt, it.createdAt, it.updatedAt, it.deletedAt) },
            // Only the user's own products: online lookups are re-fetchable caches.
            userFoods = db.food().userCache().map { FoodCacheRow(it.id, it.barcode, it.name, it.brand, it.payload, it.source, it.fetchedAt) },
        )
        return MyozaJson.encodeToString(BackupV1.serializer(), b)
    }

    data class ImportResult(val events: Int, val sessions: Int, val measurements: Int, val programmes: Int)

    /**
     * Restores a backup. Existing data is kept; rows with the same ids are overwritten by the backup.
     * Session projections are rebuilt afterwards by the caller via SessionRepository.refresh.
     */
    suspend fun import(json: String, preferNewer: Boolean = false): Pair<ImportResult, List<String>> {
        val b = MyozaJson.decodeFromString(BackupV1.serializer(), json)
        // Backups made before the product was renamed use the same schema under the former product name
        // ("<name>-backup", version 1); accept them so older cloud and file backups still restore.
        require(b.format == "myoza-backup" || (b.formatVersion == 1 && Regex("[a-z]+-backup").matches(b.format))) { "Not a Myoza backup" }
        require(b.formatVersion <= 1) { "Backup was created by a newer Myoza version" }
        var sessions = emptyList<String>()
        db.withTransaction {
            // preferNewer (cloud merge): keep whichever side changed a setting last.
            b.kv.forEach { r -> if (!preferNewer || (db.kv().get(r.key)?.updatedAt ?: 0L) < r.updatedAt) db.kv().put(KvEntity(r.key, r.value, r.updatedAt)) }
            val existingProgrammes = db.programmes().all().map { it.programmeId to it.version }.toSet()
            val newProgrammes = b.programmeVersions.filter { (it.programmeId to it.version) !in existingProgrammes }
            if (newProgrammes.any { it.active }) db.programmes().deactivateAll()
            newProgrammes.forEach { db.programmes().insert(ProgrammeVersionEntity(programmeId = it.programmeId, version = it.version, json = it.json, createdAt = it.createdAt, source = it.source, summary = it.summary, rationale = it.rationale, active = it.active)) }
            db.sessions().insertEvents(b.events.map { SessionEventEntity(it.eventId, it.sessionId, it.lamport, it.origin, it.at, it.json, synced = true) })
            sessions = b.events.map { it.sessionId }.distinct()
            b.machines.forEach { db.machines().upsert(MachineEntity(it.id, it.exerciseId, it.name, it.manufacturer, it.model, it.area, it.photoPath, it.seatPosition, it.backrest, it.padPosition, it.grip, it.incrementKg, it.weightStepKg, it.minWeightKg, it.maxWeightKg, it.notes, it.isDefault, it.archived, it.createdAt, it.updatedAt)) }
            db.body().upsertMeasurements(b.measurements.map { MeasurementEntity(it.id, it.takenAt, it.kind, it.value, it.customLabel, it.scaleProfileId, it.source, it.sessionId, it.groupId, it.notes) })
            b.scaleProfiles.forEach { db.body().upsertScale(ScaleProfileEntity(it.id, it.json, it.archived, it.createdAt)) }
            b.photos.forEach { db.body().upsertPhoto(ProgressPhotoEntity(it.id, it.takenAt, it.path, it.pose, it.notes)) }
            b.reports.forEach { db.reports().upsert(ReportEntity(it.id, it.type, it.refId, it.createdAt, it.language, it.localJson, it.aiText, it.aiModel, it.aiStatus, read = it.read)) }
            b.coachMemory.forEach { db.reports().putMemory(CoachMemoryEntity(it.key, it.value, it.updatedAt)) }
            b.chat.forEach { db.reports().putMessage(ChatMessageEntity(it.id, it.threadId, it.role, it.content, it.at)) }
            db.health().upsert(b.health.map { HealthMetricEntity(type = it.type, epochDay = it.epochDay, value = it.value, source = it.source, updatedAt = it.updatedAt) })
            // Library items and diary lines carry updatedAt: on a merge keep whichever side changed last (deletions are soft).
            b.library.forEach { r ->
                if (!preferNewer || (db.library().get(r.id)?.updatedAt ?: 0L) < r.updatedAt)
                    db.library().upsert(LibraryItemEntity(r.id, r.kind, r.title, r.payload, r.originId, r.originVersion, r.originKind, r.keepPrivate, r.contributedHash, r.shareToken, r.favorite, r.useCount, r.lastUsedAt, r.createdAt, r.updatedAt, r.deletedAt))
            }
            b.foodLog.forEach { r ->
                if (!preferNewer || (db.food().get(r.id)?.updatedAt ?: 0L) < r.updatedAt)
                    db.food().upsertLog(FoodLogEntity(r.id, r.day, r.meal, r.kind, r.refId, r.name, r.amount, r.unit, r.grams, r.nutrients, r.confidence, r.photoPath, r.note, r.loggedAt, r.createdAt, r.updatedAt, r.deletedAt))
            }
            db.food().cacheAll(b.userFoods.map { FoodCacheEntity(it.id, it.barcode, it.name, it.brand, it.payload, it.source, it.fetchedAt) })
        }
        return ImportResult(b.events.size, sessions.size, b.measurements.size, b.programmeVersions.size) to sessions
    }
}
