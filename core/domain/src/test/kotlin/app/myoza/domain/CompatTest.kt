package app.myoza.domain

import app.myoza.domain.compat.Compat
import app.myoza.domain.compat.decodeLenient
import app.myoza.domain.compat.encodePreserving
import app.myoza.domain.connect.MyozaBundle
import app.myoza.domain.connect.MyozaConnect
import app.myoza.domain.connect.ParsedImport
import app.myoza.domain.cycle.*
import app.myoza.domain.model.ProgrammeDefinition
import app.myoza.domain.programme.BuiltInProgrammes
import app.myoza.domain.session.*
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * Version compatibility (docs/COMPATIBILITY.md).
 *  - Backward: every fixture saved by an earlier release (src/test/resources/compat/<version>/) must still load.
 *  - Forward: data from a newer release (extra fields, new enum values, new event types) must load leniently here.
 * When releasing, regenerate the current version's fixtures: MYOZA_WRITE_FIXTURES=1 ./gradlew :core:domain:test
 */
class CompatTest {
    private val json = MyozaJson

    // ---------------------------------------------------------------- rules

    @Test fun backupFormatsFromEveryNameAreReadable() {
        assertTrue(Compat.isReadableBackup("myoza-backup", 1))
        assertTrue(Compat.isReadableBackup("former-backup", 1)) // written before the product was renamed
        assertFalse(Compat.isReadableBackup("myoza-backup", Compat.BACKUP_FORMAT_VERSION + 1))
        assertFalse(Compat.isReadableBackup("not a backup", 1))
        assertTrue(Compat.canOverwrite(Compat.DATA_VERSION))
        assertFalse(Compat.canOverwrite(Compat.DATA_VERSION + 1))
    }

    @Test fun lenientDecodingDropsOnlyWhatThisBuildCannotRepresent() {
        val newer = """{"periods":[{"start":"2026-11-01","end":"2026-11-05","colour":"red"}],
            "days":[{"date":"2026-11-01","flow":"CLOTS","symptoms":["CRAMPS","HOT_FLASH"],"energy":3,"mood":"GREAT"}],
            "settings":{"typicalCycle":30,"newToggle":true},"basalTemps":[36.5]}"""
        assertThrows(IllegalArgumentException::class.java) { json.decodeFromString(CycleData.serializer(), newer) }
        val d = json.decodeLenient(CycleData.serializer(), newer)
        assertEquals(Period("2026-11-01", "2026-11-05"), d.periods.single())
        assertEquals(DayLog("2026-11-01", flow = null, symptoms = setOf(Symptom.CRAMPS), energy = 3), d.days.single())
        assertEquals(30, d.settings.typicalCycle)
    }

    @Test fun unknownEventTypesAreSkippedAndReplayStillWorks() {
        val events = sampleEvents()
        val raw = events.map { json.encodeToJsonElement(SessionEvent.serializer(), it).jsonObject }
        val future = buildJsonObject {
            put("type", "app.myoza.domain.session.SessionEvent.SomethingNew"); put("id", "x1"); put("sessionId", events.first().sessionId)
            put("at", 5L); put("lamport", 999L); put("origin", "WATCH")
        }
        val withNewer = raw.map { JsonObject(it + ("futureField" to JsonPrimitive(1))) } + future
        val decoded = withNewer.mapNotNull { runCatching { json.decodeLenient(SessionEvent.serializer(), it) }.getOrNull() }
        assertEquals(events.size, decoded.size)
        assertEquals(SessionReducer.replay(events), SessionReducer.replay(decoded))
    }

    @Test fun writingKeepsFieldsFromNewerVersionsButNotFieldsThisBuildCleared() {
        val stored = """{"periods":[],"days":[],"settings":{"typicalCycle":28,"newToggle":true},"lastImportAt":5,"basalTemps":[36.5]}"""
        val mine = json.decodeLenient(CycleData.serializer(), stored).copy(lastImportAt = null)
        val written = json.parseToJsonElement(json.encodePreserving(CycleData.serializer(), mine, stored)).jsonObject
        assertEquals(JsonArray(listOf(JsonPrimitive(36.5))), written["basalTemps"])
        assertEquals(JsonPrimitive(true), written["settings"]!!.jsonObject["newToggle"])
        assertTrue("a field this build cleared must stay cleared", written["lastImportAt"] == null || written["lastImportAt"] is JsonNull)
    }

    @Test fun bundlesFromNewerVersionsStillImport() {
        val current = json.encodeToJsonElement(MyozaBundle.serializer(), MyozaBundle(title = "T", programme = BuiltInProgrammes.upperLowerAesthetic)).jsonObject
        val newer = JsonObject(current + ("version" to JsonPrimitive(7)) + ("someNewSection" to buildJsonArray { add("x") }))
        val parsed = MyozaConnect.parse(newer.toString())
        assertTrue(parsed is ParsedImport.Bundle)
        assertEquals(BuiltInProgrammes.upperLowerAesthetic.id, (parsed as ParsedImport.Bundle).bundle.programme?.id)
    }

    // ---------------------------------------------------------------- fixtures saved by every release

    @Test fun everySavedReleaseFixtureStillLoads() {
        val root = File(javaClass.getResource("/compat")!!.toURI())
        val versions = root.listFiles()!!.filter { it.isDirectory }
        assertTrue("fixtures for the current release exist", versions.any { it.name == CURRENT })
        for (v in versions) {
            val cycle = json.decodeLenient(CycleData.serializer(), File(v, "cycle_data.json").readText())
            assertTrue("$v cycle periods", cycle.periods.isNotEmpty())
            assertNotNull("$v cycle status", CycleTracker.status(cycle, java.time.LocalDate.parse("2026-12-02")))
            val bundle = MyozaConnect.parse(File(v, "bundle.myoza").readText())
            assertTrue("$v bundle", bundle is ParsedImport.Bundle && bundle.bundle.programme != null)
            val prog = json.decodeLenient(ProgrammeDefinition.serializer(), File(v, "programme.json").readText())
            assertTrue("$v programme", prog.workouts.isNotEmpty())
            val events = json.parseToJsonElement(File(v, "session_events.json").readText()).jsonArray
                .mapNotNull { runCatching { json.decodeLenient(SessionEvent.serializer(), it) }.getOrNull() }
            assertNotNull("$v session replays", SessionReducer.replay(events))
        }
    }

    @Test fun writeFixturesForThisRelease() {
        if (System.getenv("MYOZA_WRITE_FIXTURES") == null) return
        val dir = File("src/test/resources/compat/$CURRENT").apply { mkdirs() }
        val today = java.time.LocalDate.parse("2026-12-02")
        var cycle = CycleData(settings = CycleSettings(typicalCycle = 29, reminderDays = 1))
        listOf("2026-09-06" to "2026-09-10", "2026-10-05" to "2026-10-09", "2026-11-03" to null).forEach { (s, e) ->
            cycle = (CycleTracker.startPeriod(cycle, java.time.LocalDate.parse(s), today) as Edit.Ok).data
            if (e != null) cycle = (CycleTracker.endPeriod(cycle, java.time.LocalDate.parse(e), today) as Edit.Ok).data
        }
        cycle = CycleTracker.setDay(cycle, DayLog("2026-11-03", Flow.MEDIUM, setOf(Symptom.CRAMPS, Symptom.FATIGUE), 2, "note"))
        File(dir, "cycle_data.json").writeText(MyozaPrettyJson.encodeToString(CycleData.serializer(), cycle))
        File(dir, "bundle.myoza").writeText(MyozaConnect.encode(MyozaBundle(title = "Fixture", programme = BuiltInProgrammes.upperLowerAesthetic)))
        File(dir, "programme.json").writeText(MyozaPrettyJson.encodeToString(ProgrammeDefinition.serializer(), BuiltInProgrammes.upperLowerAesthetic))
        File(dir, "session_events.json").writeText(MyozaPrettyJson.encodeToString(ListSerializer(SessionEvent.serializer()), sampleEvents()))
    }

    private fun sampleEvents(): List<SessionEvent> {
        var now = 1_000_000L
        val phone = SessionCommands(Origin.PHONE, clock = { now++ })
        val plan = SessionPlanner.plan(PlannerContext(programme = BuiltInProgrammes.upperLowerAesthetic, workoutId = "A", date = "2026-12-07",
            completedSessions = 10, history = { emptyList() }, previous = { null }, machine = { null }, weightOverrides = mapOf("a1" to 40.0)), "s1")
        val sid = plan.sessionId
        val key = plan.exercises.first().key
        val out = mutableListOf<SessionEvent>(phone.start(plan))
        val set = phone.startSet(sid, key, weightKg = 40.0); out += set
        out += phone.endSet(sid, set.setId)
        out += phone.weight(sid, key, 42.5, 1)
        return out
    }

    private companion object { const val CURRENT = "0.5.1" }
}
