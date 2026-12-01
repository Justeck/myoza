package app.myoza.data.repo

import app.myoza.data.db.*
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class ReportRepository(private val dao: ReportDao, private val clock: () -> Long = System::currentTimeMillis) {
    val reports: Flow<List<ReportEntity>> = dao.observeAll()
    val usage: Flow<List<AiUsageEntity>> = dao.observeUsage()
    val memory: Flow<List<CoachMemoryEntity>> = dao.observeMemory()

    fun observe(id: String) = dao.observe(id)
    suspend fun byId(id: String) = dao.byId(id)
    suspend fun find(type: String, refId: String) = dao.find(type, refId)
    suspend fun all() = dao.all()
    suspend fun recent(type: String, limit: Int) = dao.recent(type, limit)
    suspend fun pendingAi(maxAttempts: Int = 4) = dao.pendingAi(maxAttempts)

    /** Creates or replaces the local part of a report; keeps any AI text already generated. */
    suspend fun upsertLocal(type: String, refId: String, language: String, localJson: String): ReportEntity {
        val existing = dao.find(type, refId)
        val e = existing?.copy(localJson = localJson, language = language)
            ?: ReportEntity(UUID.randomUUID().toString(), type, refId, clock(), language, localJson)
        dao.upsert(e)
        return e
    }

    suspend fun save(r: ReportEntity) = dao.upsert(r)
    suspend fun recordUsage(u: AiUsageEntity) = dao.insertUsage(u)
    suspend fun allUsage() = dao.usage()
    suspend fun callsSince(since: Long, purpose: String) = dao.callsSince(since, purpose)

    suspend fun memoryEntries() = dao.memory()
    suspend fun putMemory(key: String, value: String) = dao.putMemory(CoachMemoryEntity(key, value, clock()))

    fun thread(threadId: String) = dao.observeThread(threadId)
    suspend fun threadMessages(threadId: String) = dao.thread(threadId)
    suspend fun addMessage(threadId: String, role: String, content: String): ChatMessageEntity {
        val m = ChatMessageEntity(UUID.randomUUID().toString(), threadId, role, content, clock())
        dao.putMessage(m)
        return m
    }
    suspend fun clearThread(threadId: String) = dao.clearThread(threadId)
    suspend fun allMessages() = dao.allMessages()
}

class HealthRepository(private val dao: HealthDao, private val clock: () -> Long = System::currentTimeMillis) {
    suspend fun put(type: String, epochDay: Long, value: Double, source: String) =
        dao.upsert(listOf(HealthMetricEntity(type = type, epochDay = epochDay, value = value, source = source, updatedAt = clock())))
    suspend fun putAll(items: List<HealthMetricEntity>) = dao.upsert(items)
    suspend fun range(type: String, from: Long, to: Long) = dao.range(type, from, to)
    fun observeRange(from: Long, to: Long) = dao.observeRange(from, to)
    suspend fun all() = dao.all()

    /** Median of the last [days] values excluding today — used as baselines. */
    suspend fun baseline(type: String, today: Long, days: Int = 28): Double? {
        val v = dao.range(type, today - days, today - 1).map { it.value }.sorted()
        if (v.size < 3) return null
        return if (v.size % 2 == 1) v[v.size / 2] else (v[v.size / 2 - 1] + v[v.size / 2]) / 2
    }

    companion object {
        const val SLEEP_HOURS = "sleep_hours"
        const val SLEEP_DEEP_MIN = "sleep_deep_min"
        const val SLEEP_REM_MIN = "sleep_rem_min"
        const val HRV_MS = "hrv_ms"
        const val RESTING_HR = "resting_hr"
        const val STEPS = "steps"
        const val ACTIVE_KCAL = "active_kcal"
        const val SPO2 = "spo2"
        const val SKIN_TEMP_DELTA = "skin_temp_delta"
    }
}
