package app.myoza.phone

import android.os.Build
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.MenstruationFlowRecord
import androidx.health.connect.client.records.MenstruationPeriodRecord
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.myoza.domain.cycle.CycleData
import app.myoza.domain.cycle.CycleTracker
import app.myoza.domain.cycle.SOURCE_HEALTH_CONNECT
import app.myoza.phone.health.HealthManager
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate

/**
 * Real Health Connect read path for cycle import. Writes SIMULATED records, so it only ever runs on an emulator
 * (never on a real phone with the owner's health data) and removes what it wrote.
 */
@RunWith(AndroidJUnit4::class)
class HealthCycleImportTest {
    @Test
    fun importsSimulatedPeriodsFromHealthConnect() = runBlocking {
        assumeTrue("emulator only", Build.MODEL.startsWith("sdk_") || Build.FINGERPRINT.contains("generic"))
        val inst = InstrumentationRegistry.getInstrumentation()
        val app = inst.targetContext.applicationContext as MyozaApp
        val c = app.container
        assumeTrue(c.healthManager.status() == HealthManager.Status.AVAILABLE)
        listOf("READ_MENSTRUATION", "WRITE_MENSTRUATION").forEach { inst.uiAutomation.grantRuntimePermission(app.packageName, "android.permission.health.$it") }
        val hc = HealthConnectClient.getOrCreate(app)
        val everything = TimeRangeFilter.between(Instant.now().minusSeconds(400L * 86_400), Instant.now().plusSeconds(86_400))
        try {
            hc.deleteRecords(MenstruationPeriodRecord::class, everything)
            hc.deleteRecords(MenstruationFlowRecord::class, everything)
            assertEquals(18, c.healthManager.insertSimulatedCycle())

            val imp = c.healthManager.readCycle()!!
            assertEquals(3, imp.periods.size)
            assertEquals(LocalDate.now().minusDays(85), imp.periods.minOf { it.first })
            assertTrue(imp.periods.all { (s, e) -> e != null && java.time.temporal.ChronoUnit.DAYS.between(s, e) == 4L })
            assertEquals(15, imp.flowDays.size)

            val merged = CycleTracker.mergeImport(CycleData(), imp.periods, imp.flowDays, LocalDate.now())
            assertEquals(3, merged.periodsAdded)
            assertEquals(15, merged.daysAdded)
            assertTrue(merged.data.periods.all { it.source == SOURCE_HEALTH_CONNECT })
            assertEquals(28, CycleTracker.stats(merged.data).avgCycle)
            assertEquals(0, CycleTracker.mergeImport(merged.data, imp.periods, imp.flowDays, LocalDate.now()).periodsAdded)
        } finally {
            hc.deleteRecords(MenstruationPeriodRecord::class, everything)
            hc.deleteRecords(MenstruationFlowRecord::class, everything)
        }
    }
}
