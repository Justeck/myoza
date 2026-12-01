package app.myoza.designsystem.demo

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import app.myoza.designsystem.MyozaPalette
import kotlin.math.hypot
import kotlin.math.min

/** Muscle overlays drawn on the figure to show what is working. */
enum class Muscle { CHEST, UPPER_CHEST, LATS, UPPER_BACK, ABS, DELTS, REAR_DELTS, BICEPS, TRICEPS, FOREARMS, QUADS, HAMSTRINGS, GLUTES, CALVES }

/** Maps world coordinates (metres) into the canvas, fitting [bounds] with uniform scale. */
class WorldTransform(val bounds: Rect, size: Size) {
    val scale: Float = min(size.width / bounds.width, size.height / bounds.height)
    private val offset = Offset(
        (size.width - bounds.width * scale) / 2f - bounds.left * scale,
        (size.height - bounds.height * scale) / 2f - bounds.top * scale,
    )
    fun p(w: Offset) = Offset(w.x * scale, w.y * scale) + offset
    fun s(v: Float) = v * scale
}

class DemoCanvas(val draw: DrawScope, val w: WorldTransform, val pal: MyozaPalette) {
    fun line(a: Offset, b: Offset, width: Float, color: Color, cap: StrokeCap = StrokeCap.Round) =
        draw.drawLine(color, w.p(a), w.p(b), strokeWidth = w.s(width), cap = cap)

    fun circle(c: Offset, r: Float, color: Color) = draw.drawCircle(color, w.s(r), w.p(c))
    fun ring(c: Offset, r: Float, width: Float, color: Color) = draw.drawCircle(color, w.s(r), w.p(c), style = Stroke(w.s(width)))

    /** Tapered limb segment with rounded ends. */
    fun limb(a: Offset, b: Offset, wa: Float, wb: Float, color: Color) {
        val d = b - a
        val len = hypot(d.x, d.y).coerceAtLeast(1e-4f)
        val n = Offset(-d.y / len, d.x / len)
        val path = Path().apply {
            val p1 = w.p(a + n * (wa / 2)); val p2 = w.p(b + n * (wb / 2)); val p3 = w.p(b - n * (wb / 2)); val p4 = w.p(a - n * (wa / 2))
            moveTo(p1.x, p1.y); lineTo(p2.x, p2.y); lineTo(p3.x, p3.y); lineTo(p4.x, p4.y); close()
        }
        draw.drawPath(path, color)
        circle(a, wa / 2, color)
        circle(b, wb / 2, color)
    }

    fun roundRect(center: Offset, along: Offset, length: Float, thickness: Float, color: Color) {
        val len = hypot(along.x, along.y).coerceAtLeast(1e-4f)
        val u = along / len
        line(center - u * (length / 2), center + u * (length / 2), thickness, color)
    }

    fun polyline(points: List<Offset>, width: Float, color: Color) {
        for (i in 0 until points.size - 1) line(points[i], points[i + 1], width, color)
    }

    /** Weight stack: frame + plates; [lift] 0..1 raises the selected plates. */
    fun weightStack(base: Offset, height: Float, lift: Float, color: Color = pal.machine, detail: Color = pal.machineDetail) {
        val width = 0.16f
        line(base + Offset(-width / 2 - 0.02f, 0f), base + Offset(-width / 2 - 0.02f, -height), 0.02f, detail)
        line(base + Offset(width / 2 + 0.02f, 0f), base + Offset(width / 2 + 0.02f, -height), 0.02f, detail)
        val plates = 8
        val plateH = 0.035f
        val moving = 4
        val rise = lift * 0.22f
        for (i in 0 until plates) {
            val y = base.y - i * (plateH + 0.006f) - plateH / 2 - if (i >= plates - moving) rise else 0f
            val c = if (i >= plates - moving) pal.accentDim.copy(alpha = 1f).compositeOver(color) else color
            line(Offset(base.x - width / 2, y), Offset(base.x + width / 2, y), plateH, c, StrokeCap.Butt)
        }
        line(Offset(base.x, base.y - height), Offset(base.x, base.y - (plates * (plateH + 0.006f)) - rise), 0.01f, detail)
    }

    fun floor(y: Float, from: Float, to: Float) {
        draw.drawLine(
            brush = Brush.horizontalGradient(listOf(Color.Transparent, pal.outlineStrong, pal.outlineStrong, Color.Transparent), startX = w.p(Offset(from, y)).x, endX = w.p(Offset(to, y)).x),
            start = w.p(Offset(from, y)), end = w.p(Offset(to, y)), strokeWidth = w.s(0.012f),
        )
    }
}

private fun Color.compositeOver(bg: Color): Color {
    val a = alpha
    return Color(red * a + bg.red * (1 - a), green * a + bg.green * (1 - a), blue * a + bg.blue * (1 - a), 1f)
}

private fun Offset.norm(): Offset { val l = hypot(x, y).coerceAtLeast(1e-4f); return Offset(x / l, y / l) }
/** Anterior normal for limbs (segment pointing distally). */
private fun limbFront(d: Offset) = d.norm().let { Offset(it.y, -it.x) }
/** Anterior normal for the torso (segment pointing from hip to shoulder). */
private fun torsoFront(d: Offset) = d.norm().let { Offset(-it.y, it.x) }

object FigureRenderer {

    fun drawSide(c: DemoCanvas, p: SidePose, muscles: Set<Muscle>, farLimbs: Boolean = true, farArm: Boolean = farLimbs, farLeg: Boolean = farLimbs) {
        val j = Joints(p)
        val body = c.pal.figure
        val far = c.pal.figureMuted
        val depth = Offset(-0.03f, -0.012f)
        // Far limbs first (muted) for depth.
        if (farLeg) {
            c.limb(j.hip + depth, j.knee + depth, 0.12f, 0.09f, far)
            c.limb(j.knee + depth, j.ankle + depth, 0.088f, 0.06f, far)
            c.line(j.ankle + depth, j.toe + depth, 0.05f, far)
        }
        if (farArm) {
            c.limb(j.shoulder + depth, j.elbow + depth, 0.08f, 0.065f, far)
            c.limb(j.elbow + depth, j.wrist + depth, 0.065f, 0.05f, far)
            c.circle(j.wrist + depth, 0.035f, far)
        }
        // Torso (tapered), neck, head
        c.limb(j.hip, j.shoulder, 0.17f, 0.21f, body)
        c.line(j.shoulder, j.neck + j.torsoDir * 0.02f, 0.07f, body)
        c.circle(j.head, Body.HEAD_R, body)
        // Near leg
        c.limb(j.hip, j.knee, 0.13f, 0.095f, body)
        c.limb(j.knee, j.ankle, 0.092f, 0.062f, body)
        c.line(j.ankle, j.toe, 0.055f, body)
        muscleOverlays(c, j, muscles, before = false)
        // Near arm on top
        c.limb(j.shoulder, j.elbow, 0.085f, 0.07f, body)
        c.limb(j.elbow, j.wrist, 0.07f, 0.055f, body)
        c.circle(j.wrist, 0.038f, body)
        armOverlays(c, j, muscles)
    }

    private fun accent(c: DemoCanvas) = c.pal.accent

    private fun muscleOverlays(c: DemoCanvas, j: Joints, m: Set<Muscle>, before: Boolean) {
        val a = accent(c)
        val td = j.shoulder - j.hip
        val tf = torsoFront(td)
        fun onTorso(from: Float, to: Float, side: Float, width: Float) {
            val p1 = j.hip + td * from + tf * side
            val p2 = j.hip + td * to + tf * side
            c.line(p1, p2, width, a)
        }
        if (Muscle.CHEST in m) onTorso(0.62f, 0.86f, 0.055f, 0.075f)
        if (Muscle.UPPER_CHEST in m) onTorso(0.74f, 0.9f, 0.06f, 0.07f)
        if (Muscle.ABS in m) onTorso(0.18f, 0.55f, 0.055f, 0.06f)
        if (Muscle.LATS in m) onTorso(0.42f, 0.8f, -0.06f, 0.07f)
        if (Muscle.UPPER_BACK in m) onTorso(0.72f, 0.92f, -0.065f, 0.07f)
        if (Muscle.GLUTES in m) c.circle(j.hip + tf * -0.055f + td.norm() * -0.01f, 0.07f, a)
        val th = j.knee - j.hip
        val thf = limbFront(th)
        if (Muscle.QUADS in m) c.line(j.hip + th * 0.2f + thf * 0.035f, j.hip + th * 0.85f + thf * 0.028f, 0.065f, a)
        if (Muscle.HAMSTRINGS in m) c.line(j.hip + th * 0.25f - thf * 0.035f, j.hip + th * 0.85f - thf * 0.025f, 0.06f, a)
        val sh = j.ankle - j.knee
        val shf = limbFront(sh)
        if (Muscle.CALVES in m) c.line(j.knee + sh * 0.15f - shf * 0.03f, j.knee + sh * 0.6f - shf * 0.02f, 0.06f, a)
    }

    private fun armOverlays(c: DemoCanvas, j: Joints, m: Set<Muscle>) {
        val a = accent(c)
        val ua = j.elbow - j.shoulder
        val uf = limbFront(ua)
        if (Muscle.DELTS in m) c.circle(j.shoulder + ua * 0.12f, 0.06f, a)
        if (Muscle.REAR_DELTS in m) c.circle(j.shoulder + ua * 0.1f - uf * 0.02f, 0.055f, a)
        if (Muscle.BICEPS in m) c.line(j.shoulder + ua * 0.3f + uf * 0.022f, j.shoulder + ua * 0.85f + uf * 0.02f, 0.05f, a)
        if (Muscle.TRICEPS in m) c.line(j.shoulder + ua * 0.25f - uf * 0.022f, j.shoulder + ua * 0.85f - uf * 0.02f, 0.052f, a)
        if (Muscle.FOREARMS in m) {
            val fa = j.wrist - j.elbow
            c.line(j.elbow + fa * 0.15f, j.elbow + fa * 0.6f, 0.045f, a)
        }
    }

    /**
     * Front/rear view seated figure. Shoulders at (±0.2, -0.5) relative to the pelvis centre at the origin.
     */
    fun drawFront(c: DemoCanvas, p: FrontPose, muscles: Set<Muscle>, machine: (DemoCanvas, Offset, Offset, Offset, Offset) -> Unit) {
        val body = c.pal.figure
        val shoulderL = Offset(-0.19f, -0.5f + p.lift)
        val shoulderR = Offset(0.19f, -0.5f + p.lift)
        val hip = Offset(0f, 0f)
        // legs (seated: thighs come towards viewer so appear short)
        if (p.seated) {
            listOf(-1f, 1f).forEach { s ->
                c.limb(Offset(0.09f * s, 0.02f), Offset(0.13f * s, 0.16f), 0.13f, 0.11f, c.pal.figureMuted)
                c.limb(Offset(0.13f * s, 0.16f), Offset(0.14f * s, 0.55f), 0.095f, 0.065f, body)
                c.line(Offset(0.14f * s, 0.57f), Offset(0.17f * s, 0.6f), 0.06f, body)
            }
        } else {
            listOf(-1f, 1f).forEach { s ->
                c.limb(Offset(0.09f * s, 0.0f), Offset(0.11f * s, 0.44f), 0.13f, 0.095f, body)
                c.limb(Offset(0.11f * s, 0.44f), Offset(0.12f * s, 0.86f), 0.092f, 0.062f, body)
            }
        }
        // torso as trapezoid
        val path = Path().apply {
            val a = c.w.p(Offset(-0.13f, 0.02f)); val b = c.w.p(Offset(0.13f, 0.02f))
            val cc = c.w.p(shoulderR + Offset(0.03f, 0.02f)); val d = c.w.p(shoulderL + Offset(-0.03f, 0.02f))
            moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(cc.x, cc.y); lineTo(d.x, d.y); close()
        }
        c.draw.drawPath(path, body)
        c.circle(shoulderL, 0.06f, body); c.circle(shoulderR, 0.06f, body)
        c.line(Offset(0f, -0.5f + p.lift), Offset(0f, -0.58f + p.lift), 0.07f, body)
        c.circle(Offset(0f, -0.68f + p.lift), Body.HEAD_R, body)
        if (p.rear) c.line(Offset(0f, -0.46f + p.lift), Offset(0f, -0.08f), 0.012f, c.pal.figureMuted)

        val a = c.pal.accent
        if (Muscle.UPPER_BACK in muscles) {
            c.line(Offset(-0.1f, -0.42f + p.lift), Offset(0.1f, -0.42f + p.lift), 0.07f, a)
        }
        if (Muscle.CHEST in muscles) {
            c.line(Offset(-0.12f, -0.38f + p.lift), Offset(-0.03f, -0.36f + p.lift), 0.075f, a)
            c.line(Offset(0.12f, -0.38f + p.lift), Offset(0.03f, -0.36f + p.lift), 0.075f, a)
        }

        // arms
        val elbows = mutableListOf<Offset>()
        val hands = mutableListOf<Offset>()
        listOf(shoulderL to -1f, shoulderR to 1f).forEach { (sh, s) ->
            val proj = kotlin.math.cos(Math.toRadians(p.horizontal.toDouble())).toFloat().coerceAtLeast(0.12f)
            val abd = Math.toRadians(p.abduction.toDouble())
            val ux = (kotlin.math.sin(abd).toFloat() * s) * proj
            val uy = kotlin.math.cos(abd).toFloat()
            val upper = Offset(ux, uy).let { it / hypot(it.x, it.y).coerceAtLeast(1e-3f) * (Body.UPPER_ARM * hypot(ux, uy)) }
            val elbow = sh + upper
            val fore = if (p.forearmUp) Offset(0f, -Body.FOREARM * 0.95f) else {
                val bend = Math.toRadians((p.abduction - p.elbow).toDouble())
                Offset(kotlin.math.sin(bend).toFloat() * s * proj, kotlin.math.cos(bend).toFloat()) * Body.FOREARM
            }
            val hand = elbow + fore
            elbows += elbow; hands += hand
        }
        machine(c, elbows[0], elbows[1], hands[0], hands[1])
        listOf(0, 1).forEach { i ->
            val sh = if (i == 0) shoulderL else shoulderR
            c.limb(sh, elbows[i], 0.085f, 0.07f, body)
            c.limb(elbows[i], hands[i], 0.07f, 0.055f, body)
            c.circle(hands[i], 0.038f, body)
            if (Muscle.DELTS in muscles || Muscle.REAR_DELTS in muscles) c.circle(sh + (elbows[i] - sh) * 0.15f, 0.06f, a)
        }
    }
}
