package app.myoza.designsystem

import app.myoza.core.designsystem.R
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight

/** Inter (UI text) and Barlow Condensed (numerals, timers, display). Both SIL OFL 1.1. */
object MyozaFonts {
    @OptIn(ExperimentalTextApi::class)
    private fun inter(w: Int) = Font(R.font.inter, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))

    val Inter: FontFamily = FontFamily(inter(400), inter(500), inter(600), inter(700), inter(800))

    val Display: FontFamily = FontFamily(
        Font(R.font.barlow_condensed_medium, FontWeight.Medium),
        Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold),
        Font(R.font.barlow_condensed_bold, FontWeight.Bold),
    )
}
