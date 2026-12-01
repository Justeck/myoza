package app.myoza.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Brand palette shared by the phone and watch apps. Each theme is a full set of semantic tokens;
 * Material colour schemes are derived from it in each app module.
 */
@Immutable
data class MyozaPalette(
    val id: String,
    val isDark: Boolean,
    /** True AMOLED black where it matters (backgrounds, discreet mode). */
    val background: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val surfaceHigh: Color,
    val outline: Color,
    val outlineStrong: Color,
    val accent: Color,
    val accentBright: Color,
    val accentDim: Color,
    val onAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val info: Color,
    /** Figure and machine colours used by the exercise demonstrations. */
    val figure: Color,
    val figureMuted: Color,
    val machine: Color,
    val machineDetail: Color,
) {
    /** Five difficulty colours, 1 (very easy) … 5 (max). */
    val difficulty: List<Color> get() = listOf(info, success, accent, warning, danger)
}

object MyozaThemes {
    val Ember = MyozaPalette(
        id = "ember", isDark = true,
        background = Color(0xFF000000), surface = Color(0xFF0D0D0F), surfaceRaised = Color(0xFF151518), surfaceHigh = Color(0xFF1E1E22),
        outline = Color(0xFF26262B), outlineStrong = Color(0xFF3A3A41),
        accent = Color(0xFFFF6B1F), accentBright = Color(0xFFFF8F4D), accentDim = Color(0xFF3A1A08), onAccent = Color(0xFF120600),
        textPrimary = Color(0xFFFFFFFF), textSecondary = Color(0xFFB4B4BC), textTertiary = Color(0xFF74747E),
        success = Color(0xFF3DDC97), warning = Color(0xFFFFC14D), danger = Color(0xFFFF5A5F), info = Color(0xFF5AB4FF),
        figure = Color(0xFFF2F2F5), figureMuted = Color(0xFF8A8A94), machine = Color(0xFF3A3A42), machineDetail = Color(0xFF5C5C66),
    )
    val Graphite = MyozaPalette(
        id = "graphite", isDark = true,
        background = Color(0xFF0B0C0E), surface = Color(0xFF131518), surfaceRaised = Color(0xFF1A1D21), surfaceHigh = Color(0xFF23272C),
        outline = Color(0xFF2B3036), outlineStrong = Color(0xFF3C434B),
        accent = Color(0xFF36D6C8), accentBright = Color(0xFF6DE8DD), accentDim = Color(0xFF0B2E2B), onAccent = Color(0xFF00201D),
        textPrimary = Color(0xFFF4F6F8), textSecondary = Color(0xFFAAB2BB), textTertiary = Color(0xFF6E7781),
        success = Color(0xFF4ADE80), warning = Color(0xFFFBBF24), danger = Color(0xFFF87171), info = Color(0xFF60A5FA),
        figure = Color(0xFFEEF2F5), figureMuted = Color(0xFF8792A0), machine = Color(0xFF353C44), machineDetail = Color(0xFF56606B),
    )
    val Volt = MyozaPalette(
        id = "volt", isDark = true,
        background = Color(0xFF000000), surface = Color(0xFF0C0D0A), surfaceRaised = Color(0xFF141611), surfaceHigh = Color(0xFF1C1F17),
        outline = Color(0xFF262A1F), outlineStrong = Color(0xFF3A402F),
        accent = Color(0xFFC8FF3D), accentBright = Color(0xFFDDFF85), accentDim = Color(0xFF2A3510), onAccent = Color(0xFF141A00),
        textPrimary = Color(0xFFFFFFFF), textSecondary = Color(0xFFB9BDB0), textTertiary = Color(0xFF777C6C),
        success = Color(0xFF3DDC97), warning = Color(0xFFFFC14D), danger = Color(0xFFFF5A5F), info = Color(0xFF5AB4FF),
        figure = Color(0xFFF4F7EE), figureMuted = Color(0xFF8B9080), machine = Color(0xFF363B2D), machineDetail = Color(0xFF575D4A),
    )
    val Crimson = MyozaPalette(
        id = "crimson", isDark = true,
        background = Color(0xFF000000), surface = Color(0xFF0F0B0C), surfaceRaised = Color(0xFF181213), surfaceHigh = Color(0xFF21191A),
        outline = Color(0xFF2E2426), outlineStrong = Color(0xFF453538),
        accent = Color(0xFFFF3B5C), accentBright = Color(0xFFFF7088), accentDim = Color(0xFF3A0D16), onAccent = Color(0xFF1A0006),
        textPrimary = Color(0xFFFFFFFF), textSecondary = Color(0xFFBFB2B4), textTertiary = Color(0xFF7D7073),
        success = Color(0xFF3DDC97), warning = Color(0xFFFFC14D), danger = Color(0xFFFF7A45), info = Color(0xFF5AB4FF),
        figure = Color(0xFFF7F0F1), figureMuted = Color(0xFF948588), machine = Color(0xFF3E3335), machineDetail = Color(0xFF615154),
    )
    val Glacier = MyozaPalette(
        id = "glacier", isDark = false,
        background = Color(0xFFF6F7F9), surface = Color(0xFFFFFFFF), surfaceRaised = Color(0xFFFFFFFF), surfaceHigh = Color(0xFFEEF1F5),
        outline = Color(0xFFE1E5EB), outlineStrong = Color(0xFFC9D0D9),
        accent = Color(0xFF2F6BFF), accentBright = Color(0xFF5A8BFF), accentDim = Color(0xFFDDE7FF), onAccent = Color(0xFFFFFFFF),
        textPrimary = Color(0xFF0D1117), textSecondary = Color(0xFF4A5462), textTertiary = Color(0xFF8792A2),
        success = Color(0xFF12A36B), warning = Color(0xFFD48A00), danger = Color(0xFFE5484D), info = Color(0xFF0B8CE9),
        figure = Color(0xFF1B2330), figureMuted = Color(0xFF8C97A7), machine = Color(0xFFCBD3DE), machineDetail = Color(0xFF9AA6B6),
    )
    val Sandstone = MyozaPalette(
        id = "sandstone", isDark = false,
        background = Color(0xFFF7F3EE), surface = Color(0xFFFFFCF8), surfaceRaised = Color(0xFFFFFFFF), surfaceHigh = Color(0xFFEFE8DF),
        outline = Color(0xFFE4DACD), outlineStrong = Color(0xFFCFC1B0),
        accent = Color(0xFFE2571B), accentBright = Color(0xFFF07A45), accentDim = Color(0xFFFBE1D3), onAccent = Color(0xFFFFFFFF),
        textPrimary = Color(0xFF1C1612), textSecondary = Color(0xFF5B4F45), textTertiary = Color(0xFF97897B),
        success = Color(0xFF1E9E63), warning = Color(0xFFC98A0A), danger = Color(0xFFD9443B), info = Color(0xFF2B7BD6),
        figure = Color(0xFF2A211B), figureMuted = Color(0xFF9C8E80), machine = Color(0xFFD9CDBF), machineDetail = Color(0xFFAE9F8E),
    )

    val all = listOf(Ember, Graphite, Volt, Crimson, Glacier, Sandstone)
    fun byId(id: String?) = all.firstOrNull { it.id == id } ?: Ember
}

val LocalMyozaPalette = staticCompositionLocalOf { MyozaThemes.Ember }
