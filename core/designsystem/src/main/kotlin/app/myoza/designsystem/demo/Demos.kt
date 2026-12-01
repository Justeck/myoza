package app.myoza.designsystem.demo

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import app.myoza.designsystem.demo.Muscle.*
import app.myoza.domain.model.ExerciseCatalog
import app.myoza.domain.model.MovementPattern
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * One exercise demonstration. [render] draws the scene for movement progress t (0 = start
 * position, 1 = finish position). Cyclic demos (bike) treat t as a phase.
 */
class Demo(
    val key: String,
    val bounds: Rect,
    val muscles: Set<Muscle>,
    val cyclic: Boolean = false,
    /** Seconds for the concentric / eccentric portions. */
    val upSec: Float = 1.1f,
    val downSec: Float = 1.7f,
    val render: (DemoCanvas, Float) -> Unit,
)

private val SEATED_BOUNDS = Rect(-0.95f, -1.35f, 1.05f, 0.75f)
private val STANDING_BOUNDS = Rect(-0.85f, -1.55f, 1.05f, 0.95f)

private fun seatedBase(torso: Float, thigh: Float = 88f, shin: Float = 6f) =
    SidePose(hip = Offset.Zero, torso = torso, upperArm = 0f, forearm = 0f, thigh = thigh, shin = shin, foot = 95f)

private fun shoulderOf(p: SidePose) = p.hip + dir(p.torso) * Body.TORSO

/** Standard seated machine: seat pad, backrest along torso, frame to floor. */
private fun DemoCanvas.seatAndBack(p: SidePose, backrest: Boolean = true, floorY: Float = 0.62f) {
    val j = Joints(p)
    val back = Offset(-dir(p.torso).y, dir(p.torso).x) * -1f // posterior normal
    line(Offset(-0.22f, 0.09f), Offset(0.26f, 0.09f), 0.07f, pal.machineDetail)
    line(Offset(0.02f, 0.12f), Offset(0.02f, floorY), 0.05f, pal.machine)
    line(Offset(-0.25f, floorY), Offset(0.3f, floorY), 0.04f, pal.machine)
    if (backrest) {
        val a = j.hip + back * 0.11f + dir(p.torso) * 0.05f
        val b = j.hip + back * 0.11f + dir(p.torso) * 0.62f
        line(a, b, 0.07f, pal.machineDetail)
        line(a + back * 0.04f, Offset(a.x - 0.05f, floorY), 0.04f, pal.machine)
    }
    floor(floorY + 0.03f, -0.9f, 1.0f)
}

private fun ease(t: Float) = (0.5f - 0.5f * cos(PI.toFloat() * t.coerceIn(0f, 1f)))

object Demos {

    private val list: List<Demo> = listOf(
        // ------------------------------------------------------------ pressing
        Demo("chest_press_machine", SEATED_BOUNDS, setOf(CHEST, DELTS, TRICEPS)) { c, t ->
            val base = seatedBase(185f)
            val sh = shoulderOf(base)
            val hand = lerp(sh + Offset(0.08f, 0.1f), sh + Offset(0.52f, 0.04f), t)
            val p = base.withArmTo(hand)
            c.weightStack(Offset(-0.62f, 0.6f), 1.25f, t)
            c.seatAndBack(p)
            val pivot = Offset(-0.05f, -1.0f)
            c.line(pivot, hand + Offset(0f, -0.02f), 0.035f, c.pal.machine)
            c.circle(pivot, 0.035f, c.pal.machineDetail)
            FigureRenderer.drawSide(c, p, c0(CHEST, DELTS, TRICEPS))
            c.line(hand + Offset(0f, -0.08f), hand + Offset(0f, 0.08f), 0.035f, c.pal.machineDetail)
        },
        Demo("incline_chest_press_machine", SEATED_BOUNDS, setOf(UPPER_CHEST, DELTS, TRICEPS)) { c, t ->
            val base = seatedBase(202f, thigh = 84f)
            val sh = shoulderOf(base)
            val hand = lerp(sh + Offset(0.09f, 0.09f), sh + Offset(0.44f, -0.29f), t)
            val p = base.withArmTo(hand)
            c.weightStack(Offset(-0.7f, 0.6f), 1.25f, t)
            c.seatAndBack(p)
            val pivot = Offset(-0.25f, -1.05f)
            c.line(pivot, hand, 0.035f, c.pal.machine)
            c.circle(pivot, 0.035f, c.pal.machineDetail)
            FigureRenderer.drawSide(c, p, c0(UPPER_CHEST, DELTS, TRICEPS))
            c.line(hand + Offset(-0.03f, -0.07f), hand + Offset(0.03f, 0.07f), 0.035f, c.pal.machineDetail)
        },
        Demo("shoulder_press_machine", SEATED_BOUNDS, setOf(DELTS, TRICEPS)) { c, t ->
            val base = seatedBase(183f)
            val sh = shoulderOf(base)
            val hand = lerp(sh + Offset(0.07f, -0.02f), sh + Offset(0.06f, -0.53f), t)
            val p = base.withArmTo(hand)
            c.weightStack(Offset(-0.62f, 0.6f), 1.3f, t)
            c.seatAndBack(p)
            c.line(Offset(-0.2f, -1.2f), hand, 0.03f, c.pal.machine)
            FigureRenderer.drawSide(c, p, c0(DELTS, TRICEPS))
            c.line(hand + Offset(-0.06f, 0f), hand + Offset(0.06f, 0f), 0.035f, c.pal.machineDetail)
        },
        // ------------------------------------------------------------ pulling
        Demo("lat_pulldown", Rect(-0.95f, -1.5f, 1.05f, 0.75f), setOf(LATS, UPPER_BACK, BICEPS)) { c, t ->
            val base = seatedBase(192f, thigh = 90f, shin = 0f)
            val sh = shoulderOf(base)
            val hand = lerp(sh + Offset(0.08f, -0.53f), sh + Offset(0.11f, 0.04f), t)
            val p = base.withArmTo(hand)
            c.seatAndBack(p, backrest = false)
            // tower + knee pad
            c.line(Offset(-0.45f, 0.62f), Offset(-0.45f, -1.35f), 0.05f, c.pal.machine)
            c.line(Offset(-0.45f, -1.35f), Offset(0.15f, -1.35f), 0.05f, c.pal.machine)
            c.circle(Offset(0.12f, -1.32f), 0.04f, c.pal.machineDetail)
            c.line(Offset(0.12f, -1.32f), hand, 0.012f, c.pal.machineDetail)
            c.weightStack(Offset(-0.62f, 0.6f), 1.2f, t)
            c.line(Offset(0.18f, -0.12f), Offset(0.42f, -0.12f), 0.07f, c.pal.machineDetail)
            FigureRenderer.drawSide(c, p, c0(LATS, UPPER_BACK, BICEPS))
            c.line(hand + Offset(-0.05f, 0.0f), hand + Offset(0.09f, 0.0f), 0.03f, c.pal.machineDetail)
        },
        Demo("seated_cable_row", SEATED_BOUNDS, setOf(UPPER_BACK, LATS, BICEPS, REAR_DELTS)) { c, t ->
            val legs = SidePose(Offset.Zero, 180f, 0f, 0f, 80f, 100f, 170f).withLegsTo(Offset(0.72f, 0.0f), 180f)
            val base = legs.copy(torso = lerp(168f, 182f, t))
            val sh = shoulderOf(base)
            val p = base.withArmTo(lerp(sh + Offset(0.53f, 0.16f), sh + Offset(0.13f, 0.3f), t))
            c.line(Offset(-0.35f, 0.09f), Offset(0.3f, 0.09f), 0.07f, c.pal.machineDetail)
            c.line(Offset(-0.3f, 0.12f), Offset(-0.3f, 0.36f), 0.05f, c.pal.machine)
            c.line(Offset(0.2f, 0.12f), Offset(0.2f, 0.36f), 0.05f, c.pal.machine)
            c.line(Offset(-0.5f, 0.38f), Offset(1.0f, 0.38f), 0.04f, c.pal.machine)
            c.line(Offset(0.8f, -0.1f), Offset(0.8f, 0.38f), 0.06f, c.pal.machineDetail)
            c.circle(Offset(0.95f, -0.18f), 0.04f, c.pal.machineDetail)
            c.line(Offset(0.95f, -0.18f), Joints(p).wrist, 0.012f, c.pal.machineDetail)
            c.floor(0.41f, -0.9f, 1.05f)
            FigureRenderer.drawSide(c, p, c0(UPPER_BACK, LATS, BICEPS, REAR_DELTS))
            c.line(Joints(p).wrist + Offset(0f, -0.05f), Joints(p).wrist + Offset(0f, 0.05f), 0.03f, c.pal.machineDetail)
        },
        // ------------------------------------------------------------ arms
        Demo("preacher_curl_machine", SEATED_BOUNDS, setOf(BICEPS, FOREARMS)) { c, t ->
            val base = seatedBase(165f).copy(upperArm = 52f, forearm = lerp(58f, 168f, t))
            val j = Joints(base)
            c.weightStack(Offset(0.75f, 0.6f), 1.15f, t)
            c.seatAndBack(base, backrest = false)
            // angled arm pad from elbow back towards armpit
            val padDir = j.shoulder - j.elbow
            c.line(j.elbow + padDir * -0.05f + Offset(0.0f, 0.06f), j.elbow + padDir * 0.8f + Offset(0.03f, 0.06f), 0.06f, c.pal.machineDetail)
            c.line(j.elbow + Offset(0.0f, 0.1f), Offset(j.elbow.x, 0.6f), 0.05f, c.pal.machine)
            c.circle(j.elbow, 0.03f, c.pal.machine)
            c.line(j.elbow, j.wrist, 0.03f, c.pal.machine)
            FigureRenderer.drawSide(c, base, c0(BICEPS, FOREARMS))
        },
        Demo("cable_curl", STANDING_BOUNDS, setOf(BICEPS, FOREARMS)) { c, t ->
            val p = SidePose(Offset.Zero, 178f, 4f, lerp(14f, 160f, t), 3f, 0f, 90f)
            c.circle(Offset(0.48f, 0.82f), 0.04f, c.pal.machineDetail)
            c.line(Offset(0.48f, 0.82f), Joints(p).wrist, 0.012f, c.pal.machineDetail)
            c.line(Offset(0.55f, -1.45f), Offset(0.55f, 0.88f), 0.06f, c.pal.machine)
            c.floor(0.9f, -0.8f, 1.0f)
            FigureRenderer.drawSide(c, p, c0(BICEPS, FOREARMS))
        },
        Demo("cable_triceps_pushdown", STANDING_BOUNDS, setOf(TRICEPS)) { c, t ->
            val p = SidePose(Offset.Zero, 172f, 4f, lerp(140f, 8f, t), 3f, 0f, 90f)
            val j = Joints(p)
            c.line(Offset(0.62f, -1.5f), Offset(0.62f, 0.88f), 0.06f, c.pal.machine)
            c.circle(Offset(0.5f, -1.38f), 0.04f, c.pal.machineDetail)
            c.line(Offset(0.5f, -1.38f), j.wrist, 0.012f, c.pal.machineDetail)
            c.floor(0.9f, -0.8f, 1.0f)
            FigureRenderer.drawSide(c, p, c0(TRICEPS))
            c.line(j.wrist + Offset(-0.03f, 0f), j.wrist + Offset(0.06f, 0f), 0.03f, c.pal.machineDetail)
        },
        Demo("overhead_cable_triceps_extension", STANDING_BOUNDS, setOf(TRICEPS)) { c, t ->
            val p = SidePose(Offset.Zero, 160f, 165f, lerp(320f, 172f, t), 10f, -8f, 90f)
            val j = Joints(p)
            c.line(Offset(-0.6f, -1.5f), Offset(-0.6f, 0.88f), 0.06f, c.pal.machine)
            c.circle(Offset(-0.55f, -0.55f), 0.04f, c.pal.machineDetail)
            c.line(Offset(-0.55f, -0.55f), j.wrist, 0.012f, c.pal.machineDetail)
            c.floor(0.9f, -0.8f, 1.0f)
            FigureRenderer.drawSide(c, p, c0(TRICEPS))
        },
        // ------------------------------------------------------------ shoulders (front/rear views)
        Demo("lateral_raise_machine", Rect(-0.9f, -1.0f, 0.9f, 0.75f), setOf(DELTS)) { c, t ->
            val pose = FrontPose(abduction = lerp(14f, 88f, t), elbow = 18f)
            c.line(Offset(-0.25f, 0.05f), Offset(0.25f, 0.05f), 0.08f, c.pal.machineDetail)
            c.line(Offset(0f, 0.08f), Offset(0f, 0.62f), 0.05f, c.pal.machine)
            c.line(Offset(-0.18f, -0.55f), Offset(0.18f, -0.55f), 0.04f, c.pal.machine)
            c.floor(0.65f, -0.8f, 0.8f)
            FigureRenderer.drawFront(c, pose, c0(DELTS)) { cc, eL, eR, _, _ ->
                listOf(Offset(-0.19f, -0.5f) to eL, Offset(0.19f, -0.5f) to eR).forEach { (sh, el) ->
                    val d = el - sh
                    val outward = Offset(if (el.x < 0) -1f else 1f, 0f)
                    cc.line(sh + d * 0.5f + outward * 0.06f, sh + d * 1.05f + outward * 0.06f, 0.06f, cc.pal.machineDetail)
                    cc.line(sh, sh + d * 1.0f + outward * 0.06f, 0.025f, cc.pal.machine)
                }
            }
        },
        Demo("reverse_pec_deck", Rect(-0.95f, -1.0f, 0.95f, 0.75f), setOf(REAR_DELTS, UPPER_BACK)) { c, t ->
            val pose = FrontPose(abduction = 88f, horizontal = lerp(78f, 2f, t), elbow = 8f, rear = true)
            c.line(Offset(-0.06f, -0.75f), Offset(-0.06f, 0.62f), 0.06f, c.pal.machine)
            c.line(Offset(0.06f, -0.75f), Offset(0.06f, 0.62f), 0.06f, c.pal.machine)
            c.floor(0.65f, -0.85f, 0.85f)
            FigureRenderer.drawFront(c, pose, c0(REAR_DELTS, UPPER_BACK)) { cc, _, _, hL, hR ->
                cc.line(Offset(0f, -0.62f), hL, 0.022f, cc.pal.machine)
                cc.line(Offset(0f, -0.62f), hR, 0.022f, cc.pal.machine)
                cc.line(hL + Offset(0f, -0.07f), hL + Offset(0f, 0.07f), 0.035f, cc.pal.machineDetail)
                cc.line(hR + Offset(0f, -0.07f), hR + Offset(0f, 0.07f), 0.035f, cc.pal.machineDetail)
            }
        },
        Demo("pec_deck", Rect(-0.95f, -1.0f, 0.95f, 0.75f), setOf(CHEST, DELTS)) { c, t ->
            val pose = FrontPose(abduction = 88f, horizontal = lerp(0f, 72f, t), elbow = 90f, forearmUp = true)
            c.line(Offset(-0.2f, -0.75f), Offset(0.2f, -0.75f), 0.05f, c.pal.machine)
            c.line(Offset(0f, -0.75f), Offset(0f, 0.62f), 0.06f, c.pal.machine)
            c.floor(0.65f, -0.85f, 0.85f)
            FigureRenderer.drawFront(c, pose, c0(CHEST)) { cc, eL, eR, hL, hR ->
                cc.line(eL + Offset(0f, 0.02f), hL, 0.07f, cc.pal.machineDetail)
                cc.line(eR + Offset(0f, 0.02f), hR, 0.07f, cc.pal.machineDetail)
            }
        },
        // ------------------------------------------------------------ legs
        Demo("leg_press", Rect(-0.95f, -1.15f, 1.15f, 0.6f), setOf(QUADS, GLUTES)) { c, t ->
            val u = dir(130f)
            val ankle = u * lerp(0.42f, 0.82f, t)
            val p = SidePose(Offset.Zero, 228f, 0f, 0f, 0f, 0f).withLegsTo(ankle, 212f).copy(upperArm = 300f, forearm = 330f)
            val j = Joints(p)
            // seat + back pad
            val torsoD = dir(p.torso)
            val back = Offset(torsoD.y, -torsoD.x)
            c.line(Offset(-0.15f, 0.09f), Offset(0.12f, 0.06f), 0.07f, c.pal.machineDetail)
            c.line(j.hip + back * 0.1f, j.hip + back * 0.1f + torsoD * 0.6f, 0.07f, c.pal.machineDetail)
            c.line(Offset(-0.2f, 0.12f), Offset(-0.2f, 0.45f), 0.05f, c.pal.machine)
            // rails and sled
            c.line(u * 0.25f + Offset(0.12f, 0.12f), u * 1.25f + Offset(0.12f, 0.12f), 0.035f, c.pal.machine)
            val perp = Offset(-u.y, u.x)
            val plateC = ankle + u * 0.04f
            c.line(plateC - perp * 0.25f, plateC + perp * 0.2f, 0.05f, c.pal.machineDetail)
            c.line(Offset(-0.6f, 0.45f), Offset(1.1f, 0.45f), 0.04f, c.pal.machine)
            c.floor(0.48f, -0.9f, 1.1f)
            FigureRenderer.drawSide(c, p, c0(QUADS, GLUTES), farArm = false)
        },
        Demo("leg_extension", SEATED_BOUNDS, setOf(QUADS)) { c, t ->
            val p = seatedBase(182f, thigh = 86f, shin = lerp(2f, 84f, t)).copy(upperArm = 10f, forearm = 70f)
            val j = Joints(p)
            c.seatAndBack(p)
            c.circle(j.knee, 0.03f, c.pal.machine)
            c.line(j.knee, j.ankle + dir(p.shin) * 0.02f, 0.03f, c.pal.machine)
            c.circle(j.ankle + Offset(0.06f, 0f).let { val d = dir(p.shin); Offset(d.y, -d.x) * 0.06f }, 0.05f, c.pal.machineDetail)
            FigureRenderer.drawSide(c, p, c0(QUADS))
        },
        Demo("seated_leg_curl", SEATED_BOUNDS, setOf(HAMSTRINGS)) { c, t ->
            val p = seatedBase(176f, thigh = 90f, shin = lerp(78f, -22f, t)).copy(upperArm = 15f, forearm = 70f)
            val j = Joints(p)
            c.seatAndBack(p)
            c.line(j.hip + Offset(0.12f, -0.1f), j.knee + Offset(-0.02f, -0.1f), 0.06f, c.pal.machineDetail)
            c.circle(j.knee, 0.03f, c.pal.machine)
            val sd = dir(p.shin)
            val behind = Offset(-sd.y, sd.x) * -1f
            c.line(j.knee, j.ankle + behind * 0.065f, 0.03f, c.pal.machine)
            FigureRenderer.drawSide(c, p, c0(HAMSTRINGS))
            c.circle(j.ankle + behind * 0.065f, 0.05f, c.pal.machineDetail)
        },
        Demo("hip_thrust_machine", Rect(-1.05f, -0.75f, 1.0f, 0.75f), setOf(GLUTES, HAMSTRINGS)) { c, t ->
            val shoulder = Offset(-0.46f, -0.02f)
            val hip = lerp(Offset(-0.02f, 0.24f), Offset(0.0f, -0.08f), t)
            val torso = angleOf(shoulder - hip)
            val p = SidePose(hip, torso, 0f, 0f, 0f, 0f).withLegsTo(Offset(0.41f, 0.43f), 95f)
            val pf = p.copy(upperArm = torso + 120f, forearm = torso + 160f)
            c.line(Offset(-0.75f, 0.05f), Offset(-0.38f, 0.05f), 0.09f, c.pal.machineDetail)
            c.line(Offset(-0.6f, 0.1f), Offset(-0.6f, 0.47f), 0.05f, c.pal.machine)
            c.floor(0.5f, -1.0f, 0.95f)
            FigureRenderer.drawSide(c, pf, c0(GLUTES, HAMSTRINGS))
            c.line(hip + Offset(-0.12f, -0.09f), hip + Offset(0.14f, -0.09f), 0.06f, c.pal.machineDetail)
            c.line(hip + Offset(0.14f, -0.09f), Offset(0.3f, 0.47f), 0.03f, c.pal.machine)
        },
        Demo("calf_raise_machine", STANDING_BOUNDS, setOf(CALVES)) { c, t ->
            val foot = lerp(118f, 58f, t)
            val toe = Offset(0.18f, 0.86f)
            val ankle = toe - dir(foot) * Body.FOOT
            val hip = ankle - Offset(0f, Body.THIGH + Body.SHIN)
            val p = SidePose(hip, 180f, 10f, 150f, 0f, 0f, foot)
            val j = Joints(p)
            c.line(Offset(0.05f, 0.9f), Offset(0.4f, 0.9f), 0.09f, c.pal.machineDetail)
            c.line(Offset(-0.45f, -1.5f), Offset(-0.45f, 0.95f), 0.06f, c.pal.machine)
            c.line(Offset(-0.45f, j.shoulder.y - 0.06f), j.shoulder + Offset(0f, -0.06f), 0.04f, c.pal.machine)
            c.floor(0.96f, -0.8f, 1.0f)
            FigureRenderer.drawSide(c, p, c0(CALVES))
            c.line(j.shoulder + Offset(-0.1f, -0.07f), j.shoulder + Offset(0.12f, -0.07f), 0.06f, c.pal.machineDetail)
        },
        // ------------------------------------------------------------ core
        Demo("ab_crunch_machine", SEATED_BOUNDS, setOf(ABS)) { c, t ->
            val torso = lerp(186f, 148f, t)
            val p = seatedBase(torso, thigh = 86f, shin = 10f).copy(upperArm = torso - 30f, forearm = torso + 30f)
            val j = Joints(p)
            c.seatAndBack(seatedBase(186f), backrest = true)
            c.circle(j.ankle + Offset(-0.06f, 0.0f), 0.05f, c.pal.machineDetail)
            val tf = Offset(-dir(torso).y, dir(torso).x)
            c.line(j.shoulder + tf * 0.12f + dir(torso) * -0.05f, j.shoulder + tf * 0.12f + dir(torso) * -0.25f, 0.06f, c.pal.machineDetail)
            FigureRenderer.drawSide(c, p, c0(ABS))
        },
        Demo("reverse_crunch", Rect(-1.0f, -0.95f, 1.0f, 0.45f), setOf(ABS)) { c, t ->
            val hip = lerp(Offset(0f, 0f), Offset(0.02f, -0.07f), t)
            val torso = lerp(270f, 262f, t)
            val p = SidePose(hip, torso, 90f, 92f, lerp(180f, 222f, t), lerp(90f, 128f, t), lerp(90f, 120f, t))
            c.line(Offset(-0.85f, 0.11f), Offset(0.4f, 0.11f), 0.06f, c.pal.machineDetail)
            c.floor(0.16f, -0.95f, 0.95f)
            FigureRenderer.drawSide(c, p, c0(ABS))
        },
        // ------------------------------------------------------------ cardio / wellness
        Demo("upright_bike", Rect(-0.8f, -1.2f, 1.2f, 0.95f), setOf(QUADS, GLUTES, CALVES), cyclic = true) { c, t ->
            val crank = Offset(0.32f, 0.55f)
            val a = 2 * PI.toFloat() * t
            val pedal = crank + Offset(cos(a), sin(a)) * 0.17f
            val base = SidePose(Offset.Zero, 158f, 0f, 0f, 0f, 0f)
            val p = base.withLegsTo(pedal + Offset(-0.03f, -0.05f), 100f).withArmTo(Offset(0.62f, -0.3f))
            c.line(Offset(-0.12f, 0.06f), Offset(0.14f, 0.06f), 0.06f, c.pal.machineDetail)
            c.line(Offset(0f, 0.08f), crank, 0.05f, c.pal.machine)
            c.line(crank, Offset(0.62f, -0.32f), 0.05f, c.pal.machine)
            c.line(Offset(0.55f, -0.32f), Offset(0.72f, -0.32f), 0.04f, c.pal.machineDetail)
            c.ring(Offset(0.72f, 0.5f), 0.2f, 0.04f, c.pal.machine)
            c.line(Offset(-0.3f, 0.82f), Offset(0.95f, 0.82f), 0.05f, c.pal.machine)
            c.line(crank, Offset(0.72f, 0.5f), 0.02f, c.pal.machineDetail)
            c.line(crank, pedal, 0.03f, c.pal.machineDetail)
            c.floor(0.86f, -0.75f, 1.15f)
            FigureRenderer.drawSide(c, p, c0(QUADS, GLUTES, CALVES), farLimbs = false)
        },
        Demo("sauna", Rect(-0.9f, -1.35f, 1.0f, 0.7f), emptySet(), cyclic = true) { c, t ->
            val breath = sin(2 * PI.toFloat() * t) * 1.5f
            val p = seatedBase(182f + breath, thigh = 86f, shin = 2f).copy(upperArm = 18f, forearm = 70f, headNod = 8f)
            c.line(Offset(-0.5f, 0.09f), Offset(0.4f, 0.09f), 0.08f, c.pal.machineDetail)
            c.line(Offset(-0.5f, 0.12f), Offset(-0.5f, 0.62f), 0.05f, c.pal.machine)
            c.line(Offset(-0.62f, -1.25f), Offset(-0.62f, 0.62f), 0.03f, c.pal.machine)
            c.floor(0.65f, -0.85f, 0.95f)
            for (k in 0..2) {
                val phase = (t + k / 3f) % 1f
                val x = 0.55f + k * 0.13f
                val y0 = 0.4f - phase * 1.2f
                val pts = (0..8).map { i -> Offset(x + sin((i / 8f + phase) * 2 * PI.toFloat()) * 0.025f, y0 - i * 0.04f) }
                c.polyline(pts, 0.012f, c.pal.accent.copy(alpha = (1f - phase) * 0.6f))
            }
            FigureRenderer.drawSide(c, p, emptySet())
        },
    )

    private fun c0(vararg m: Muscle) = m.toSet()

    private val byKey = list.associateBy { it.key }

    private val aliases = mapOf(
        "incline_dumbbell_press" to "incline_chest_press_machine",
        "smith_incline_press" to "incline_chest_press_machine",
        "dumbbell_bench_press" to "chest_press_machine",
        "cable_fly" to "pec_deck",
        "machine_pulldown" to "lat_pulldown",
        "assisted_pull_up" to "lat_pulldown",
        "single_arm_cable_pulldown" to "lat_pulldown",
        "seated_row_machine" to "seated_cable_row",
        "chest_supported_row_machine" to "seated_cable_row",
        "cable_lateral_raise" to "lateral_raise_machine",
        "dumbbell_lateral_raise" to "lateral_raise_machine",
        "dumbbell_shoulder_press" to "shoulder_press_machine",
        "face_pull" to "reverse_pec_deck",
        "cable_rear_delt_fly" to "reverse_pec_deck",
        "dumbbell_curl" to "cable_curl",
        "triceps_extension_machine" to "cable_triceps_pushdown",
        "leg_press_selectorized" to "leg_press",
        "hack_squat" to "leg_press",
        "lying_leg_curl" to "seated_leg_curl",
        "glute_kickback_machine" to "hip_thrust_machine",
        "seated_calf_raise" to "calf_raise_machine",
        "leg_press_calf_raise" to "calf_raise_machine",
        "cable_crunch" to "ab_crunch_machine",
        "hanging_knee_raise" to "reverse_crunch",
        "captains_chair_knee_raise" to "reverse_crunch",
    )

    private val patternFallback = mapOf(
        MovementPattern.HORIZONTAL_PUSH to "chest_press_machine", MovementPattern.INCLINE_PUSH to "incline_chest_press_machine",
        MovementPattern.VERTICAL_PUSH to "shoulder_press_machine", MovementPattern.VERTICAL_PULL to "lat_pulldown",
        MovementPattern.HORIZONTAL_PULL to "seated_cable_row", MovementPattern.SHOULDER_ABDUCTION to "lateral_raise_machine",
        MovementPattern.REAR_DELT_FLY to "reverse_pec_deck", MovementPattern.CHEST_FLY to "pec_deck",
        MovementPattern.ELBOW_FLEXION to "preacher_curl_machine", MovementPattern.ELBOW_EXTENSION to "cable_triceps_pushdown",
        MovementPattern.SQUAT to "leg_press", MovementPattern.HIP_HINGE to "hip_thrust_machine", MovementPattern.HIP_EXTENSION to "hip_thrust_machine",
        MovementPattern.KNEE_FLEXION to "seated_leg_curl", MovementPattern.KNEE_EXTENSION to "leg_extension",
        MovementPattern.PLANTAR_FLEXION to "calf_raise_machine", MovementPattern.SPINAL_FLEXION to "ab_crunch_machine",
        MovementPattern.HIP_FLEXION to "reverse_crunch", MovementPattern.CYCLING to "upright_bike", MovementPattern.WELLNESS to "sauna",
    )

    val keys: Set<String> get() = byKey.keys

    /** Resolves the demonstration for an exercise id (exact, alias, then movement pattern). */
    fun forExercise(exerciseId: String): Demo? {
        byKey[exerciseId]?.let { return it }
        aliases[exerciseId]?.let { k -> byKey[k]?.let { return it } }
        val def = ExerciseCatalog[exerciseId] ?: return null
        byKey[def.animationKey]?.let { return it }
        return patternFallback[def.pattern]?.let { byKey[it] }
    }

    /** True if the exercise has its own dedicated animation (not an alias/fallback). */
    fun isDedicated(exerciseId: String) = exerciseId in byKey

    /** Movement progress (0..1) for an elapsed loop time in seconds. */
    fun progressAt(demo: Demo, seconds: Float): Float {
        if (demo.cyclic) return (seconds / 1.4f) % 1f
        val hold = 0.35f
        val period = demo.upSec + hold + demo.downSec + hold
        val s = seconds % period
        return when {
            s < demo.upSec -> ease(s / demo.upSec)
            s < demo.upSec + hold -> 1f
            s < demo.upSec + hold + demo.downSec -> 1f - ease((s - demo.upSec - hold) / demo.downSec)
            else -> 0f
        }
    }
}
