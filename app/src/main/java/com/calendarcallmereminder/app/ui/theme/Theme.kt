package com.calendarcallmereminder.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Exact Design System colors (Material 3, light theme, Blue + White)
val AppBackground = Color(0xFFF5F8FF)
val CardSurface = Color(0xFFFFFFFF)
val PrimaryBlue = Color(0xFF1D4ED8)
val PrimaryBlueDark = Color(0xFF1E3A8A)
val PrimaryContainerBlue = Color(0xFFE0E9FF)
val MainText = Color(0xFF101828)
val SecondaryText = Color(0xFF4B5565)
val BorderColor = Color(0xFFD8E1F5)
val SuccessGreen = Color(0xFF15803D)
val SuccessBg = Color(0xFFDCFCE7)
val DangerRed = Color(0xFFDC2626)
val DangerBg = Color(0xFFFEE2E2)
val WarningBg = Color(0xFFFEF3C7)
val WarningText = Color(0xFF92400E)

// Design System spacing & shape constants (8dp grid)
object AppSpacing {
    val ScreenSide = 16.dp
    val CardPadding = 16.dp
    val CardGap = 12.dp
    val SectionGap = 24.dp
    val TopBarHeight = 64.dp
    val BottomBarHeight = 80.dp
    val FabSize = 56.dp
    val ButtonHeight = 52.dp
    val InputHeight = 56.dp
    val ChipHeight = 32.dp
    val MinTouchTarget = 48.dp
    val IconSize = 24.dp
    val CardRadius = 16.dp
    val ButtonRadius = 14.dp
    val InputRadius = 12.dp
}

// Design System type scale
object AppTextStyles {
    val ScreenTitle = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, color = MainText)
    val SectionTitle = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, color = MainText)
    val CardTitle = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = MainText)
    val Body = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal, color = MainText)
    val Caption = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal, color = SecondaryText)
    val ReminderTime = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, color = PrimaryBlue)
}

private val AppTypography = Typography(
    headlineSmall = AppTextStyles.ScreenTitle,
    titleMedium = AppTextStyles.SectionTitle,
    titleSmall = AppTextStyles.CardTitle,
    bodyMedium = AppTextStyles.Body,
    bodySmall = AppTextStyles.Caption,
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium)
)

private val AppColorScheme = lightColorScheme(
    primary = PrimaryBlue,
    onPrimary = Color.White,
    primaryContainer = PrimaryContainerBlue,
    onPrimaryContainer = PrimaryBlueDark,
    secondary = PrimaryBlue,
    onSecondary = Color.White,
    background = AppBackground,
    onBackground = MainText,
    surface = CardSurface,
    onSurface = MainText,
    surfaceVariant = PrimaryContainerBlue,
    onSurfaceVariant = SecondaryText,
    outline = BorderColor,
    error = DangerRed,
    onError = Color.White
)

@Composable
fun CalendarCallMeReminderTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AppColorScheme,
        typography = AppTypography,
        content = content
    )
}
