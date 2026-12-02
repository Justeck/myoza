package app.myoza.phone.nutrition

import app.myoza.domain.compat.decodeLenient
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import app.myoza.domain.MyozaJson
import app.myoza.domain.nutrition.DataQuality
import app.myoza.domain.nutrition.Food
import app.myoza.domain.nutrition.FoodSource
import app.myoza.domain.nutrition.Nutrients
import app.myoza.domain.nutrition.Serving
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.Serializable
import java.io.File
import java.text.Normalizer

/**
 * Bundled generic-food database (USDA FoodData Central + UK CoFID; built by scripts/build_foods.py). The compressed
 * asset is copied once per app version to private storage and opened read-only. Builds without the dataset simply
 * have no generic foods (barcode, personal foods and recipes still work).
 */
class FoodDatabase(private val ctx: Context) {
    @Volatile private var db: SQLiteDatabase? = null
    @Volatile var available = false; private set

    @Synchronized
    fun open(): SQLiteDatabase? {
        db?.let { return it }
        val target = File(ctx.noBackupFilesDir, "foods.db")
        val stamp = File(ctx.noBackupFilesDir, "foods.db.version")
        val version = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode.toString() + ":" + ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime }.getOrDefault("0")
        if (!target.exists() || stamp.takeIf { it.exists() }?.readText() != version) {
            val ok = runCatching {
                ctx.assets.open("foods/foods.db").use { inp -> File(target.path + ".tmp").outputStream().use { inp.copyTo(it, 1 shl 16) } }
                File(target.path + ".tmp").renameTo(target.also { it.delete() })
            }.getOrDefault(false)
            if (!ok) { available = false; return null }
            stamp.writeText(version)
        }
        return runCatching { SQLiteDatabase.openDatabase(target.path, null, SQLiteDatabase.OPEN_READONLY) }.getOrNull()
            ?.also { db = it; available = true }
    }

    @Serializable private data class S(val label: String, val grams: Double)

    private fun row(c: android.database.Cursor, lang: String): Food {
        val id = c.getString(0)
        val n = MyozaJson.decodeLenient(MapSerializer(String.serializer(), Double.serializer()), c.getString(6))
        val servings = runCatching { MyozaJson.decodeLenient(ListSerializer(S.serializer()), c.getString(7) ?: "[]") }.getOrDefault(emptyList())
        val local = c.getString(11)
        val en = c.getString(12)
        return Food(
            id = id, name = local ?: en ?: c.getString(1), names = buildMap { local?.let { put(lang, it) }; en?.let { put("en", it) } },
            group = c.getString(2), per100 = Nutrients(n), servings = servings.map { Serving(it.label, it.grams) },
            densityGPerMl = if (c.isNull(8)) null else c.getDouble(8),
            state = c.getString(5) ?: "AS_SOLD",
            source = when (c.getString(3)) { "COFID" -> FoodSource.COFID; "CIQUAL" -> FoodSource.CIQUAL; else -> FoodSource.USDA },
            sourceRef = c.getString(1),
            quality = if (c.getString(4) == "ANALYSED") DataQuality.ANALYSED else DataQuality.LABEL,
        )
    }

    private val SELECT = """SELECT f.id, f.name, f.grp, f.src, f.quality, f.state, f.n, f.servings, f.density, f.kcal, f.rank,
        (SELECT name FROM food_name WHERE food_id = f.id AND lang = ? LIMIT 1),
        (SELECT name FROM food_name WHERE food_id = f.id AND lang = 'en' LIMIT 1) FROM food f"""

    fun get(id: String, lang: String): Food? {
        val d = open() ?: return null
        return d.rawQuery("$SELECT WHERE f.id = ?", arrayOf(lang, id)).use { c -> if (c.moveToFirst()) row(c, lang) else null }
    }

    /**
     * Word search over localised + English + source names (accent-insensitive). Every query word must match the
     * start of a word in some name; results prefer exact/prefix name matches and simple, analysed foods.
     */
    fun search(query: String, lang: String, limit: Int = 40): List<Food> {
        val d = open() ?: return emptyList()
        val words = fold(query).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 2 }.take(5)
        if (words.isEmpty()) return emptyList()
        val clauses = words.joinToString(" AND ") { "(n.fold LIKE ? OR n.fold LIKE ?)" }
        val args = mutableListOf<String>()
        words.forEach { w -> args += "$w%"; args += "% $w%" }
        // Match quality: exact name > name whose first word is the query ("egg, whole" / "eggs, …") > prefix > elsewhere;
        // the user's language ranks before English/source names; then the build-time rank (simple, analysed foods first).
        val q = words.joinToString(" ")
        val sql = """SELECT n.food_id,
              MIN(CASE WHEN n.fold = ? OR n.fold = ? THEN 0
                       WHEN n.fold LIKE ? OR n.fold LIKE ? THEN 1
                       WHEN n.fold LIKE ? THEN 2
                       WHEN n.fold LIKE ? THEN 3 ELSE 4 END) * 2 + MIN(CASE WHEN n.lang = ? THEN 0 ELSE 1 END) AS m,
              MIN(f.rank) AS r
            FROM food_name n JOIN food f ON f.id = n.food_id
            WHERE n.lang IN (?, 'en', 'src') AND $clauses GROUP BY n.food_id ORDER BY m, r LIMIT ?"""
        val head = listOf(q, "${q}s", "$q,%", "${q}s,%", "$q %", "$q%", lang, lang)
        val ids = d.rawQuery(sql, (head + args + listOf((limit * 2).toString())).toTypedArray()).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0)) }
        }
        // Same food listed by several tables (SR Legacy, FNDDS, CoFID): keep the best-ranked one per display name.
        return ids.mapNotNull { get(it, lang) }.distinctBy { fold(it.displayName(lang)).replace(Regex("\\s+"), " ").trim() }.take(limit)
    }

    companion object {
        private val MARKS = Regex("\\p{M}+")
        fun fold(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(MARKS, "").replace(',', ' ')
    }
}
