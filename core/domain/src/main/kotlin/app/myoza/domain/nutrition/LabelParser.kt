package app.myoza.domain.nutrition

/**
 * Reads a nutrition-facts table from OCR text (on-device, no AI). Handles EU-style "per 100 g" tables in the
 * supported languages and US "Nutrition Facts" panels. Returns per-100 g values when the label states them; for
 * per-serving-only labels it returns per-serving values plus the serving size so the caller can convert.
 */
object LabelParser {

    data class Result(val per100: Nutrients, val perServing: Boolean, val servingGrams: Double?, val confidence: Double, val perMl: Boolean)

    private val KEYS: List<Pair<String, Regex>> = listOf(
        N.KCAL to Regex("(brennwert|energiewert|energ[iy]a?|énergie|energie|энергетическая|能量|الطاقة|calories|kcal|valor energ[eé]tico|valeur [ée]nerg[ée]tique)", RegexOption.IGNORE_CASE),
        N.SAT_FAT to Regex("(satur|gesättigt|saturi|saturad|насыщенн|饱和|المشبعة)", RegexOption.IGNORE_CASE),
        N.FAT to Regex("(^|\\b)(fat|total fat|grassi|lipides|matières grasses|fett|grasas|gorduras|lípidos|жиры|脂肪|الدهون)", RegexOption.IGNORE_CASE),
        N.SUGAR to Regex("(sugars?|zuccheri|sucres|zucker|azúcares|açúcares|сахар|糖|السكريات)", RegexOption.IGNORE_CASE),
        N.CARBS to Regex("(carbohydrate|carboidrati|glucides|kohlenhydrate|hidratos de carbono|carbohidratos|углевод|碳水化合物|الكربوهيدرات|total carb)", RegexOption.IGNORE_CASE),
        N.FIBER to Regex("(fib(re|er)|fibre alimentari|ballaststoffe|fibra|клетчатк|пищевые волокна|膳食纤维|الألياف)", RegexOption.IGNORE_CASE),
        N.PROTEIN to Regex("(protein|proteine|protéines|eiweiß|eiweiss|proteínas|белки|белок|蛋白质|البروتين)", RegexOption.IGNORE_CASE),
        N.SALT to Regex("(salt|sale|sel|salz|sal\\b|соль|盐|الملح)", RegexOption.IGNORE_CASE),
        N.SODIUM to Regex("(sodium|sodio|natrium|натрий|钠|الصوديوم)", RegexOption.IGNORE_CASE),
    )
    private val NUM = Regex("(<\\s*)?(\\d{1,4}(?:[.,]\\d{1,2})?)\\s*(kcal|kj|mg|g)?", RegexOption.IGNORE_CASE)

    fun parse(text: String): Result? {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val values = HashMap<String, Double>()
        var hits = 0
        val lower = text.lowercase()
        val perMl = Regex("100\\s*ml").containsMatchIn(lower) && !Regex("100\\s*g").containsMatchIn(lower)
        val per100 = Regex("(per|pro|par|por|per|на|每|لكل)\\s*100\\s*(g|ml)|100\\s*(g|ml)").containsMatchIn(lower)
        for ((i, line) in lines.withIndex()) {
            for ((key, rx) in KEYS) {
                if (key in values || !rx.containsMatchIn(line)) continue
                if (key == N.FAT && KEYS.first { it.first == N.SAT_FAT }.second.containsMatchIn(line)) continue
                if (key == N.CARBS && KEYS.first { it.first == N.SUGAR }.second.containsMatchIn(line) && !line.contains("carb", true)) continue
                // number on the same line (after the label), otherwise on the next line (tables split by OCR)
                val after = line.substring(rx.find(line)!!.range.last + 1)
                val ahead = if (key == N.KCAL) 2 else 1   // "Brennwert / 1650 kJ / 394 kcal" spans three lines
                val candidates = NUM.findAll(after).toList() + (1..ahead).flatMap { k -> lines.getOrNull(i + k)?.let { NUM.findAll(it).toList() } ?: emptyList() }
                val v = pick(key, candidates) ?: continue
                values[key] = v; hits++
            }
        }
        if (hits < 3 || N.KCAL !in values && listOf(N.PROTEIN, N.CARBS, N.FAT).any { it !in values }) return null
        if (N.SODIUM in values && N.SALT !in values) {
            // sodium printed in mg on US labels; in g on some EU ones
            val s = values[N.SODIUM]!!
            values[N.SODIUM] = if (s < 10) s * 1000 else s
        }
        val servingLine = lines.firstOrNull { Regex("(serving size|porzione|portion|porción|порция|每份)", RegexOption.IGNORE_CASE).containsMatchIn(it) }
        val servingG = servingLine?.let { Regex("(\\d{1,4}(?:[.,]\\d)?)\\s*(g|ml)\\b", RegexOption.IGNORE_CASE).find(it)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull() }
        val n = Nutrients(values).completed()
        val consistency = n.kcal?.let { k ->
            val calc = 4 * (n.protein ?: 0.0) + 4 * (n.carbs ?: 0.0) + 9 * (n.fat ?: 0.0)
            if (calc <= 0) 0.5 else 1 - kotlin.math.min(1.0, kotlin.math.abs(calc - k) / kotlin.math.max(k, 1.0))
        } ?: 0.5
        return Result(n, perServing = !per100 && servingG != null, servingGrams = servingG, confidence = (hits / 7.0).coerceAtMost(1.0) * 0.5 + consistency * 0.5, perMl = perMl)
    }

    private fun pick(key: String, found: List<MatchResult>): Double? {
        if (found.isEmpty()) return null
        if (key == N.KCAL) {
            // prefer the number tagged kcal; else when "kJ / kcal" pairs appear, the smaller one
            found.firstOrNull { it.groupValues[3].equals("kcal", true) }?.let { return num(it) }
            val nums = found.mapNotNull { m -> num(m).takeIf { !m.groupValues[3].equals("kj", true) } }
            return nums.firstOrNull()
        }
        val m = found.firstOrNull { !it.groupValues[3].equals("kj", true) && !it.groupValues[3].equals("kcal", true) } ?: return null
        val v = num(m)
        return if (m.groupValues[1].isNotBlank()) v / 2 else v   // "<0.5 g" → 0.25
    }

    private fun num(m: MatchResult) = m.groupValues[2].replace(',', '.').toDouble()
}
