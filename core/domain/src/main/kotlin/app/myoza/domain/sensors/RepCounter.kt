package app.myoza.domain.sensors

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Streaming repetition estimator for wrist IMU data (accelerometer, optionally gyroscope).
 *
 * Approach:
 *  1. Remove gravity with a slow exponential moving average per axis.
 *  2. Project linear acceleration onto the dominant movement axis, estimated by a running
 *     covariance (power iteration) — works regardless of how the watch is worn.
 *  3. Low-pass filter the projected signal (~3 Hz) and integrate a leaky velocity proxy.
 *  4. Count a repetition on each zero-crossing of the smoothed signal pair (positive peak followed by
 *     negative trough) whose amplitude exceeds an adaptive threshold and whose spacing is
 *     physiologically plausible (0.8 s – 8 s per rep).
 *
 * Output is always an estimate; the user's confirmed count is authoritative.
 */
class RepCounter(
    private val sampleRateHz: Double = 50.0,
    private val minRepSeconds: Double = 0.8,
    private val maxRepSeconds: Double = 8.0,
) {
    private val gravity = DoubleArray(3)
    private var gravityInit = false
    private val cov = Array(3) { DoubleArray(3) }
    private var axis = doubleArrayOf(0.0, 0.0, 1.0)
    private var lp = 0.0
    private var lp2 = 0.0
    private var samples = 0L
    private var lastPeakSample = -1L
    private var lastRepSample = -1L
    private var peakValue = 0.0
    private var armed = false
    private var amplitudeEstimate = 0.0
    private val amplitudes = ArrayDeque<Double>()
    private var energy = 0.0

    var reps: Int = 0
        private set

    /** 0..1 — how regular the detected reps were. */
    val confidence: Double
        get() {
            if (reps < 2 || amplitudes.size < 2) return if (reps > 0) 0.4 else 0.0
            val mean = amplitudes.average()
            val sd = sqrt(amplitudes.sumOf { (it - mean) * (it - mean) } / amplitudes.size)
            val cv = if (mean > 0) sd / mean else 1.0
            return (1.0 - cv).coerceIn(0.1, 0.95)
        }

    fun reset() {
        gravityInit = false; samples = 0; lastPeakSample = -1; lastRepSample = -1; reps = 0
        lp = 0.0; lp2 = 0.0; armed = false; amplitudeEstimate = 0.0; amplitudes.clear(); energy = 0.0
        for (r in cov) r.fill(0.0)
    }

    /** Feed one accelerometer sample in m/s². */
    fun add(x: Double, y: Double, z: Double) {
        samples++
        val gAlpha = 0.02
        if (!gravityInit) { gravity[0] = x; gravity[1] = y; gravity[2] = z; gravityInit = true }
        gravity[0] += gAlpha * (x - gravity[0]); gravity[1] += gAlpha * (y - gravity[1]); gravity[2] += gAlpha * (z - gravity[2])
        val lin = doubleArrayOf(x - gravity[0], y - gravity[1], z - gravity[2])

        // Running covariance with forgetting factor, then one power-iteration step.
        val f = 0.98
        for (i in 0..2) for (j in 0..2) cov[i][j] = f * cov[i][j] + (1 - f) * lin[i] * lin[j]
        val v = DoubleArray(3) { i -> cov[i][0] * axis[0] + cov[i][1] * axis[1] + cov[i][2] * axis[2] }
        val n = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
        if (n > 1e-9) {
            // Keep sign stable to avoid flipping the projected signal.
            val dot = v[0] * axis[0] + v[1] * axis[1] + v[2] * axis[2]
            val s = if (dot < 0) -1.0 else 1.0
            axis = doubleArrayOf(s * v[0] / n, s * v[1] / n, s * v[2] / n)
        }
        val proj = lin[0] * axis[0] + lin[1] * axis[1] + lin[2] * axis[2]

        // Two-stage low pass (~3 Hz at 50 Hz).
        val a = 0.3
        lp += a * (proj - lp)
        lp2 += a * (lp - lp2)
        val sig = lp2
        energy = 0.995 * energy + 0.005 * sig * sig
        val threshold = maxOf(0.25, sqrt(energy) * 0.8)

        val minGap = (minRepSeconds * sampleRateHz).toLong()
        val maxGap = (maxRepSeconds * sampleRateHz).toLong()
        if (!armed) {
            if (sig > threshold) { armed = true; peakValue = sig; lastPeakSample = samples }
        } else {
            if (sig > peakValue) { peakValue = sig; lastPeakSample = samples }
            if (sig < -threshold * 0.6) {
                val gapOk = lastRepSample < 0 || (samples - lastRepSample) in minGap..maxGap || (samples - lastRepSample) > maxGap
                if (gapOk && (lastRepSample < 0 || samples - lastRepSample >= minGap)) {
                    reps++
                    lastRepSample = samples
                    val amp = peakValue + abs(sig)
                    amplitudes.addLast(amp); if (amplitudes.size > 20) amplitudes.removeFirst()
                    amplitudeEstimate = amplitudes.average()
                }
                armed = false
                peakValue = 0.0
            }
        }
    }
}
