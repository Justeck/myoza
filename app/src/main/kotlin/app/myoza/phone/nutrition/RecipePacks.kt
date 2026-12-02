package app.myoza.phone.nutrition

import app.myoza.domain.compat.decodeLenient
import android.content.Context
import app.myoza.domain.MyozaJson
import app.myoza.domain.nutrition.Recipe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Recipe packs: no recipes are bundled with the app. Users download the regions they want (or the world pack);
 * downloaded packs work fully offline. Photos are shown online and saved locally the first time a recipe is opened
 * (or all at once with "download photos").
 */
class RecipePacks(private val ctx: Context) {
    companion object {
        const val BASE = "https://content.myoza.app/packs/"
    }

    @Serializable
    data class PackInfo(
        val id: String, val title: String, val titles: Map<String, String> = emptyMap(), val description: String = "",
        val recipes: Int, val sizeKb: Int, val imagesKb: Int = 0, val version: Int, val credits: List<String> = emptyList(),
    ) { fun title(lang: String) = titles[lang] ?: title }

    @Serializable
    data class Index(val version: Int, val packs: List<PackInfo>)

    @Serializable
    data class Pack(val id: String, val version: Int, val credits: List<String> = emptyList(), val recipes: List<Recipe>)

    private val http = OkHttpClient.Builder().callTimeout(120, TimeUnit.SECONDS).build()
    private val dir get() = File(ctx.filesDir, "packs").apply { mkdirs() }
    private val _recipes = MutableStateFlow<List<Recipe>>(emptyList())
    /** All recipes from installed packs (loaded lazily, refreshed after downloads/removals). */
    val recipes: StateFlow<List<Recipe>> = _recipes
    @Volatile private var loaded = false
    /** Recipes from official content releases (console-approved); shown alongside pack recipes. */
    @Volatile var official: List<Recipe> = emptyList()

    fun installed(): List<String> = dir.listFiles()?.filter { File(it, "pack.json").exists() }?.map { it.name } ?: emptyList()

    suspend fun ensureLoaded() { if (!loaded) reload() }

    suspend fun reload() = withContext(Dispatchers.IO) {
        _recipes.value = installed().flatMap { id ->
            runCatching { MyozaJson.decodeLenient(Pack.serializer(), File(dir, "$id/pack.json").readText()).recipes }.getOrDefault(emptyList())
        }.plus(official).distinctBy { it.id }
        loaded = true
    }

    suspend fun index(): Index? = withContext(Dispatchers.IO) {
        runCatching {
            http.newCall(Request.Builder().url(BASE + "index.json").build()).execute().use { r ->
                if (!r.isSuccessful) null else MyozaJson.decodeLenient(Index.serializer(), r.body.string()).also { File(dir, "index.json").writeText(MyozaJson.encodeToString(Index.serializer(), it)) }
            }
        }.getOrNull() ?: runCatching { MyozaJson.decodeLenient(Index.serializer(), File(dir, "index.json").readText()) }.getOrNull()
    }

    suspend fun download(id: String): Boolean = withContext(Dispatchers.IO) {
        val ok = runCatching {
            http.newCall(Request.Builder().url("$BASE$id/pack.json").build()).execute().use { r ->
                if (!r.isSuccessful) return@use false
                val text = r.body.string()
                MyozaJson.decodeLenient(Pack.serializer(), text)   // validate before replacing
                File(dir, id).mkdirs()
                File(dir, "$id/pack.json.tmp").writeText(text)
                File(dir, "$id/pack.json.tmp").renameTo(File(dir, "$id/pack.json").also { it.delete() })
            }
        }.getOrDefault(false)
        if (ok) reload()
        ok
    }

    suspend fun remove(id: String) = withContext(Dispatchers.IO) { File(dir, id).deleteRecursively(); reload() }

    /** Local photo if already saved, otherwise the online URL (the caller caches it on open). */
    fun photo(recipe: Recipe): Any? {
        val ref = recipe.imageRef ?: return null
        val local = File(dir, "${recipe.pack}/img/${recipe.id}.webp")
        return if (local.exists()) local else BASE + ref
    }

    suspend fun cachePhoto(recipe: Recipe): File? = withContext(Dispatchers.IO) {
        val ref = recipe.imageRef ?: return@withContext null
        val local = File(dir, "${recipe.pack}/img/${recipe.id}.webp")
        if (local.exists()) return@withContext local
        runCatching {
            http.newCall(Request.Builder().url(BASE + ref).build()).execute().use { r ->
                if (!r.isSuccessful) return@use null
                local.parentFile?.mkdirs()
                local.writeBytes(r.body.bytes()); local
            }
        }.getOrNull()
    }

    suspend fun downloadPhotos(id: String, progress: (Int, Int) -> Unit) {
        val list = recipes.value.filter { it.pack == id }
        list.forEachIndexed { i, r -> cachePhoto(r); progress(i + 1, list.size) }
    }

    fun byId(id: String) = recipes.value.firstOrNull { it.id == id }
}
