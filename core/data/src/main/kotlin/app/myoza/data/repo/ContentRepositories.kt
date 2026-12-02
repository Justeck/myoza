package app.myoza.data.repo

import app.myoza.domain.compat.decodeLenient
import app.myoza.data.db.FoodCacheEntity
import app.myoza.data.db.FoodDao
import app.myoza.data.db.FoodLogEntity
import app.myoza.data.db.LibraryDao
import app.myoza.data.db.LibraryItemEntity
import app.myoza.domain.MyozaJson
import app.myoza.domain.content.ContentKind
import app.myoza.domain.content.OriginKind
import app.myoza.domain.content.Payloads
import app.myoza.domain.nutrition.Food
import app.myoza.domain.nutrition.Nutrients
import kotlinx.coroutines.flow.Flow
import java.util.UUID

/** Personal library (custom + forked content). Personal items are usable immediately; contribution is separate. */
class LibraryRepository(private val dao: LibraryDao, private val clock: () -> Long = System::currentTimeMillis) {
    fun observe(kind: ContentKind): Flow<List<LibraryItemEntity>> = dao.observeKind(kind.name)
    fun observeAll(): Flow<List<LibraryItemEntity>> = dao.observeAll()
    suspend fun byKind(kind: ContentKind) = dao.byKind(kind.name)
    suspend fun get(id: String) = dao.get(id)

    suspend fun save(
        id: String, kind: ContentKind, title: String, payload: String,
        originId: String? = null, originVersion: String? = null, originKind: OriginKind = OriginKind.SCRATCH,
    ): LibraryItemEntity {
        val now = clock()
        val existing = dao.get(id)
        val e = existing?.copy(title = title, payload = payload, updatedAt = now, deletedAt = null)
            ?: LibraryItemEntity(id, kind.name, title, payload, originId, originVersion, originKind.name, createdAt = now, updatedAt = now)
        dao.upsert(e)
        return e
    }

    suspend fun setPrivate(id: String, keepPrivate: Boolean) { dao.get(id)?.let { dao.upsert(it.copy(keepPrivate = keepPrivate, updatedAt = clock())) } }
    suspend fun setFavourite(id: String, fav: Boolean) { dao.get(id)?.let { dao.upsert(it.copy(favorite = fav, updatedAt = clock())) } }
    suspend fun markContributed(id: String, hash: String) { dao.get(id)?.let { dao.upsert(it.copy(contributedHash = hash)) } }
    suspend fun setShareToken(id: String, token: String?) { dao.get(id)?.let { dao.upsert(it.copy(shareToken = token, updatedAt = clock())) } }
    suspend fun markUsed(id: String) = dao.markUsed(id, clock())
    suspend fun delete(id: String) { dao.get(id)?.let { dao.upsert(it.copy(deletedAt = clock(), updatedAt = clock())) } }

    /** Items whose current payload has not been sent to the review queue yet and that the user did not keep private. */
    suspend fun pendingContributions(): List<LibraryItemEntity> =
        dao.all().filter { it.deletedAt == null && !it.keepPrivate && it.originKind != OriginKind.IMPORT.name && it.contributedHash != Payloads.hash(it.payload) }
}

/** Food diary + product cache. */
class FoodRepository(private val dao: FoodDao, private val clock: () -> Long = System::currentTimeMillis) {
    /** Called after every diary change (Health Connect mirroring, watch refresh). */
    @Volatile var onChange: (suspend (FoodLogEntity) -> Unit)? = null

    fun observeDay(day: String) = dao.observeDay(day)
    suspend fun day(day: String) = dao.day(day)
    suspend fun range(from: String, to: String) = dao.range(from, to)
    fun observeRange(from: String, to: String) = dao.observeRange(from, to)

    suspend fun log(
        day: String, meal: String, kind: String, name: String, amount: Double, unit: String, grams: Double?, nutrients: Nutrients,
        refId: String? = null, confidence: String = "EXACT", photoPath: String? = null, note: String = "", at: Long = clock(),
    ): FoodLogEntity {
        val e = FoodLogEntity(
            id = UUID.randomUUID().toString(), day = day, meal = meal, kind = kind, refId = refId, name = name, amount = amount, unit = unit,
            grams = grams, nutrients = MyozaJson.encodeToString(Nutrients.serializer(), nutrients), confidence = confidence,
            photoPath = photoPath, note = note, loggedAt = at, createdAt = clock(), updatedAt = clock(),
        )
        dao.upsertLog(e)
        onChange?.invoke(e)
        return e
    }

    suspend fun update(e: FoodLogEntity) { val u = e.copy(updatedAt = clock()); dao.upsertLog(u); onChange?.invoke(u) }
    suspend fun delete(id: String) { dao.get(id)?.let { val d = it.copy(deletedAt = clock(), updatedAt = clock()); dao.upsertLog(d); onChange?.invoke(d) } }
    suspend fun get(id: String) = dao.get(id)
    suspend fun recent(days: Int = 30) = dao.recent(clock() - days * 86_400_000L)

    fun nutrientsOf(e: FoodLogEntity): Nutrients = runCatching { MyozaJson.decodeLenient(Nutrients.serializer(), e.nutrients) }.getOrDefault(Nutrients.EMPTY)

    suspend fun cache(food: Food, source: String) = dao.cache(FoodCacheEntity(food.id, food.barcode, food.name, food.brand, Payloads.encode(food), source, clock()))
    suspend fun byBarcode(code: String): Food? = dao.byBarcode(code)?.let { runCatching { Payloads.food(it.payload) }.getOrNull() }
    suspend fun cached(id: String): Food? = dao.cached(id)?.let { runCatching { Payloads.food(it.payload) }.getOrNull() }
    suspend fun searchCache(q: String, limit: Int = 30): List<Food> = dao.searchCache("%$q%", limit).mapNotNull { runCatching { Payloads.food(it.payload) }.getOrNull() }
}
