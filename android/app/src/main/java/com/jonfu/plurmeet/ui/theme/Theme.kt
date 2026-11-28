package com.jonfu.plurmeet.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Deep night-blue + warm sand — avoids purple-on-white / cream-terracotta AI defaults.
private val Navy = Color(0xFF1B2A4A)
private val Ink = Color(0xFF0F1729)
private val Sand = Color(0xFFF2E9D8)
private val Ember = Color(0xFFC45C26)
private val Mist = Color(0xFFD7E0EC)

private val LightColors = lightColorScheme(
    primary = Navy,
    onPrimary = Sand,
    secondary = Ember,
    onSecondary = Color.White,
    background = Mist,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = Sand,
    onSurfaceVariant = Navy,
)

private val DarkColors = darkColorScheme(
    primary = Sand,
    onPrimary = Ink,
    secondary = Ember,
    onSecondary = Color.White,
    background = Ink,
    onBackground = Sand,
    surface = Navy,
    onSurface = Sand,
)

private val PlurmeetTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
    ),
)

@Composable
fun PlurmeetTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = PlurmeetTypography,
        content = content,
    )
}
