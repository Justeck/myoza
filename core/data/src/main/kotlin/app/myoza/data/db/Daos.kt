package app.myoza.data.db

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface KvDao {
    @Query("SELECT * FROM kv WHERE `key` = :key") suspend fun get(key: String): KvEntity?
    @Query("SELECT * FROM kv WHERE `key` = :key") fun observe(key: String): Flow<KvEntity?>
    @Query("SELECT * FROM kv") suspend fun all(): List<KvEntity>
    @Upsert suspend fun put(e: KvEntity)
    @Query("DELETE FROM kv WHERE `key` = :key") suspend fun delete(key: String)
}

@Dao
interface ProgrammeDao {
    @Query("SELECT * FROM programme_versions WHERE active = 1 ORDER BY rowId DESC LIMIT 1") fun observeActive(): Flow<ProgrammeVersionEntity?>
    @Query("SELECT * FROM programme_versions WHERE active = 1 ORDER BY rowId DESC LIMIT 1") suspend fun active(): ProgrammeVersionEntity?
    @Query("SELECT * FROM programme_versions ORDER BY rowId DESC") fun observeAll(): Flow<List<ProgrammeVersionEntity>>
    @Query("SELECT * FROM programme_versions ORDER BY rowId DESC") suspend fun all(): List<ProgrammeVersionEntity>
    @Query("SELECT * FROM programme_versions WHERE rowId = :rowId") suspend fun byRow(rowId: Long): ProgrammeVersionEntity?
    @Query("UPDATE programme_versions SET active = 0") suspend fun deactivateAll()
    @Insert suspend fun insert(e: ProgrammeVersionEntity): Long
    @Transaction suspend fun activate(e: ProgrammeVersionEntity): Long { deactivateAll(); return insert(e.copy(active = true)) }
    @Query("SELECT MAX(version) FROM programme_versions WHERE programmeId = :programmeId") suspend fun maxVersion(programmeId: String): Int?
}

@Dao
interface SessionDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertEvent(e: SessionEventEntity): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertEvents(e: List<SessionEventEntity>): List<Long>
    @Query("SELECT * FROM session_events WHERE sessionId = :sessionId ORDER BY lamport, at") suspend fun events(sessionId: String): List<SessionEventEntity>
    @Query("SELECT * FROM session_events WHERE sessionId = :sessionId ORDER BY lamport, at") fun observeEvents(sessionId: String): Flow<List<SessionEventEntity>>
    @Query("SELECT * FROM session_events WHERE synced = 0 ORDER BY lamport") suspend fun unsynced(): List<SessionEventEntity>
    @Query("UPDATE session_events SET synced = 1 WHERE eventId IN (:ids)") suspend fun markSynced(ids: List<String>)
    @Query("SELECT MAX(lamport) FROM session_events") suspend fun maxLamport(): Long?
    @Query("SELECT * FROM session_events") suspend fun allEvents(): List<SessionEventEntity>

    @Upsert suspend fun upsertSession(s: SessionEntity)
    @Query("SELECT * FROM sessions WHERE sessionId = :id") suspend fun session(id: String): SessionEntity?
    @Query("SELECT * FROM sessions WHERE sessionId = :id") fun observeSession(id: String): Flow<SessionEntity?>
    @Query("SELECT * FROM sessions WHERE status = 'ACTIVE' ORDER BY startedAt DESC LIMIT 1") fun observeActive(): Flow<SessionEntity?>
    @Query("SELECT * FROM sessions WHERE status = 'ACTIVE' ORDER BY startedAt DESC LIMIT 1") suspend fun active(): SessionEntity?
    @Query("SELECT * FROM sessions WHERE status = 'COMPLETED' ORDER BY startedAt DESC") fun observeCompleted(): Flow<List<SessionEntity>>
    @Query("SELECT * FROM sessions WHERE status = 'COMPLETED' ORDER BY startedAt DESC") suspend fun completed(): List<SessionEntity>
    @Query("SELECT COUNT(*) FROM sessions WHERE status = 'COMPLETED' AND programmeId = :programmeId") suspend fun completedCount(programmeId: String): Int
    @Query("SELECT * FROM sessions WHERE status = 'COMPLETED' AND date BETWEEN :from AND :to ORDER BY startedAt") suspend fun completedBetween(from: String, to: String): List<SessionEntity>
    @Query("SELECT * FROM sessions ORDER BY startedAt DESC") suspend fun allSessions(): List<SessionEntity>

    @Query("DELETE FROM set_records WHERE sessionId = :sessionId") suspend fun clearSets(sessionId: String)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertSets(sets: List<SetRecordEntity>)
    @Transaction suspend fun replaceSets(sessionId: String, sets: List<SetRecordEntity>) { clearSets(sessionId); insertSets(sets) }
    @Query("SELECT s.* FROM set_records s JOIN sessions x ON s.sessionId = x.sessionId WHERE s.exerciseId = :exerciseId AND x.status = 'COMPLETED' ORDER BY s.epochDay DESC, s.ordinal ASC") suspend fun setsForExercise(exerciseId: String): List<SetRecordEntity>
    @Query("SELECT s.* FROM set_records s JOIN sessions x ON s.sessionId = x.sessionId WHERE x.status = 'COMPLETED' ORDER BY s.epochDay DESC, s.ordinal ASC") fun observeAllSets(): Flow<List<SetRecordEntity>>
    @Query("SELECT s.* FROM set_records s JOIN sessions x ON s.sessionId = x.sessionId WHERE x.status = 'COMPLETED' ORDER BY s.epochDay DESC, s.ordinal ASC") suspend fun allSets(): List<SetRecordEntity>
    @Query("SELECT * FROM set_records WHERE sessionId = :sessionId ORDER BY ordinal") suspend fun setsForSession(sessionId: String): List<SetRecordEntity>
}

@Dao
interface MachineDao {
    @Query("SELECT * FROM machines WHERE archived = 0 ORDER BY area, name") fun observeAll(): Flow<List<MachineEntity>>
    @Query("SELECT * FROM machines") suspend fun all(): List<MachineEntity>
    @Query("SELECT * FROM machines WHERE exerciseId = :exerciseId AND archived = 0 ORDER BY isDefault DESC, updatedAt DESC") suspend fun forExercise(exerciseId: String): List<MachineEntity>
    @Query("SELECT * FROM machines WHERE id = :id") suspend fun byId(id: String): MachineEntity?
    @Query("SELECT * FROM machines WHERE id = :id") fun observe(id: String): Flow<MachineEntity?>
    @Upsert suspend fun upsert(m: MachineEntity)
    @Query("UPDATE machines SET isDefault = 0 WHERE exerciseId = :exerciseId") suspend fun clearDefault(exerciseId: String)
}

@Dao
interface BodyDao {
    @Upsert suspend fun upsertMeasurements(m: List<MeasurementEntity>)
    @Query("SELECT * FROM measurements ORDER BY takenAt DESC") fun observeMeasurements(): Flow<List<MeasurementEntity>>
    @Query("SELECT * FROM measurements ORDER BY takenAt DESC") suspend fun measurements(): List<MeasurementEntity>
    @Query("SELECT * FROM measurements WHERE kind = :kind ORDER BY takenAt DESC LIMIT 1") suspend fun latest(kind: String): MeasurementEntity?
    @Query("SELECT * FROM measurements WHERE kind = :kind ORDER BY takenAt DESC LIMIT 1") fun observeLatest(kind: String): Flow<MeasurementEntity?>
    @Query("DELETE FROM measurements WHERE groupId = :groupId") suspend fun deleteGroup(groupId: String)
    @Query("DELETE FROM measurements WHERE id = :id") suspend fun deleteMeasurement(id: String)

    @Upsert suspend fun upsertScale(s: ScaleProfileEntity)
    @Query("SELECT * FROM scale_profiles ORDER BY createdAt") fun observeScales(): Flow<List<ScaleProfileEntity>>
    @Query("SELECT * FROM scale_profiles ORDER BY createdAt") suspend fun scales(): List<ScaleProfileEntity>

    @Upsert suspend fun upsertPhoto(p: ProgressPhotoEntity)
    @Query("SELECT * FROM progress_photos ORDER BY takenAt DESC") fun observePhotos(): Flow<List<ProgressPhotoEntity>>
    @Query("SELECT * FROM progress_photos ORDER BY takenAt DESC") suspend fun photos(): List<ProgressPhotoEntity>
    @Query("DELETE FROM progress_photos WHERE id = :id") suspend fun deletePhoto(id: String)
}

@Dao
interface ReportDao {
    @Upsert suspend fun upsert(r: ReportEntity)
    @Query("SELECT * FROM reports WHERE type = :type AND refId = :refId") suspend fun find(type: String, refId: String): ReportEntity?
    @Query("SELECT * FROM reports WHERE id = :id") fun observe(id: String): Flow<ReportEntity?>
    @Query("SELECT * FROM reports WHERE id = :id") suspend fun byId(id: String): ReportEntity?
    @Query("SELECT * FROM reports ORDER BY createdAt DESC") fun observeAll(): Flow<List<ReportEntity>>
    @Query("SELECT * FROM reports ORDER BY createdAt DESC") suspend fun all(): List<ReportEntity>
    @Query("SELECT * FROM reports WHERE aiStatus IN ('PENDING','FAILED') AND attempts < :maxAttempts ORDER BY createdAt") suspend fun pendingAi(maxAttempts: Int): List<ReportEntity>
    @Query("SELECT * FROM reports WHERE type = :type ORDER BY createdAt DESC LIMIT :limit") suspend fun recent(type: String, limit: Int): List<ReportEntity>

    @Insert suspend fun insertUsage(u: AiUsageEntity)
    @Query("SELECT * FROM ai_usage ORDER BY at DESC") fun observeUsage(): Flow<List<AiUsageEntity>>
    @Query("SELECT * FROM ai_usage ORDER BY at DESC") suspend fun usage(): List<AiUsageEntity>
    @Query("SELECT COUNT(*) FROM ai_usage WHERE at > :since AND purpose = :purpose") suspend fun callsSince(since: Long, purpose: String): Int

    @Upsert suspend fun putMemory(m: CoachMemoryEntity)
    @Query("SELECT * FROM coach_memory ORDER BY `key`") suspend fun memory(): List<CoachMemoryEntity>
    @Query("SELECT * FROM coach_memory ORDER BY `key`") fun observeMemory(): Flow<List<CoachMemoryEntity>>

    @Upsert suspend fun putMessage(m: ChatMessageEntity)
    @Query("SELECT * FROM chat_messages WHERE threadId = :threadId ORDER BY at") fun observeThread(threadId: String): Flow<List<ChatMessageEntity>>
    @Query("SELECT * FROM chat_messages WHERE threadId = :threadId ORDER BY at") suspend fun thread(threadId: String): List<ChatMessageEntity>
    @Query("SELECT * FROM chat_messages") suspend fun allMessages(): List<ChatMessageEntity>
    @Query("DELETE FROM chat_messages WHERE threadId = :threadId") suspend fun clearThread(threadId: String)
}

@Dao
interface HealthDao {
    @Upsert suspend fun upsert(m: List<HealthMetricEntity>)
    @Query("SELECT * FROM health_metrics WHERE type = :type AND epochDay BETWEEN :from AND :to ORDER BY epochDay") suspend fun range(type: String, from: Long, to: Long): List<HealthMetricEntity>
    @Query("SELECT * FROM health_metrics WHERE epochDay BETWEEN :from AND :to ORDER BY epochDay") fun observeRange(from: Long, to: Long): Flow<List<HealthMetricEntity>>
    @Query("SELECT * FROM health_metrics") suspend fun all(): List<HealthMetricEntity>
}

@Dao
interface LibraryDao {
    @Upsert suspend fun upsert(i: LibraryItemEntity)
    @Upsert suspend fun upsertAll(i: List<LibraryItemEntity>)
    @Query("SELECT * FROM library_items WHERE id = :id") suspend fun get(id: String): LibraryItemEntity?
    @Query("SELECT * FROM library_items WHERE deletedAt IS NULL ORDER BY favorite DESC, COALESCE(lastUsedAt, updatedAt) DESC") fun observeAll(): Flow<List<LibraryItemEntity>>
    @Query("SELECT * FROM library_items WHERE kind = :kind AND deletedAt IS NULL ORDER BY favorite DESC, COALESCE(lastUsedAt, updatedAt) DESC") fun observeKind(kind: String): Flow<List<LibraryItemEntity>>
    @Query("SELECT * FROM library_items WHERE kind = :kind AND deletedAt IS NULL") suspend fun byKind(kind: String): List<LibraryItemEntity>
    @Query("SELECT * FROM library_items") suspend fun all(): List<LibraryItemEntity>
    @Query("UPDATE library_items SET useCount = useCount + 1, lastUsedAt = :at WHERE id = :id") suspend fun markUsed(id: String, at: Long)
}

@Dao
interface FoodDao {
    @Upsert suspend fun upsertLog(e: FoodLogEntity)
    @Query("SELECT * FROM food_log WHERE day = :day AND deletedAt IS NULL ORDER BY loggedAt") fun observeDay(day: String): Flow<List<FoodLogEntity>>
    @Query("SELECT * FROM food_log WHERE day = :day AND deletedAt IS NULL ORDER BY loggedAt") suspend fun day(day: String): List<FoodLogEntity>
    @Query("SELECT * FROM food_log WHERE day BETWEEN :from AND :to AND deletedAt IS NULL ORDER BY day, loggedAt") suspend fun range(from: String, to: String): List<FoodLogEntity>
    @Query("SELECT * FROM food_log WHERE day BETWEEN :from AND :to AND deletedAt IS NULL ORDER BY day, loggedAt") fun observeRange(from: String, to: String): Flow<List<FoodLogEntity>>
    @Query("SELECT * FROM food_log WHERE loggedAt > :since AND deletedAt IS NULL AND kind IN ('FOOD','RECIPE','MEAL','SUPPLEMENT','DRINK') ORDER BY loggedAt DESC") suspend fun recent(since: Long): List<FoodLogEntity>
    @Query("SELECT * FROM food_log WHERE id = :id") suspend fun get(id: String): FoodLogEntity?
    @Query("SELECT * FROM food_log") suspend fun all(): List<FoodLogEntity>

    @Upsert suspend fun cache(f: FoodCacheEntity)
    @Upsert suspend fun cacheAll(f: List<FoodCacheEntity>)
    @Query("SELECT * FROM food_cache WHERE barcode = :barcode LIMIT 1") suspend fun byBarcode(barcode: String): FoodCacheEntity?
    @Query("SELECT * FROM food_cache WHERE id = :id") suspend fun cached(id: String): FoodCacheEntity?
    @Query("SELECT * FROM food_cache WHERE name LIKE :q OR brand LIKE :q ORDER BY fetchedAt DESC LIMIT :limit") suspend fun searchCache(q: String, limit: Int): List<FoodCacheEntity>
    @Query("SELECT * FROM food_cache WHERE source IN ('USER','LABEL_OCR')") suspend fun userCache(): List<FoodCacheEntity>
    @Query("SELECT COUNT(*) FROM food_cache WHERE source = :source") suspend fun countSource(source: String): Int
}
