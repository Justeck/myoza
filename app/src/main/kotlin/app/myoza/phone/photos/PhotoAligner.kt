package app.myoza.phone.photos

import android.graphics.*
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * On-device progress-photo normalisation (nothing leaves the phone):
 *  1. ML Kit subject segmentation cuts the person out of the background;
 *  2. ML Kit pose detection finds shoulders and hips, and the photo is rotated, scaled and moved so the
 *     torso is upright, the same size and in the same place in every photo;
 *  3. exposure and white balance are evened out using only the person's pixels;
 *  4. the result is drawn on a plain neutral background at a fixed 3:4 size.
 * Different camera heights/perspective can't be fully undone; consistent framing still helps a lot.
 */
object PhotoAligner {
    const val OUT_W = 900
    const val OUT_H = 1200
    private const val BACKGROUND = 0xFF141414.toInt()
    /** Shoulder-to-hip distance in the output (≈ a full body filling ~80% of the height). */
    private const val TORSO = OUT_H * 0.24f
    private const val HIP_Y = OUT_H * 0.53f
    /** Reference average skin colour (sRGB) every photo is matched to: neutral daylight, mid-bright. */
    private const val REF_R = 196.0
    private const val REF_G = 150.0
    private const val REF_B = 126.0

    data class Result(val bitmap: Bitmap, val usedPose: Boolean)

    /**
     * The segmentation model is delivered by Google Play services on first use. Ask for it up front and
     * wait (up to [timeoutMs]) until it's installed. Returns false if it isn't available yet.
     */
    suspend fun ensureModel(ctx: android.content.Context, timeoutMs: Long = 90_000): Boolean = withContext(Dispatchers.IO) {
        val segmenter = SubjectSegmentation.getClient(SubjectSegmenterOptions.Builder().enableForegroundConfidenceMask().build())
        try {
            val mi = com.google.android.gms.common.moduleinstall.ModuleInstall.getClient(ctx)
            if (runCatching { mi.areModulesAvailable(segmenter).await().areModulesAvailable() }.getOrDefault(false)) return@withContext true
            runCatching { mi.installModules(com.google.android.gms.common.moduleinstall.ModuleInstallRequest.newBuilder().addApi(segmenter).build()).await() }
            val end = System.currentTimeMillis() + timeoutMs
            while (System.currentTimeMillis() < end) {
                if (runCatching { mi.areModulesAvailable(segmenter).await().areModulesAvailable() }.getOrDefault(false)) return@withContext true
                kotlinx.coroutines.delay(2000)
            }
            false
        } finally { segmenter.close() }
    }

    suspend fun align(src: Bitmap): Result = withContext(Dispatchers.Default) {
        val img = InputImage.fromBitmap(src, 0)
        val segmenter = SubjectSegmentation.getClient(SubjectSegmenterOptions.Builder().enableForegroundConfidenceMask().build())
        val poseClient = PoseDetection.getClient(PoseDetectorOptions.Builder().setDetectorMode(PoseDetectorOptions.SINGLE_IMAGE_MODE).build())
        try {
            val seg = segmenter.process(img).await()
            val mask = seg.foregroundConfidenceMask ?: error("No person found")
            val w = src.width; val h = src.height
            mask.rewind()
            val conf = FloatArray(w * h).also { mask.get(it) }

            // Cut-out: alpha from the confidence mask with a soft edge.
            val px = IntArray(w * h)
            src.getPixels(px, 0, w, 0, 0, w, h)
            var sr = 0.0; var sg = 0.0; var sb = 0.0; var n = 0
            var minX = w; var minY = h; var maxX = 0; var maxY = 0
            for (i in px.indices) {
                val a = ((conf[i] - 0.35f) / 0.3f).coerceIn(0f, 1f)
                val c = px[i]
                if (a > 0.6f) {
                    // Colour statistics from mid-tones only (skin), not dark clothing or blown highlights.
                    val l = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000
                    if (l in 45..235) { sr += Color.red(c); sg += Color.green(c); sb += Color.blue(c); n++ }
                    val x = i % w; val y = i / w
                    if (x < minX) minX = x; if (x > maxX) maxX = x; if (y < minY) minY = y; if (y > maxY) maxY = y
                }
                px[i] = (c and 0x00FFFFFF) or ((a * 255).toInt() shl 24)
            }
            if (maxX <= minX || n < w * h / 400) error("No person found")
            val cut = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)

            // Lighting: match the person's average colour to one fixed reference (a neutral, evenly lit skin tone),
            // so warm lamps, cold daylight and dark rooms all end up looking alike from photo to photo.
            val mr = sr / n; val mg = sg / n; val mb = sb / n
            fun gain(m: Double, target: Double) = (target / m.coerceAtLeast(1.0)).coerceIn(0.5, 3.0).toFloat()
            val cm = ColorMatrix(floatArrayOf(
                gain(mr, REF_R), 0f, 0f, 0f, 0f,
                0f, gain(mg, REF_G), 0f, 0f, 0f,
                0f, 0f, gain(mb, REF_B), 0f, 0f,
                0f, 0f, 0f, 1f, 0f,
            ))

            // Geometry from pose (torso upright, fixed size/position); otherwise fit the cut-out's bounding box.
            val pose = runCatching { poseClient.process(img).await() }.getOrNull()
            fun lm(t: Int) = pose?.getPoseLandmark(t)?.takeIf { it.inFrameLikelihood > 0.5f }?.position
            val ls = lm(PoseLandmark.LEFT_SHOULDER); val rs = lm(PoseLandmark.RIGHT_SHOULDER)
            val lh = lm(PoseLandmark.LEFT_HIP); val rh = lm(PoseLandmark.RIGHT_HIP)
            val m = Matrix()
            val usedPose = ls != null && rs != null && lh != null && rh != null
            if (usedPose) {
                val sx = (ls!!.x + rs!!.x) / 2f; val sy = (ls.y + rs.y) / 2f
                val hx = (lh!!.x + rh!!.x) / 2f; val hy = (lh.y + rh.y) / 2f
                val torso = hypot(sx - hx, sy - hy).coerceAtLeast(1f)
                val angle = Math.toDegrees(atan2((sx - hx).toDouble(), (hy - sy).toDouble())).toFloat()
                val scale = TORSO / torso
                m.postTranslate(-hx, -hy)
                m.postRotate(-angle)
                m.postScale(scale, scale)
                m.postTranslate(OUT_W / 2f, HIP_Y)
            } else {
                val bw = (maxX - minX + 1).toFloat(); val bh = (maxY - minY + 1).toFloat()
                val scale = minOf(OUT_H * 0.86f / bh, OUT_W * 0.9f / bw)
                m.postTranslate(-(minX + bw / 2f), -(minY + bh / 2f))
                m.postScale(scale, scale)
                m.postTranslate(OUT_W / 2f, OUT_H / 2f)
            }

            val out = Bitmap.createBitmap(OUT_W, OUT_H, Bitmap.Config.ARGB_8888)
            Canvas(out).apply {
                drawColor(BACKGROUND)
                drawBitmap(cut, m, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(cm) })
            }
            cut.recycle()
            Result(out, usedPose)
        } finally {
            segmenter.close(); poseClient.close()
        }
    }
}
