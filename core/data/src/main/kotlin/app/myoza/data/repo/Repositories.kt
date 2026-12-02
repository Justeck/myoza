package app.myoza.data.repo

import app.myoza.domain.compat.encodePreserving
import app.myoza.domain.compat.decodeLenient
import app.myoza.data.db.*
import app.myoza.data.settings.AppSettings
import app.myoza.domain.MyozaJson
import app.myoza.domain.model.ProgrammeDefinition
import app.myoza.domain.model.ScaleProfile
import app.myoza.domain.model.UserProfile
import app.myoza.domain.programme.ProgrammeValidator
import app.myoza.domain.programme.ValidationResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.KSerializer
import java.util.UUID

/** Typed JSON documents stored in the kv table. */
class KvStore(private val dao: KvDao, private val clock: () -> Long = System::currentTimeMillis) {
    suspend fun <T> get(key: String, ser: KSerializer<T>): T? = dao.get(key)?.let { runCatching { MyozaJson.decodeLenient(ser, it.value) }.getOrNull() }
    fun <T> observe(key: String, ser: KSerializer<T>): Flow<T?> = dao.observe(key).map { e -> e?.let { runCatching { MyozaJson.decodeLenient(ser, it.value) }.getOrNull() } }
    /** Keeps fields a newer app version stored under [key] that this build does not know (forward compatibility). */
    suspend fun <T> put(key: String, ser: KSerializer<T>, value: T) = dao.put(KvEntity(key, MyozaJson.encodePreserving(ser, value, dao.get(key)?.value), clock()))
    suspend fun getString(key: String): String? = dao.get(key)?.value
    suspend fun putString(key: String, value: String) = dao.put(KvEntity(key, value, clock()))
}

class SettingsRepository(private val kv: KvStore) {
    val settings: Flow<AppSettings> = kv.observe(KEY, AppSettings.serializer()).map { it ?: AppSettings() }
    suspend fun current(): AppSettings = kv.get(KEY, AppSettings.serializer()) ?: AppSettings()
    suspend fun update(f: (AppSettings) -> AppSettings) = kv.put(KEY, AppSettings.serializer(), f(current()))
    companion object { const val KEY = "settings" }
}

class ProfileRepository(private val kv: KvStore) {
    val profile: Flow<UserProfile> = kv.observe(KEY, UserProfile.serializer()).map { it ?: UserProfile() }
    suspend fun current(): UserProfile = kv.get(KEY, UserProfile.serializer()) ?: UserProfile()
    suspend fun update(f: (UserProfile) -> UserProfile) = kv.put(KEY, UserProfile.serializer(), f(current()))
    suspend fun set(p: UserProfile) = kv.put(KEY, UserProfile.serializer(), p)
    companion object { const val KEY = "profile" }
}

data class ProgrammeVersion(
    val rowId: Long,
    val programme: ProgrammeDefinition,
    val createdAt: Long,
    val source: String,
    val summary: String,
    val rationale: String,
    val active: Boolean,
)

class ProgrammeRepository(private val dao: ProgrammeDao, private val profiles: ProfileRepository, private val clock: () -> Long = System::currentTimeMillis) {
    private fun ProgrammeVersionEntity.toModel() = ProgrammeVersion(rowId, MyozaJson.decodeLenient(ProgrammeDefinition.serializer(), json), createdAt, source, summary, rationale, active)

    val active: Flow<ProgrammeDefinition?> = dao.observeActive().map { it?.toModel()?.programme }
    val versions: Flow<List<ProgrammeVersion>> = dao.observeAll().map { list -> list.map { it.toModel() } }
    suspend fun current(): ProgrammeDefinition? = dao.active()?.toModel()?.programme
    suspend fun allVersions(): List<ProgrammeVersion> = dao.all().map { it.toModel() }

    /** Validates against the programme's own and the user's strict constraints, then activates a new version. */
    suspend fun activate(p: ProgrammeDefinition, source: String, summary: String = "", rationale: String = "", extraStrict: List<app.myoza.domain.model.Constraint> = emptyList()): Result<ProgrammeDefinition> {
        val result: ValidationResult = ProgrammeValidator.validate(p, extraStrict, profiles.current().availableEquipment)
        if (!result.ok) return Result.failure(InvalidProgrammeException(result))
        val nextVersion = maxOf(p.version, (dao.maxVersion(p.id) ?: 0) + 1)
        val stamped = p.copy(version = nextVersion, createdAt = clock())
        dao.activate(ProgrammeVersionEntity(programmeId = stamped.id, version = stamped.version, json = MyozaJson.encodeToString(ProgrammeDefinition.serializer(), stamped), createdAt = clock(), source = source, summary = summary, rationale = rationale, active = true))
        return Result.success(stamped)
    }

    /** Re-activates an older version as a new version (history stays linear and reversible). */
    suspend fun revertTo(rowId: Long): Result<ProgrammeDefinition> {
        val old = dao.byRow(rowId)?.toModel() ?: return Result.failure(IllegalArgumentException("Unknown version"))
        return activate(old.programme, "revert", "Reverted to version ${old.programme.version}")
    }
}

class InvalidProgrammeException(val result: ValidationResult) : Exception(result.errors.joinToString("; ") { "${it.path}: ${it.message}" })

class MachineRepository(private val dao: MachineDao, private val clock: () -> Long = System::currentTimeMillis) {
    val machines = dao.observeAll()
    fun observe(id: String) = dao.observe(id)
    suspend fun forExercise(exerciseId: String) = dao.forExercise(exerciseId)
    suspend fun defaultFor(exerciseId: String): MachineEntity? = dao.forExercise(exerciseId).firstOrNull()
    suspend fun byId(id: String) = dao.byId(id)
    suspend fun save(m: MachineEntity): MachineEntity {
        val now = clock()
        val e = m.copy(updatedAt = now, createdAt = if (m.createdAt == 0L) now else m.createdAt)
        if (e.isDefault) dao.clearDefault(e.exerciseId)
        dao.upsert(e)
        return e
    }
    fun newId() = "m_" + UUID.randomUUID().toString().take(8)
}

class BodyRepository(private val dao: BodyDao, private val clock: () -> Long = System::currentTimeMillis) {
    val measurements = dao.observeMeasurements()
    val photos = dao.observePhotos()
    val scales: Flow<List<ScaleProfile>> = dao.observeScales().map { l -> l.map { MyozaJson.decodeLenient(ScaleProfile.serializer(), it.json) } }
    fun observeLatest(kind: String) = dao.observeLatest(kind)
    suspend fun latest(kind: String) = dao.latest(kind)
    suspend fun allMeasurements() = dao.measurements()
    suspend fun saveScale(s: ScaleProfile) = dao.upsertScale(ScaleProfileEntity(s.id, MyozaJson.encodeToString(ScaleProfile.serializer(), s), s.archived, clock()))
    suspend fun scaleList(): List<ScaleProfile> = dao.scales().map { MyozaJson.decodeLenient(ScaleProfile.serializer(), it.json) }
    suspend fun record(values: List<MeasurementEntity>) = dao.upsertMeasurements(values)
    suspend fun deleteGroup(groupId: String) = dao.deleteGroup(groupId)
    suspend fun deleteMeasurement(id: String) = dao.deleteMeasurement(id)
    suspend fun savePhoto(p: ProgressPhotoEntity) = dao.upsertPhoto(p)
    suspend fun deletePhoto(id: String) = dao.deletePhoto(id)
}
