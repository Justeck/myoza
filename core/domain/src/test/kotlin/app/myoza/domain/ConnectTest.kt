package app.myoza.domain

import app.myoza.domain.connect.ParsedImport
import app.myoza.domain.connect.MyozaBundle
import app.myoza.domain.connect.MyozaConnect
import app.myoza.domain.model.Constraint
import app.myoza.domain.model.ConstraintKind
import app.myoza.domain.programme.BuiltInProgrammes
import app.myoza.domain.programme.ProgrammeGenerator
import app.myoza.domain.programme.ProgrammeValidator
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ConnectTest {
    private val bundleJson = MyozaConnect.encode(MyozaBundle(title = "T", programme = BuiltInProgrammes.upperLowerAesthetic))

    @Test fun parsesFencedJsonInsideChatReply() {
        val reply = "Sure! Here is your plan:\n```json\n$bundleJson\n```\nEnjoy."
        val r = MyozaConnect.parse(reply)
        assertThat(r).isInstanceOf(ParsedImport.Bundle::class.java)
        assertThat((r as ParsedImport.Bundle).bundle.programme!!.workouts).hasSize(2)
        assertThat(r.validation!!.ok).isTrue()
    }

    @Test fun parsesBareJsonWithProse() {
        val r = MyozaConnect.parse("Here you go $bundleJson thanks") as ParsedImport.Bundle
        assertThat(r.bundle.title).isEqualTo("T")
    }

    @Test fun parsesBareProgramme() {
        val json = MyozaPrettyJson.encodeToString(app.myoza.domain.model.ProgrammeDefinition.serializer(), BuiltInProgrammes.fullBodyBeginner)
        val r = MyozaConnect.parse(json) as ParsedImport.Bundle
        assertThat(r.bundle.programme!!.id).isEqualTo("full_body_3")
    }

    @Test fun strictUserConstraintsAreEnforcedOnImport() {
        val r = MyozaConnect.parse(bundleJson, listOf(Constraint(ConstraintKind.REST_DAY, "1", strict = true))) as ParsedImport.Bundle
        assertThat(r.validation!!.ok).isFalse()
    }

    @Test fun rejectsGarbage() {
        assertThat(MyozaConnect.parse("no json here")).isInstanceOf(ParsedImport.Failure::class.java)
    }

    @Test fun generatorProducesValidProgrammesForCommonSchedules() {
        listOf(listOf(1, 3, 5), listOf(1, 2, 4, 5), listOf(1, 4), listOf(1, 2, 3, 4, 5, 6)).forEach { days ->
            listOf(45, 60, 90).forEach { minutes ->
                val p = ProgrammeGenerator.generate(ProgrammeGenerator.Input(days, minutes))
                val v = ProgrammeValidator.validate(p)
                assertThat(v.errors).isEmpty()
                assertThat(p.schedule.keys).containsExactlyElementsIn(days.take(6))
            }
        }
    }

    @Test fun bundleCarriesPersonalNutritionContentAndBareRecipesParse() {
        val recipe = app.myoza.domain.nutrition.Recipe("r1", "Overnight oats", servings = 1.0,
            ingredients = listOf(app.myoza.domain.nutrition.Ingredient(null, "Oats: 60 g", 60.0, "g")))
        val bundle = MyozaBundle(title = "Food", recipes = listOf(recipe),
            supplements = listOf(app.myoza.domain.nutrition.Supplement("s1", "Creatine", dose = 5.0, doseUnit = "g")))
        val back = (MyozaConnect.parse(MyozaConnect.encode(bundle)) as ParsedImport.Bundle).bundle
        assertThat(back.recipes.single().title).isEqualTo("Overnight oats")
        assertThat(back.supplements.single().dose).isEqualTo(5.0)
        assertThat(back.contentCount).isEqualTo(2)
        // A chat reply with just a recipe object inside a code fence.
        val reply = "Here you go:\n```json\n{\"title\": \"Protein pancakes\", \"servings\": 2, \"ingredients\": [{\"text\": \"Egg: 2\"}]}\n```"
        val parsed = MyozaConnect.parse(reply) as ParsedImport.Bundle
        assertThat(parsed.bundle.recipes.single().servings).isEqualTo(2.0)
    }
}
