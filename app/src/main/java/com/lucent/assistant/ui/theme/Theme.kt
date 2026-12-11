package com.lucent.assistant.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = LucentViolet,
    onPrimary = androidx.compose.ui.graphics.Color.White,
    primaryContainer = androidx.compose.ui.graphics.Color(0xFFE9E2FF),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFF23105C),
    secondary = androidx.compose.ui.graphics.Color(0xFF0F766E),
    onSecondary = androidx.compose.ui.graphics.Color.White,
    secondaryContainer = androidx.compose.ui.graphics.Color(0xFFCFFAF3),
    onSecondaryContainer = androidx.compose.ui.graphics.Color(0xFF052E2B),
    tertiary = LucentCoral,
    background = LucentMist,
    onBackground = LucentInk,
    surface = LucentSurfaceLight,
    onSurface = LucentInk,
    surfaceVariant = LucentSurfaceVariantLight,
    onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFF5B5266),
    outline = LucentOutlineLight,
    outlineVariant = androidx.compose.ui.graphics.Color(0xFFE6DFF1),
    error = androidx.compose.ui.graphics.Color(0xFFBA1A1A),
    errorContainer = androidx.compose.ui.graphics.Color(0xFFFFDAD6),
    onErrorContainer = androidx.compose.ui.graphics.Color(0xFF410002)
)

internal val LucentDarkColors = darkColorScheme(
    primary = LucentVioletLight,
    onPrimary = androidx.compose.ui.graphics.Color(0xFF2A1268),
    primaryContainer = androidx.compose.ui.graphics.Color(0xFF3F2A82),
    onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFFE9E2FF),
    secondary = androidx.compose.ui.graphics.Color(0xFF7DE8D9),
    onSecondary = androidx.compose.ui.graphics.Color(0xFF003731),
    secondaryContainer = androidx.compose.ui.graphics.Color(0xFF005048),
    onSecondaryContainer = androidx.compose.ui.graphics.Color(0xFFCFFAF3),
    tertiary = androidx.compose.ui.graphics.Color(0xFFFFB3BE),
    background = LucentDarkBackground,
    onBackground = androidx.compose.ui.graphics.Color(0xFFEDE7F6),
    surface = LucentDarkSurface,
    onSurface = androidx.compose.ui.graphics.Color(0xFFEDE7F6),
    surfaceVariant = LucentDarkSurfaceVariant,
    onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFFCFC5DB),
    outline = LucentDarkOutline,
    outlineVariant = androidx.compose.ui.graphics.Color(0xFF382F48),
    error = androidx.compose.ui.graphics.Color(0xFFFFB4AB),
    errorContainer = androidx.compose.ui.graphics.Color(0xFF93000A),
    onErrorContainer = androidx.compose.ui.graphics.Color(0xFFFFDAD6)
)

private val LucentShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

private val LucentTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.2).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 27.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp
    )
)

@Composable
fun LucentTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) LucentDarkColors else LightColors,
        typography = LucentTypography,
        shapes = LucentShapes,
        content = content
    )
}

/**
 * Always-dark palette used by the assistant sheet, matching the translucent
 * Gemini-style surface. The rest of the app keeps following the system theme.
 */
@Composable
fun LucentAssistantTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LucentDarkColors,
        typography = LucentTypography,
        shapes = LucentShapes,
        content = content
    )
}
