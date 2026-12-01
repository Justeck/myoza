package app.myoza.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.myoza.data.backup.BackupManager
import app.myoza.data.db.MyozaDatabase
import app.myoza.data.repo.SessionRepository
import app.myoza.domain.programme.BuiltInProgrammes
import app.myoza.domain.session.*
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DataLayerTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), MyozaDatabase::class.java)

    /** Every exported schema version must open with the current code (add one case per migration). */
    @Test fun schemaV1OpensWithCurrentDatabase() {
        val name = "migration-test.db"
        helper.createDatabase(name, 1).close()
        helper.runMigrationsAndValidate(name, 1, true, *MyozaDatabase.MIGRATIONS)
    }

    /** v1 → v2 adds the personal library, food diary and product cache without touching existing rows. */
    @Test fun migrateV1ToV2KeepsData() {
        val name = "migration-v2.db"
        helper.createDatabase(name, 1).use { db ->
            db.execSQL("INSERT INTO kv(`key`, `value`, updatedAt) VALUES ('profile', '{}', 1)")
            db.execSQL("INSERT INTO measurements(id, takenAt, kind, value, source) VALUES ('w1', 1, 'WEIGHT', 82.4, 'MANUAL')")
        }
        helper.runMigrationsAndValidate(name, 2, true, *MyozaDatabase.MIGRATIONS).use { db ->
            db.query("SELECT value FROM measurements WHERE id = 'w1'").use { c -> c.moveToFirst(); com.google.common.truth.Truth.assertThat(c.getDouble(0)).isEqualTo(82.4) }
            db.query("SELECT COUNT(*) FROM library_items").use { c -> c.moveToFirst(); com.google.common.truth.Truth.assertThat(c.getInt(0)).isEqualTo(0) }
        }
    }

    private fun plan() = SessionPlanner.plan(PlannerContext(BuiltInProgrammes.upperLowerAesthetic, "A", "2026-12-07", 10, { emptyList() }, { null }, { null }, weightOverrides = mapOf("a1" to 40.0)), "s1")

    @Test fun eventsAreDeduplicatedAndProjected() = runTest {
        val db = MyozaDatabase.build(ctx, null)
        val repo = SessionRepository(db.sessions())
        val cmd = SessionCommands(Origin.PHONE)
        val start = cmd.start(plan())
        val set = cmd.startSet("s1", "a1")
        val confirm = cmd.confirm("s1", set.setId, 10, 40.0, 3)
        repo.append(listOf(start, set, confirm))
        val again = repo.append(listOf(start, set, confirm), fromRemote = true)
        assertThat(again).isEmpty()
        assertThat(repo.events("s1")).hasSize(3)
        repo.append(listOf(cmd.end("s1", false)))
        assertThat(repo.session("s1")!!.status).isEqualTo("COMPLETED")
        assertThat(repo.setsForSession("s1").single().reps).isEqualTo(10)
        assertThat(repo.exposures("lat_pulldown")).isEmpty()
        assertThat(repo.exposures("incline_chest_press_machine").single().sets.single().weightKg).isEqualTo(40.0)
        db.close()
    }

    @Test fun backupRoundTripRestoresSessions() = runTest {
        val src = MyozaDatabase.build(ctx, null)
        val repo = SessionRepository(src.sessions())
        val cmd = SessionCommands(Origin.PHONE)
        val start = cmd.start(plan())
        val set = cmd.startSet("s1", "a1")
        repo.append(listOf(start, set, cmd.confirm("s1", set.setId, 12, 40.0, 2), cmd.end("s1", false)))
        val json = BackupManager(src, "test").export()
        src.close()

        val dst = MyozaDatabase.build(ctx, null)
        val (result, sessions) = BackupManager(dst, "test").import(json)
        val dstRepo = SessionRepository(dst.sessions())
        sessions.forEach { dstRepo.refresh(it) }
        assertThat(result.events).isEqualTo(4)
        assertThat(sessions).containsExactly("s1")
        val st = dstRepo.state("s1")!!
        assertWithMessage("sets=${st.sets} ended=${st.endedAt}").that(st.sets).hasSize(1)
        assertWithMessage("entity=${dstRepo.session("s1")}").that(dstRepo.session("s1")!!.completedSets).isEqualTo(1)
        // Import is idempotent.
        BackupManager(dst, "test").import(json)
        assertThat(dstRepo.events("s1")).hasSize(4)
        dst.close()
    }
}
