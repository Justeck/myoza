package app.myoza.designsystem.demo

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Side-view skeletal pose in "metres", y pointing down, figure facing +x.
 * Segment angles are absolute, in degrees, measured from straight down (0°) and increasing towards
 * the front of the body (90° = pointing forward, 180° = pointing up, 270° = pointing backward).
 */
data class SidePose(
    val hip: Offset,
    val torso: Float,
    val upperArm: Float,
    val forearm: Float,
    val thigh: Float,
    val shin: Float,
    val foot: Float = 90f,
    val headNod: Float = 0f,
)

object Body {
    const val TORSO = 0.50f
    const val NECK = 0.07f
    const val HEAD_R = 0.105f
    const val UPPER_ARM = 0.29f
    const val FOREARM = 0.26f
    const val THIGH = 0.44f
    const val SHIN = 0.43f
    const val FOOT = 0.17f
}

fun dir(deg: Float): Offset {
    val r = deg * PI.toFloat() / 180f
    return Offset(sin(r), cos(r))
}

fun angleOf(v: Offset): Float {
    // inverse of dir(): returns degrees from down, increasing towards +x
    val a = atan2(v.x, v.y) * 180f / PI.toFloat()
    return a
}

fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
fun lerp(a: Offset, b: Offset, t: Float) = Offset(lerp(a.x, b.x, t), lerp(a.y, b.y, t))

fun lerp(a: SidePose, b: SidePose, t: Float) = SidePose(
    hip = lerp(a.hip, b.hip, t), torso = lerp(a.torso, b.torso, t), upperArm = lerp(a.upperArm, b.upperArm, t),
    forearm = lerp(a.forearm, b.forearm, t), thigh = lerp(a.thigh, b.thigh, t), shin = lerp(a.shin, b.shin, t),
    foot = lerp(a.foot, b.foot, t), headNod = lerp(a.headNod, b.headNod, t),
)

/** Joint positions derived from a [SidePose]. */
class Joints(p: SidePose) {
    val hip = p.hip
    val shoulder = hip + dir(p.torso) * Body.TORSO
    val neck = shoulder + dir(p.torso) * Body.NECK
    val head = neck + dir(p.torso + p.headNod) * Body.HEAD_R + Offset(0.015f, 0f)
    val elbow = shoulder + dir(p.upperArm) * Body.UPPER_ARM
    val wrist = elbow + dir(p.forearm) * Body.FOREARM
    val knee = hip + dir(p.thigh) * Body.THIGH
    val ankle = knee + dir(p.shin) * Body.SHIN
    val toe = ankle + dir(p.foot) * Body.FOOT
    val torsoDir = dir(p.torso)
}

/**
 * Two-bone inverse kinematics. Returns the middle joint for a chain root→mid→end reaching [target].
 * [bendSign] selects which side the middle joint bends to (+1: towards +x of the chain direction).
 */
fun solveTwoBone(root: Offset, target: Offset, l1: Float, l2: Float, bendSign: Float): Offset {
    val d = target - root
    val dist = hypot(d.x, d.y).coerceIn(0.0001f, l1 + l2 - 0.0001f)
    val base = atan2(d.y, d.x)
    val cosA = ((l1 * l1 + dist * dist - l2 * l2) / (2 * l1 * dist)).coerceIn(-1f, 1f)
    val a = acos(cosA) * bendSign
    return root + Offset(cos(base - a), sin(base - a)) * l1
}

/** Builds a side pose whose legs reach the given ankle position by IK (knee bends forward). */
fun SidePose.withLegsTo(ankle: Offset, footAngle: Float = 90f): SidePose {
    val knee = solveTwoBone(hip, ankle, Body.THIGH, Body.SHIN, bendSign = 1f)
    return copy(thigh = angleOf(knee - hip), shin = angleOf(ankle - knee), foot = footAngle)
}

/** Builds a side pose whose near arm reaches [hand] by IK. [elbowDown] picks the elbow side. */
fun SidePose.withArmTo(hand: Offset, elbowDown: Boolean = true): SidePose {
    val shoulder = hip + dir(torso) * Body.TORSO
    val elbow = solveTwoBone(shoulder, hand, Body.UPPER_ARM, Body.FOREARM, bendSign = if (elbowDown) -1f else 1f)
    return copy(upperArm = angleOf(elbow - shoulder), forearm = angleOf(hand - elbow))
}

/**
 * Front (or rear) view pose for frontal-plane and horizontal-plane movements.
 * abduction: 0° arms down, 90° arms horizontal out to the sides.
 * horizontal: 0° arms straight out to the sides, 90° arms pointing straight at the viewer (fully foreshortened).
 * elbow: flexion in degrees (0 = straight).
 */
data class FrontPose(
    val abduction: Float,
    val horizontal: Float = 0f,
    val elbow: Float = 10f,
    /** For pec-deck style: forearm direction, 180 = vertical up. */
    val forearmUp: Boolean = false,
    val rear: Boolean = false,
    val seated: Boolean = true,
    val lift: Float = 0f,
)

fun lerp(a: FrontPose, b: FrontPose, t: Float) = a.copy(
    abduction = lerp(a.abduction, b.abduction, t), horizontal = lerp(a.horizontal, b.horizontal, t),
    elbow = lerp(a.elbow, b.elbow, t), lift = lerp(a.lift, b.lift, t),
)
