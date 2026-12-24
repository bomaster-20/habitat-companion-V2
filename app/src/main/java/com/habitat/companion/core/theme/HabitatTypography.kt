package com.habitat.companion.core.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.habitat.companion.R

/**
 * Editorial typography with dramatic weight contrast, tight display tracking,
 * tabular numerals on every KPI/timer/price, and bundled JetBrains Mono strictly for Diag & JSON.
 */
val HabitatSans: FontFamily = FontFamily.SansSerif

val HabitatMono: FontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
)

val HabitatSerif: FontFamily = FontFamily(
    Font(R.font.cinzel, FontWeight.Normal),
)

val HabitatTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = HabitatSans,
        fontWeight = FontWeight.Bold,
        fontSize = 56.sp,
        lineHeight = 60.sp,
        letterSpacing = (-2.2).sp,
        fontFeatureSettings = "tnum",
    ),
    displayMedium = TextStyle(
        fontFamily = HabitatSans,
        fontWeight = FontWeight.Bold,
        fontSize = 42.sp,
        lineHeight = 46.sp,
        letterSpacing = (-1.5).sp,
        fontFeatureSettings = "tnum",
    ),
    headlineLarge = TextStyle(
        fontFamily = HabitatSans,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.9).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = HabitatSans,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 29.sp,
        letterSpacing = (-0.6).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = HabitatSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = HabitatSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.5.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.15).sp,
    ),
    titleSmall = TextStyle(
        fontFamily = HabitatSans,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.1).sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = HabitatSans,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = HabitatSans,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = HabitatSans,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 16.5.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = HabitatSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        letterSpacing = (-0.05).sp,
    ),
    labelMedium = TextStyle(
        fontFamily = HabitatSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.45.sp,
        fontFeatureSettings = "tnum",
    ),
    labelSmall = TextStyle(
        fontFamily = HabitatSans,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp,
        fontFeatureSettings = "tnum",
    ),
)

/** Returns a derived [Typography] scale applying [displayFamily] to display/headline/title and [bodyFamily] to body/label styles. */
fun habitatTypographyFor(displayFamily: FontFamily, bodyFamily: FontFamily): Typography =
    HabitatTypography.copy(
        displayLarge = HabitatTypography.displayLarge.copy(fontFamily = displayFamily),
        displayMedium = HabitatTypography.displayMedium.copy(fontFamily = displayFamily),
        displaySmall = HabitatTypography.displaySmall.copy(fontFamily = displayFamily),
        headlineLarge = HabitatTypography.headlineLarge.copy(fontFamily = displayFamily),
        headlineMedium = HabitatTypography.headlineMedium.copy(fontFamily = displayFamily),
        headlineSmall = HabitatTypography.headlineSmall.copy(fontFamily = displayFamily),
        titleLarge = HabitatTypography.titleLarge.copy(fontFamily = displayFamily),
        titleMedium = HabitatTypography.titleMedium.copy(fontFamily = displayFamily),
        titleSmall = HabitatTypography.titleSmall.copy(fontFamily = displayFamily),
        bodyLarge = HabitatTypography.bodyLarge.copy(fontFamily = bodyFamily),
        bodyMedium = HabitatTypography.bodyMedium.copy(fontFamily = bodyFamily),
        bodySmall = HabitatTypography.bodySmall.copy(fontFamily = bodyFamily),
        labelLarge = HabitatTypography.labelLarge.copy(fontFamily = bodyFamily),
        labelMedium = HabitatTypography.labelMedium.copy(fontFamily = bodyFamily),
        labelSmall = HabitatTypography.labelSmall.copy(fontFamily = bodyFamily),
    )

/** Display, tabular-numeral, and hero text styles supplementing the base Material 3 typography scale. */
object HabitatTextTokens {
    val GoldHero = TextStyle(
        fontFamily = HabitatSans,
        fontWeight = FontWeight.Bold,
        fontSize = 56.sp,
        lineHeight = 60.sp,
        letterSpacing = (-2.24).sp,
        fontFeatureSettings = "tnum",
    )

    val TimerHero = TextStyle(
        fontFamily = HabitatSans,
        fontWeight = FontWeight.Bold,
        fontSize = 60.sp,
        lineHeight = 64.sp,
        letterSpacing = (-2.4).sp,
        fontFeatureSettings = "tnum",
    )

    val ScreenTitle = TextStyle(
        fontFamily = HabitatSans,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.9).sp,
    )

    val CollapsedBarTitle = TextStyle(
        fontFamily = HabitatSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.3).sp,
    )

    val RowTitle = TextStyle(
        fontFamily = HabitatSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.5.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.15).sp,
    )

    val RowSubtitle = TextStyle(
        fontFamily = HabitatSans,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 17.sp,
    )

    val TabularPrice = TextStyle(
        fontFamily = HabitatSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontFeatureSettings = "tnum",
    )

    val TabularKpi = TextStyle(
        fontFamily = HabitatSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum",
    )

    val StatHero = TextStyle(
        fontFamily = HabitatSans,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.8).sp,
        fontFeatureSettings = "tnum",
    )

    val MonoLog = TextStyle(
        fontFamily = HabitatMono,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum",
    )

    val MonoCaption = TextStyle(
        fontFamily = HabitatMono,
        fontWeight = FontWeight.Medium,
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp,
        fontFeatureSettings = "tnum",
    )

    val EngravedDisplay = TextStyle(
        fontFamily = HabitatSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 25.sp,
        lineHeight = 30.sp,
        letterSpacing = 2.0.sp,
    )

    val EngravedHeroTitle = TextStyle(
        fontFamily = HabitatSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 26.sp,
        letterSpacing = 1.8.sp,
    )

    val EngravedEyebrow = TextStyle(
        fontFamily = HabitatSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 2.6.sp,
    )
}
