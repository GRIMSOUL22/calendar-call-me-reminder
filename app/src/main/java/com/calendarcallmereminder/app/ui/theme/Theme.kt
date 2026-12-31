package com.calendarcallmereminder.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Blueprint Section 6: Blue + White palette
val AppBackground = Color(0xFFF5F8FF)
val CardSurface = Color(0xFFFFFFFF)
val MainBlue = Color(0xFF1D4ED8)
val MainBlueDark = Color(0xFF1E3A8A)
val MainBlueSoft = Color(0xFFE0E7FF)
val MainText = Color(0xFF101828)
val SecondaryText = Color(0xFF4B5565)
val AttendGreen = Color(0xFF16A34A)
val DeclineRed = Color(0xFFDC2626)
val StatusOkBg = Color(0xFFDCFCE7)
val StatusOkText = Color(0xFF166534)
val StatusWarnBg = Color(0xFFFEF3C7)
val StatusWarnText = Color(0xFF92400E)
val CardBorder = Color(0xFFDCE5F7)

private val AppColorScheme = lightColorScheme(
    primary = MainBlue,
    onPrimary = Color.White,
    primaryContainer = MainBlueSoft,
    onPrimaryContainer = MainBlueDark,
    background = AppBackground,
    onBackground = MainText,
    surface = CardSurface,
    onSurface = MainText,
    surfaceVariant = MainBlueSoft,
    onSurfaceVariant = SecondaryText,
    outline = CardBorder,
    error = DeclineRed,
    onError = Color.White
)

@Composable
fun CalendarCallMeReminderTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AppColorScheme,
        content = content
    )
}
