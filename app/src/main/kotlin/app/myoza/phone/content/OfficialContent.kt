package app.myoza.phone.content

import app.myoza.domain.compat.decodeLenient
import android.content.Context
import androidx.work.*
import app.myoza.domain.MyozaJson
import app.myoza.domain.content.CustomExercise
import app.myoza.domain.nutrition.Food
import app.myoza.domain.nutrition.Recipe
import app.myoza.phone.AppContainer
import app.myoza.phone.BuildConfig
import app.myoza.phone.MyozaApp
import app.myoza.phone.account.MyozaApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Official content releases published from the owner console (approved contributions and Myoza additions), delivered
 * separately from app updates. Each published release is an incremental, sha256-verified package; rolled-back releases
 * disappear from the index and are removed here. Official items have their own ids ("official:…"), so personal
 * versions ("Make it mine") are never overwritten.
 */
class OfficialContent(private val c: AppContainer) {
    @Serializable data class Entry(val version: Int, val sha256: String, val minAppVersion: Int = 1)
    @Serializable data class Index(val releases: List<Entry> = emptyList())
    @Serializable data class Item(val kind: String, val id: String, val title: String, val payload: JsonElement)
    @Serializable data class Package(val format: String, val version: Int, val createdAt: Long = 0, val items: List<Item> = emptyList())

    private val dir get() = File(c.appContext.filesDir, "official").apply { mkdirs() }
    private val http = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()

    @Volatile var exercises: List<CustomExercise> = emptyList(); private set
    @Volatile var recipes: List<Recipe> = emptyList(); private set
    @Volatile var foods: List<Food> = emptyList(); private set

    /** Brings local releases in line with the published index. Returns the number of releases added or removed. */
    suspend fun sync(): Int = withContext(Dispatchers.IO) {
        val index = runCatching {
            http.newCall(Request.Builder().url(MyozaApi.BASE + "/v1/content/index").build()).execute().use { r ->
                if (!r.isSuccessful) return@withContext 0
                MyozaJson.decodeLenient(Index.serializer(), r.body.string())
            }
        }.getOrElse { return@withContext 0 }
        val wanted = index.releases.filter { it.minAppVersion <= BuildConfig.VERSION_CODE }.associateBy { it.version }
        var changed = 0
        // Remove releases that were rolled back (or never matched this app version).
        dir.listFiles()?.forEach { f -> val v = f.nameWithoutExtension.toIntOrNull(); if (v != null && v !in wanted) { f.delete(); changed++ } }
        for ((v, e) in wanted) {
            val f = File(dir, "$v.json")
            if (f.exists()) continue
            val body = runCatching {
                http.newCall(Request.Builder().url(MyozaApi.BASE + "/v1/content/releases/$v").build()).execute().use { r -> if (r.isSuccessful) r.body.string() else null }
            }.getOrNull() ?: continue
            if (sha256(body) != e.sha256) continue  // corrupted or tampered: skip, retry next time
            val pkg = runCatching { MyozaJson.decodeLenient(Package.serializer(), body) }.getOrNull() ?: continue
            if (pkg.format != "myoza-content" || pkg.version != v) continue
            File(dir, "$v.json.tmp").apply { writeText(body); renameTo(f) }
            changed++
        }
        if (changed > 0) load()
        changed
    }

    /** Loads all installed releases into the runtime catalogues (later releases win for the same id). */
    suspend fun load() = withContext(Dispatchers.IO) {
        val items = (dir.listFiles() ?: emptyArray()).filter { it.extension == "json" }.sortedBy { it.nameWithoutExtension.toIntOrNull() ?: 0 }
            .flatMap { f -> runCatching { MyozaJson.decodeLenient(Package.serializer(), f.readText()).items }.getOrDefault(emptyList()) }
            .associateBy { it.id }.values
        fun <T> decode(kind: String, ser: kotlinx.serialization.KSerializer<T>, fix: (T, String) -> T) =
            items.filter { it.kind == kind }.mapNotNull { i -> runCatching { fix(MyozaJson.decodeFromJsonElement(ser, i.payload), i.id) }.getOrNull() }
        exercises = decode("EXERCISE", CustomExercise.serializer()) { e, id -> e.copy(def = e.def.copy(id = id, custom = false)) }
        recipes = decode("RECIPE", Recipe.serializer()) { r, id -> r.copy(id = id, pack = "official") }
        foods = decode("FOOD", Food.serializer()) { f, id -> f.copy(id = id) }
        c.recipePacks.official = recipes
        c.recipePacks.reload()
        PersonalContent.reloadExercises(c)
    }

    private fun sha256(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    companion object {
        fun schedule(ctx: Context) = WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("official-content", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<Worker>(1, TimeUnit.DAYS).setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
    }

    class Worker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
        override suspend fun doWork(): Result { runCatching { (applicationContext as MyozaApp).container.official.sync() }; return Result.success() }
    }
}
