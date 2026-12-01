package app.myoza.domain

import app.myoza.domain.nutrition.LabelParser
import app.myoza.domain.nutrition.N
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class LabelParserTest {

    @Test fun italianEuTable() {
        val ocr = """
            Dichiarazione nutrizionale
            Valori medi per 100 g
            Energia 1515 kJ / 357 kcal
            Grassi 1,5 g
            di cui acidi grassi saturi 0,3 g
            Carboidrati 71 g
            di cui zuccheri 3,5 g
            Fibre 3 g
            Proteine 13 g
            Sale 0,01 g
        """.trimIndent()
        val r = LabelParser.parse(ocr)!!
        assertThat(r.per100.kcal).isEqualTo(357.0)
        assertThat(r.per100.fat).isEqualTo(1.5)
        assertThat(r.per100[N.SAT_FAT]).isEqualTo(0.3)
        assertThat(r.per100.carbs).isEqualTo(71.0)
        assertThat(r.per100[N.SUGAR]).isEqualTo(3.5)
        assertThat(r.per100.protein).isEqualTo(13.0)
        assertThat(r.per100[N.SALT]).isEqualTo(0.01)
        assertThat(r.perServing).isFalse()
        assertThat(r.confidence).isGreaterThan(0.8)
    }

    @Test fun splitLinesAndGermanLessThan() {
        val ocr = "Nährwerte pro 100 g\nBrennwert\n1650 kJ\n394 kcal\nFett\n9,8 g\ndavon gesättigte Fettsäuren\n<0,1 g\nKohlenhydrate\n62 g\ndavon Zucker\n20 g\nEiweiß\n11 g\nSalz\n0,8 g"
        val r = LabelParser.parse(ocr)!!
        assertThat(r.per100.kcal).isEqualTo(394.0)
        assertThat(r.per100[N.SAT_FAT]).isEqualTo(0.05)
        assertThat(r.per100.protein).isEqualTo(11.0)
    }

    @Test fun usPanelPerServing() {
        val ocr = "Nutrition Facts\nServing size 2/3 cup (55g)\nCalories 230\nTotal Fat 8g\nSaturated Fat 1g\nSodium 160mg\nTotal Carbohydrate 37g\nDietary Fiber 4g\nTotal Sugars 12g\nProtein 3g"
        val r = LabelParser.parse(ocr)!!
        assertThat(r.perServing).isTrue()
        assertThat(r.servingGrams).isEqualTo(55.0)
        assertThat(r.per100.kcal).isEqualTo(230.0)
        assertThat(r.per100[N.SODIUM]).isEqualTo(160.0)
    }

    @Test fun garbageReturnsNull() {
        assertThat(LabelParser.parse("Ingredients: wheat flour, water, salt. Store in a cool dry place.")).isNull()
    }
}
