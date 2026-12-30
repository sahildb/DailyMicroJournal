package com.alphaved.dailymicrojournal.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.alphaved.dailymicrojournal.R

/** Bundled with the app (licence in assets/licenses), as it has no internet access to fetch fonts. */
private val DmSans = FontFamily(
    Font(R.font.dm_sans_regular, FontWeight.Normal),
    Font(R.font.dm_sans_medium, FontWeight.Medium),
    Font(R.font.dm_sans_semibold, FontWeight.SemiBold),
    Font(R.font.dm_sans_bold, FontWeight.Bold),
)

private fun TextStyle.dmSans() = copy(fontFamily = DmSans)

/** Material's sizes in DM Sans, adjusted to the design. Lines sit closer together than Material's. */
val Typography = Typography().run {
    copy(
        displayLarge = displayLarge.dmSans(),
        displayMedium = displayMedium.dmSans(),
        displaySmall = displaySmall.dmSans(),
        headlineLarge = headlineLarge.dmSans(),
        headlineMedium = headlineMedium.dmSans().copy(lineHeight = 34.sp),
        headlineSmall = headlineSmall.dmSans().copy(lineHeight = 30.sp),
        titleLarge = titleLarge.dmSans().copy(lineHeight = 27.sp),
        titleMedium = titleMedium.dmSans().copy(fontSize = 18.sp, lineHeight = 22.sp, letterSpacing = 0.sp),
        titleSmall = titleSmall.dmSans().copy(lineHeight = 18.sp, letterSpacing = 0.sp),
        bodyLarge = bodyLarge.dmSans().copy(lineHeight = 20.sp, letterSpacing = 0.5.sp),
        bodyMedium = bodyMedium.dmSans().copy(lineHeight = 18.sp, letterSpacing = 0.sp),
        bodySmall = bodySmall.dmSans().copy(letterSpacing = 0.sp),
        labelLarge = labelLarge.dmSans().copy(lineHeight = 18.sp, letterSpacing = 0.sp),
        labelMedium = labelMedium.dmSans().copy(letterSpacing = 0.sp),
        labelSmall = labelSmall.dmSans().copy(lineHeight = 14.sp),
    )
}
