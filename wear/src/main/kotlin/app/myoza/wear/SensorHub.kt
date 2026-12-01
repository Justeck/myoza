package app.myoza.wear

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.health.services.client.HealthServices
import androidx.health.services.client.MeasureCallback
import androidx.health.services.client.data.Availability
import androidx.health.services.client.data.DataPointContainer
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.DeltaDataType
import androidx.health.services.client.unregisterMeasureCallback
import app.myoza.domain.MyozaWireJson
import app.myoza.domain.sensors.RepCounter
import app.myoza.sync.HeartRateSample
import app.myoza.sync.WearPaths
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class SetSensorData(val reps: Int?, val confidence: Double?, val avgHr: Int?, val maxHr: Int?)

/**
 * Watch sensors with capability detection: heart rate via Health Services (only while a workout
 * is active) and wrist accelerometer for repetition estimates (only during a set).
 * All values are estimates; the user's confirmation is authoritative.
 */
class SensorHub(private val context: Context, private val c: WearContainer) {
    private val sm = context.getSystemService(SensorManager::class.java)
    private val accel: Sensor? = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val measure by lazy { runCatching { HealthServices.getClient(context).measureClient }.getOrNull() }

    private val _hr = MutableStateFlow<Int?>(null)
    val heartRate: StateFlow<Int?> = _hr
    private val _reps = MutableStateFlow(0)
    val liveReps: StateFlow<Int> = _reps

    private var counter = RepCounter()
    private var counting = false
    private val setHr = mutableListOf<Int>()
    private var hrRegistered = false
    private var lastSent = 0L

    val hasAccelerometer get() = accel != null

    fun hasHrPermission(): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= 36) "android.permission.health.READ_HEART_RATE" else Manifest.permission.BODY_SENSORS
        return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    private val hrCallback = object : MeasureCallback {
        override fun onAvailabilityChanged(dataType: DeltaDataType<*, *>, availability: Availability) {}
        override fun onDataReceived(data: DataPointContainer) {
            val bpm = data.getData(DataType.HEART_RATE_BPM).lastOrNull()?.value?.toInt() ?: return
            if (bpm <= 0) return
            _hr.value = bpm
            if (counting) setHr += bpm
            val now = System.currentTimeMillis()
            if (now - lastSent > 4000) {
                lastSent = now
                c.scope.launch { c.sync.sendMessage(WearPaths.HEART_RATE, MyozaWireJson.encodeToString(HeartRateSample.serializer(), HeartRateSample(bpm, now)).toByteArray(), WearPaths.CAP_PHONE) }
            }
        }
    }

    fun startHeartRate() {
        if (hrRegistered || !hasHrPermission()) return
        runCatching { measure?.registerMeasureCallback(DataType.HEART_RATE_BPM, hrCallback); hrRegistered = true }
            .onFailure { Log.w(TAG, "HR unavailable: ${it.message}") }
    }

    suspend fun stopHeartRate() {
        if (!hrRegistered) return
        runCatching { measure?.unregisterMeasureCallback(DataType.HEART_RATE_BPM, hrCallback) }
        hrRegistered = false
        _hr.value = null
    }

    private val accelListener = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) {
            if (!counting) return
            counter.add(e.values[0].toDouble(), e.values[1].toDouble(), e.values[2].toDouble())
            if (counter.reps != _reps.value) _reps.value = counter.reps
        }
        override fun onAccuracyChanged(s: Sensor?, a: Int) {}
    }

    fun beginSet(countReps: Boolean) {
        counter = RepCounter()
        _reps.value = 0
        setHr.clear()
        counting = true
        if (countReps && accel != null) sm?.registerListener(accelListener, accel, 20_000)
    }

    fun endSet(): SetSensorData {
        val wasCounting = counting
        counting = false
        sm?.unregisterListener(accelListener)
        if (!wasCounting) return SetSensorData(null, null, null, null)
        val reps = counter.reps.takeIf { it > 0 }
        return SetSensorData(reps, reps?.let { counter.confidence }, setHr.takeIf { it.isNotEmpty() }?.average()?.toInt(), setHr.maxOrNull())
    }

    /** Test hook (debug builds): inject a synthetic HR sample. Clearly simulated. */
    fun simulateHeartRate(bpm: Int) { _hr.value = bpm; if (counting) setHr += bpm }

    companion object { const val TAG = "MyozaSensors" }
}
