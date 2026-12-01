package app.myoza.phone.photos

import android.net.Uri
import android.util.Log
import app.myoza.data.db.ProgressPhotoEntity
import app.myoza.phone.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Progress photos stay on the device; the optional aligned copy is written next to the original. */
object ProgressPhotos {
    fun original(c: AppContainer, p: ProgressPhotoEntity) = File(c.appContext.filesDir, p.path)
    fun aligned(c: AppContainer, p: ProgressPhotoEntity) = File(c.appContext.filesDir, p.path.removeSuffix(".jpg") + "_aligned.jpg")

    /** Saves a new photo and, if photo analysis is on, its aligned cut-out. */
    suspend fun add(c: AppContainer, uri: Uri, pose: String = "front"): ProgressPhotoEntity = withContext(Dispatchers.IO) {
        val bmp = Images.load(c.appContext, uri, 2000)
        val id = UUID.randomUUID().toString()
        val p = ProgressPhotoEntity(id, System.currentTimeMillis(), "photos/$id.jpg", pose)
        Images.save(bmp, original(c, p), 90)
        c.body.savePhoto(p)
        if (c.settings.current().photoAnalysis) runCatching { PhotoAligner.ensureModel(c.appContext); align(c, p, bmp) }.onFailure { Log.w("MyozaPhotos", "Align failed: ${it.message}") }
        p
    }

    suspend fun align(c: AppContainer, p: ProgressPhotoEntity, source: android.graphics.Bitmap? = null): Boolean {
        val src = source ?: withContext(Dispatchers.IO) { Images.loadFile(original(c, p), 2000) } ?: return false
        val r = PhotoAligner.align(src)
        withContext(Dispatchers.IO) { Images.save(r.bitmap, aligned(c, p), 90) }
        return true
    }

    /** Aligns every photo that has no aligned copy yet. Returns how many succeeded. */
    suspend fun alignMissing(c: AppContainer, photos: List<ProgressPhotoEntity>): Int {
        val todo = photos.filter { !aligned(c, it).exists() }
        if (todo.isEmpty() || !PhotoAligner.ensureModel(c.appContext)) return 0
        return todo.count { p -> runCatching { align(c, p) }.onFailure { Log.w("MyozaPhotos", "Align failed: ${it.message}") }.getOrDefault(false) }
    }
}
