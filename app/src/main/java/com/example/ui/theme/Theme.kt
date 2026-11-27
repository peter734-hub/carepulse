package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.model.CareTab

@Immutable
data class TabPalette(
    val background: Color,
    val card: Color,
    val softContainer: Color,
    val accent: Color,
    val onAccent: Color
)

fun paletteForTab(tab: CareTab): TabPalette = when (tab) {
    CareTab.SCHEDULE -> TabPalette(
        background = ScheduleBg,
        card = ScheduleCard,
        softContainer = ScheduleSoftAccent,
        accent = ScheduleAccent,
        onAccent = ScheduleOnAccent
    )
    CareTab.HISTORY -> TabPalette(
        background = HistoryBg,
        card = HistoryCard,
        softContainer = HistorySoftAccent,
        accent = HistoryAccent,
        onAccent = HistoryOnAccent
    )
    CareTab.DOCTOR_NOTES -> TabPalette(
        background = NotesBg,
        card = NotesCard,
        softContainer = NotesSoftAccent,
        accent = NotesAccent,
        onAccent = NotesOnAccent
    )
    CareTab.SOS -> TabPalette(
        background = SosBg,
        card = SosCard,
        softContainer = SosSoftAccent,
        accent = SosAccent,
        onAccent = SosOnAccent
    )
    CareTab.REPORTS -> TabPalette(
        background = ReportsBg,
        card = ReportsCard,
        softContainer = ReportsSoftAccent,
        accent = ReportsAccent,
        onAccent = ReportsOnAccent
    )
    CareTab.WOMENS_CARE -> TabPalette(
        background = WomensBg,
        card = WomensCard,
        softContainer = WomensSoftAccent,
        accent = WomensAccent,
        onAccent = WomensOnAccent
    )
}

val LocalFontScaleMultiplier = staticCompositionLocalOf { 1.0f }

private val ClinicalLightScheme = lightColorScheme(
    primary = ClinicalBlue,
    onPrimary = Color.White,
    primaryContainer = ClinicalBlueContainer,
    onPrimaryContainer = ClinicalOnBlueContainer,
    secondary = HistoryAccent,
    onSecondary = Color.White,
    secondaryContainer = HistorySoftAccent,
    onSecondaryContainer = Color(0xFF0E3829),
    tertiary = ReportsAccent,
    onTertiary = Color.White,
    tertiaryContainer = ReportsSoftAccent,
    onTertiaryContainer = Color(0xFF232659),
    background = ClinicalSurface,
    onBackground = ClinicalTextPrimary,
    surface = ClinicalWhite,
    onSurface = ClinicalTextPrimary,
    surfaceVariant = Color(0xFFE7EFF9),
    onSurfaceVariant = ClinicalTextSecondary,
    outline = ClinicalOutline,
    error = SosAccent,
    onError = Color.White,
    errorContainer = SosSoftAccent,
    onErrorContainer = Color(0xFF6B0F0F)
)

private val CareShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CarePulseTheme(
    fontScaleMultiplier: Float = 1.0f,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalFontScaleMultiplier provides fontScaleMultiplier) {
        MaterialTheme(
            colorScheme = ClinicalLightScheme,
            typography = buildCareTypography(fontScaleMultiplier),
            shapes = CareShapes,
            content = content
        )
    }
}
