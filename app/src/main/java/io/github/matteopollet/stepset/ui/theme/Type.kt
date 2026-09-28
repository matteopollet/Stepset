package io.github.matteopollet.stepset.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.matteopollet.stepset.R

@OptIn(ExperimentalTextApi::class)
private fun sansFlex(weight: Int, roundness: Float = 0f) = Font(
    resId = R.font.google_sans_flex,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(
        FontVariation.weight(weight),
        FontVariation.Setting("ROND", roundness),
    ),
)

private val SansFlex = FontFamily(
    sansFlex(400),
    sansFlex(500),
    sansFlex(600),
    sansFlex(700),
)

private val numeralFamilies = mutableMapOf<Int, FontFamily>()

/**
 * Rounded Google Sans Flex for numerals, cached per weight so the rest timer can
 * thin continuously without allocating a font family every frame.
 */
fun numeralFamily(weight: Int): FontFamily {
    val snapped = (weight.coerceIn(100, 900) / 25) * 25
    return numeralFamilies.getOrPut(snapped) { FontFamily(sansFlex(snapped, roundness = 100f)) }
}

/** The four fixed numeral sizes shared by every surface. Hierarchy comes from scale alone. */
object Numerals {
    private val tabular = TextStyle(fontFeatureSettings = "tnum", letterSpacing = (-0.02).em)

    val Stage = tabular.copy(fontFamily = numeralFamily(600), fontSize = 104.sp, lineHeight = 108.sp)
    val Timer = tabular.copy(fontSize = 120.sp, lineHeight = 124.sp)
    val Chip = tabular.copy(fontFamily = numeralFamily(600), fontSize = 22.sp, lineHeight = 28.sp)
    val Row = tabular.copy(fontFamily = numeralFamily(500), fontSize = 16.sp, lineHeight = 24.sp)
}

private val base = Typography()

val StepsetTypography = Typography(
    displayLarge = base.displayLarge.copy(fontFamily = SansFlex),
    displayMedium = base.displayMedium.copy(fontFamily = SansFlex),
    displaySmall = base.displaySmall.copy(fontFamily = SansFlex),
    headlineLarge = base.headlineLarge.copy(fontFamily = SansFlex, fontWeight = FontWeight.SemiBold),
    headlineMedium = base.headlineMedium.copy(fontFamily = SansFlex, fontWeight = FontWeight.SemiBold),
    headlineSmall = base.headlineSmall.copy(fontFamily = SansFlex, fontWeight = FontWeight.SemiBold),
    titleLarge = base.titleLarge.copy(fontFamily = SansFlex, fontWeight = FontWeight.Medium),
    titleMedium = base.titleMedium.copy(fontFamily = SansFlex),
    titleSmall = base.titleSmall.copy(fontFamily = SansFlex),
    bodyLarge = base.bodyLarge.copy(fontFamily = SansFlex),
    bodyMedium = base.bodyMedium.copy(fontFamily = SansFlex),
    bodySmall = base.bodySmall.copy(fontFamily = SansFlex),
    labelLarge = base.labelLarge.copy(fontFamily = SansFlex, fontWeight = FontWeight.SemiBold),
    labelMedium = base.labelMedium.copy(fontFamily = SansFlex),
    labelSmall = base.labelSmall.copy(fontFamily = SansFlex),
)
