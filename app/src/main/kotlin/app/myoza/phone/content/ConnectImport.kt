package app.myoza.phone.content

import app.myoza.domain.connect.MyozaBundle
import app.myoza.domain.connect.MyozaConnect
import app.myoza.domain.content.ContentKind
import app.myoza.domain.content.Forks
import app.myoza.domain.content.OriginKind
import app.myoza.domain.content.Payloads
import app.myoza.phone.AppContainer

/**
 * Myoza Connect (scoped structured import/export). A `.myoza` file — exported by Myoza, written by a coach or produced
 * by an AI assistant — brings workouts, exercises, recipes, foods, meals, meal plans and supplements into My library
 * (as imports: never contributed, never official). A programme in the file is only used if the user says so, and only
 * after validation. Nothing here exposes diaries, history or body data.
 */
object ConnectImport {
    data class Result(val imported: Int, val programmeApplied: Boolean?, val programmeError: String?)

    suspend fun apply(c: AppContainer, b: MyozaBundle, useProgramme: Boolean): Result {
        var n = 0
        suspend fun save(kind: ContentKind, title: String, payload: (String) -> String) {
            val id = Forks.newId(kind)
            c.library.save(id, kind, title.ifBlank { kind.name.lowercase() }, payload(id), originKind = OriginKind.IMPORT)
            if (kind == ContentKind.MEDICATION) c.library.setPrivate(id, true)
            n++
        }
        b.workouts.forEach { w -> save(ContentKind.WORKOUT, w.name) { id -> Payloads.encode(w.copy(id = id)) } }
        b.exercises.forEach { e -> save(ContentKind.EXERCISE, e.text.name) { id -> Payloads.encode(Forks.newExercise(id, e.def, e.text)) } }
        b.recipes.forEach { r -> save(ContentKind.RECIPE, r.title) { id -> Payloads.encode(r.copy(id = id, pack = null, perServing = null)) } }
        b.foods.forEach { f -> save(ContentKind.FOOD, f.name) { id -> Payloads.encode(f.copy(id = id)) } }
        b.meals.forEach { m -> save(ContentKind.MEAL, m.title) { id -> Payloads.encode(m.copy(id = id)) } }
        b.mealPlans.forEach { p -> save(ContentKind.MEAL_PLAN, p.title) { id -> Payloads.encode(p.copy(id = id)) } }
        b.supplements.forEach { s -> save(if (s.kind == "MEDICATION") ContentKind.MEDICATION else ContentKind.SUPPLEMENT, s.name) { id -> Payloads.encode(s.copy(id = id, reminders = false)) } }
        if (b.exercises.isNotEmpty()) PersonalContent.reloadExercises(c)
        var applied: Boolean? = null
        var error: String? = null
        b.programme?.let { p ->
            // Always kept in the library; activated only on request.
            save(ContentKind.PROGRAMME, p.name) { id -> Payloads.encode(p.copy(id = id)) }
            if (useProgramme) c.programmes.activate(p, "IMPORT", summary = b.title).onSuccess { applied = true; c.today.publishToday() }.onFailure { applied = false; error = it.message }
        }
        return Result(n, applied, error)
    }

    /** Everything in My library as one bundle (the user's own file; medications included, since it is theirs). */
    suspend fun exportLibrary(c: AppContainer): String {
        val items = c.library.observeAllOnce()
        fun <T> of(kind: ContentKind, decode: (String) -> T) = items.filter { it.kind == kind.name }.mapNotNull { runCatching { decode(it.payload) }.getOrNull() }
        val bundle = MyozaBundle(
            title = "My Myoza library", createdBy = "Myoza",
            programme = c.programmes.current(),
            workouts = of(ContentKind.WORKOUT, Payloads::workout), exercises = of(ContentKind.EXERCISE, Payloads::exercise),
            recipes = of(ContentKind.RECIPE, Payloads::recipe), foods = of(ContentKind.FOOD, Payloads::food),
            meals = of(ContentKind.MEAL, Payloads::meal), mealPlans = of(ContentKind.MEAL_PLAN, Payloads::mealPlan),
            supplements = of(ContentKind.SUPPLEMENT, Payloads::supplement) + of(ContentKind.MEDICATION, Payloads::supplement),
        )
        return MyozaConnect.encode(bundle)
    }

    private suspend fun app.myoza.data.repo.LibraryRepository.observeAllOnce() =
        ContentKind.entries.flatMap { byKind(it) }.filter { it.deletedAt == null }
}
