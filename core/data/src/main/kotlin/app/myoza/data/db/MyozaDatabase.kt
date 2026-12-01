package app.myoza.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Local-first database. Schema JSON is exported to core/data/schemas and committed so every
 * version bump can be migrated and tested (see docs/DATA_AND_MIGRATIONS.md).
 *
 * RULES: never use fallbackToDestructiveMigration; add an AutoMigration or Migration for every
 * version bump; add a MigrationTest case.
 */
@Database(
    entities = [
        KvEntity::class, ProgrammeVersionEntity::class, SessionEventEntity::class, SessionEntity::class,
        SetRecordEntity::class, MachineEntity::class, MeasurementEntity::class, ScaleProfileEntity::class,
        ProgressPhotoEntity::class, ReportEntity::class, AiUsageEntity::class, CoachMemoryEntity::class,
        ChatMessageEntity::class, HealthMetricEntity::class,
        LibraryItemEntity::class, FoodLogEntity::class, FoodCacheEntity::class,
    ],
    version = 2,
    exportSchema = true,
    // v2 (Myoza 0.5): personal library, food diary, product cache — new tables only.
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class MyozaDatabase : RoomDatabase() {
    abstract fun kv(): KvDao
    abstract fun programmes(): ProgrammeDao
    abstract fun sessions(): SessionDao
    abstract fun machines(): MachineDao
    abstract fun body(): BodyDao
    abstract fun reports(): ReportDao
    abstract fun health(): HealthDao
    abstract fun library(): LibraryDao
    abstract fun food(): FoodDao

    companion object {
        const val NAME = "myoza.db"
        val MIGRATIONS = arrayOf<androidx.room.migration.Migration>()

        fun build(context: Context, name: String? = NAME): MyozaDatabase {
            val builder = if (name == null) Room.inMemoryDatabaseBuilder(context, MyozaDatabase::class.java)
            else Room.databaseBuilder(context, MyozaDatabase::class.java, name)
            return builder.addMigrations(*MIGRATIONS).build()
        }
    }
}
