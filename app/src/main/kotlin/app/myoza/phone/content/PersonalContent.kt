package app.myoza.phone.content

import app.myoza.domain.content.ContentKind
import app.myoza.domain.content.Payloads
import app.myoza.domain.model.ExerciseCatalog
import app.myoza.phone.AppContainer

/** Loads the user's personal content into the runtime catalogues (custom exercises appear in search and workouts). */
object PersonalContent {
    suspend fun reloadExercises(c: AppContainer) {
        val items = c.library.byKind(ContentKind.EXERCISE).mapNotNull { runCatching { Payloads.exercise(it.payload) }.getOrNull() }
        ExerciseCatalog.installCustom(items.map { it.def })
        c.texts.custom = items.associate { it.def.id to it.text }
    }
}
