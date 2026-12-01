package app.myoza.designsystem.demo

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.drawscope.scale
import app.myoza.designsystem.LocalMyozaPalette

/**
 * Looping exercise demonstration. If [staticProgress] is set the pose is frozen (used for the
 * start/finish thumbnails and when animations are disabled for accessibility).
 */
@Composable
fun ExerciseDemo(
    exerciseId: String,
    modifier: Modifier = Modifier,
    staticProgress: Float? = null,
    playing: Boolean = true,
    description: String = "",
) {
    val demo = remember(exerciseId) { Demos.forExercise(exerciseId) } ?: return
    val palette = LocalMyozaPalette.current
    var progress by remember(exerciseId) { mutableFloatStateOf(staticProgress ?: 0f) }
    if (staticProgress == null && playing) {
        LaunchedEffect(exerciseId) {
            val start = withFrameNanos { it }
            while (true) {
                withFrameNanos { now -> progress = Demos.progressAt(demo, (now - start) / 1_000_000_000f) }
            }
        }
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier.semantics { if (description.isNotEmpty()) contentDescription = description }) {
        val t = staticProgress ?: progress
        // Demonstrations always face "forward" in reading direction.
        if (rtl) {
            scale(-1f, 1f) { demo.render(DemoCanvas(this, WorldTransform(demo.bounds, size), palette), t) }
        } else {
            demo.render(DemoCanvas(this, WorldTransform(demo.bounds, size), palette), t)
        }
    }
}
