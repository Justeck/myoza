package app.myoza.phone.photos

import android.content.Context
import android.graphics.*
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/** Full-resolution camera + gallery input that hands back local image Uris. */
class PhotoInput(val takePhoto: () -> Unit, val pickPhotos: () -> Unit)

@Composable
fun rememberPhotoInput(maxPick: Int = 4, onImages: (List<Uri>) -> Unit): PhotoInput {
    val ctx = LocalContext.current
    val pending = remember { arrayOfNulls<Uri>(1) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> pending[0]?.takeIf { ok }?.let { onImages(listOf(it)) } }
    val single = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { onImages(listOf(it)) } }
    val multi = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(maxOf(2, maxPick))) { uris -> if (uris.isNotEmpty()) onImages(uris.take(maxPick)) }
    return remember {
        PhotoInput(
            takePhoto = {
                val dir = File(ctx.cacheDir, "captures").apply { mkdirs() }
                val f = File(dir, "${UUID.randomUUID()}.jpg")
                val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
                pending[0] = uri
                camera.launch(uri)
            },
            pickPhotos = { val req = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly); if (maxPick > 1) multi.launch(req) else single.launch(req) },
        )
    }
}

object Images {
    /** Decodes with EXIF rotation applied, downsampled so the long edge is at most [maxEdge], as a mutable software bitmap. */
    fun load(ctx: Context, uri: Uri, maxEdge: Int = 2000): Bitmap {
        val src = ImageDecoder.createSource(ctx.contentResolver, uri)
        return ImageDecoder.decodeBitmap(src) { dec, info, _ ->
            dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            dec.isMutableRequired = true
            val w = info.size.width; val h = info.size.height
            val scale = maxEdge.toFloat() / maxOf(w, h)
            if (scale < 1f) dec.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
        }
    }

    fun loadFile(f: File, maxEdge: Int = 2000): Bitmap? = runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)) { dec, info, _ ->
            dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            dec.isMutableRequired = true
            val s = maxEdge.toFloat() / maxOf(info.size.width, info.size.height)
            if (s < 1f) dec.setTargetSize((info.size.width * s).toInt(), (info.size.height * s).toInt())
        }
    }.getOrNull()

    fun save(bmp: Bitmap, f: File, quality: Int = 90) {
        f.parentFile?.mkdirs()
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, quality, it) }
    }

    /** Compact JPEG for sending to an AI model (long edge [maxEdge]). */
    fun jpegForAi(bmp: Bitmap, maxEdge: Int = 1280, quality: Int = 82): ByteArray {
        val s = maxEdge.toFloat() / maxOf(bmp.width, bmp.height)
        val b = if (s < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt(), (bmp.height * s).toInt(), true) else bmp
        return ByteArrayOutputStream().use { b.compress(Bitmap.CompressFormat.JPEG, quality, it); it.toByteArray() }
    }
}
