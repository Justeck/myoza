package app.myoza.phone.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import app.myoza.designsystem.demo.ExerciseDemo
import app.myoza.domain.model.ExerciseCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Where an exercise's visuals come from. The UI only talks to [ExerciseMedia]; adding a new kind (e.g. licensed animated
 * clips later) means adding a case here and a renderer below, nothing else changes.
 */
sealed interface MediaSource {
    /** Built-in vector demo (curated exercises without a faithful licensed illustration). */
    data class Procedural(val key: String) : MediaSource
    /** Licensed start/peak pair: shown as a slow crossfade, or a single frame when a static pose is requested. */
    data class StillPair(val start: String, val peak: String) : MediaSource
    /** Licensed single main pose. */
    data class Still(val main: String) : MediaSource
    /** User-made exercise: neutral placeholder (never borrow another exercise's picture). */
    data object Placeholder : MediaSource
    /** Future licensed animation (asset or downloaded content-pack path); falls back to [fallback] until available. */
    data class Animated(val path: String, val fallback: MediaSource) : MediaSource
}

object ExerciseMediaResolver {
    private const val DIR = "repdb/img"

    fun sourceFor(exerciseId: String): MediaSource {
        val def = ExerciseCatalog[exerciseId]
        val media = def?.mediaId
        return when {
            def?.source == app.myoza.domain.model.ExerciseSource.CUSTOM -> MediaSource.Placeholder
            media != null && def.mediaFrames >= 2 -> MediaSource.StillPair("$DIR/$media-start.webp", "$DIR/$media-peak.webp")
            media != null && def.mediaFrames == 1 -> MediaSource.Still("$DIR/$media-main.webp")
            else -> MediaSource.Procedural(def?.id ?: exerciseId)
        }
    }

    // Bitmaps are small (≤512 px) but decoding repeatedly while scrolling is wasteful.
    private val cache = object : LruCache<String, Bitmap>(28 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    suspend fun load(ctx: Context, path: String, sample: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        val key = "$path@$sample"
        cache.get(key)?.asImageBitmap() ?: runCatching {
            ctx.assets.open(path).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
        }.getOrNull()?.also { cache.put(key, it) }?.asImageBitmap()
    }
}

/**
 * Exercise visual used everywhere (library, workout, sheets). [staticProgress] picks a fixed pose
 * (<0.5 start, ≥0.5 peak) for thumbnails; null animates. [thumbnail] decodes at half resolution.
 */
@Composable
fun ExerciseMedia(
    exerciseId: String,
    modifier: Modifier = Modifier,
    staticProgress: Float? = null,
    description: String = "",
    thumbnail: Boolean = false,
) {
    val revision by ExerciseCatalog.revision.collectAsState()
    when (val src = remember(exerciseId, revision) { ExerciseMediaResolver.sourceFor(exerciseId) }) {
        is MediaSource.Procedural -> ExerciseDemo(src.key, modifier, staticProgress = staticProgress, description = description)
        is MediaSource.Still -> StillImage(src.main, modifier, description, thumbnail)
        is MediaSource.StillPair -> PairImage(src, modifier, staticProgress, description, thumbnail)
        is MediaSource.Animated -> ExerciseMediaFallback(src.fallback, exerciseId, modifier, staticProgress, description, thumbnail)
        MediaSource.Placeholder -> Box(modifier.semantics { contentDescription = description }, contentAlignment = androidx.compose.ui.Alignment.Center) {
            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.FitnessCenter, null, tint = app.myoza.phone.ui.theme.rm.textTertiary,
                modifier = Modifier.fillMaxSize(0.35f))
        }
    }
}

@Composable
private fun ExerciseMediaFallback(src: MediaSource, id: String, modifier: Modifier, p: Float?, d: String, thumb: Boolean) = when (src) {
    is MediaSource.Still -> StillImage(src.main, modifier, d, thumb)
    is MediaSource.StillPair -> PairImage(src, modifier, p, d, thumb)
    else -> ExerciseDemo(id, modifier, staticProgress = p, description = d)
}

@Composable
private fun StillImage(path: String, modifier: Modifier, description: String, thumbnail: Boolean) {
    val ctx = LocalContext.current
    var img by remember(path) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(path, thumbnail) { img = ExerciseMediaResolver.load(ctx, path, if (thumbnail) 2 else 1) }
    Box(modifier.semantics { contentDescription = description }) {
        img?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

@Composable
private fun PairImage(src: MediaSource.StillPair, modifier: Modifier, staticProgress: Float?, description: String, thumbnail: Boolean) {
    val ctx = LocalContext.current
    val sample = if (thumbnail) 2 else 1
    var start by remember(src) { mutableStateOf<ImageBitmap?>(null) }
    var peak by remember(src) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(src, sample) {
        start = ExerciseMediaResolver.load(ctx, src.start, sample)
        if (staticProgress == null || staticProgress >= 0.5f) peak = ExerciseMediaResolver.load(ctx, src.peak, sample)
    }
    var showPeak by remember(src) { mutableStateOf(staticProgress != null && staticProgress >= 0.5f) }
    var paused by remember(src) { mutableStateOf(false) }
    if (staticProgress == null) {
        LaunchedEffect(src, paused) {
            while (!paused) { delay(1400); showPeak = !showPeak }
        }
    }
    val tap = if (staticProgress == null) Modifier.clickable(remember { MutableInteractionSource() }, null) { paused = !paused; if (paused) showPeak = !showPeak } else Modifier
    Box(modifier.then(tap).semantics { contentDescription = description }) {
        Crossfade(targetState = showPeak, animationSpec = tween(450), label = "pose") { pk ->
            (if (pk) peak ?: start else start)?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        }
    }
}
