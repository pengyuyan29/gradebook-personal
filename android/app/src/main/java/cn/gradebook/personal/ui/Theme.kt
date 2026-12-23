package cn.gradebook.personal.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class Appearance(
    val dark: Boolean = false,
    val reduceTransparency: Boolean = false,
    val reduceMotion: Boolean = false,
    val glassOpacity: Float = 0.25f,
    val glassBlur: Float = 1.0f,
)

val LocalAppearance = staticCompositionLocalOf { Appearance() }

val Ink = Color(0xFF1C1C1E)

/** 全局统一的核心数据数字色（得分率、总分、关键指标、趋势线、仪表环保持同一色系）。 */
val NumberAccent: Color
    @Composable get() = if (LocalAppearance.current.dark) Color(0xFF8EC5FC) else Color(0xFF2D5B94)

/** 纯粹克制的图表与数据语义色：界面框架本身保持无色黑白灰银。 */
val TrendColor: Color
    @Composable get() = NumberAccent

val Green: Color
    @Composable get() = if (LocalAppearance.current.dark) Color(0xFF6CD9A9) else Color(0xFF42BD8A)

val CoralRed: Color
    @Composable get() = if (LocalAppearance.current.dark) Color(0xFFF68B97) else Color(0xFFEB6B79)

/** 柔和明快的学科色板（9 科独立柔和粉彩，轻盈通透不发暗，仅用于进度条与分布统计）。 */
val SubjectColors: List<Color>
    @Composable get() = if (LocalAppearance.current.dark) {
        listOf(
            Color(0xFF79B8FA), // 天空蓝
            Color(0xFFB4A7F9), // 柔雾紫
            Color(0xFF6ADBB3), // 薄荷青
            Color(0xFFF79EB5), // 柔珊瑚
            Color(0xFF68D4EA), // 冰晶青
            Color(0xFFF7C182), // 暖杏橘
            Color(0xFF96B5FA), // 长春蓝
            Color(0xFFD6A6F4), // 柔紫藤
            Color(0xFF91DC98), // 嫩森绿
        )
    } else {
        listOf(
            Color(0xFF64A9F5), // 天空蔚蓝
            Color(0xFF9F8FF4), // 柔雾薰衣草
            Color(0xFF52CCA2), // 清润薄荷
            Color(0xFFF28CA7), // 轻暖珊瑚粉
            Color(0xFF52C5DF), // 晴空冰青
            Color(0xFFF3B26B), // 杏橘暖阳
            Color(0xFF81A3F6), // 雾长春花
            Color(0xFFC891EE), // 柔梅紫藤
            Color(0xFF7BCE83), // 青柠森绿
        )
    }

val TabularStyle = TextStyle(fontFeatureSettings = "tnum")

fun gradeColors(dark: Boolean): ColorScheme {
    val primary = if (dark) Color(0xFFF3F4F6) else Ink
    val onPrimary = if (dark) Color(0xFF1A1B1F) else Color.White
    val background = if (dark) Color(0xFF16171A) else Color(0xFFF5F5F7)
    val surface = if (dark) Color(0xFF212227) else Color(0xFFFFFFFF)
    val elevated = if (dark) Color(0xFF2B2D33) else Color(0xFFEBECEF)
    val text = if (dark) Color(0xFFF3F4F6) else Ink
    val subText = if (dark) Color(0xFFA0A2AA) else Color(0xFF6E6E73)
    return (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = elevated,
        onPrimaryContainer = text,
        secondary = primary,
        onSecondary = onPrimary,
        secondaryContainer = elevated,
        onSecondaryContainer = text,
        tertiary = primary,
        onTertiary = onPrimary,
        tertiaryContainer = elevated,
        onTertiaryContainer = text,
        background = background,
        onBackground = text,
        surface = surface,
        onSurface = text,
        surfaceVariant = elevated,
        onSurfaceVariant = subText,
        outlineVariant = if (dark) Color(0xFF33353C) else Color(0xFFE2E2E7),
        outline = if (dark) Color(0xFF72747D) else Color(0xFF8E8E93),
        error = if (dark) Color(0xFFF2747F) else Color(0xFFC93B47),
        errorContainer = if (dark) Color(0xFF34181B) else Color(0xFFFBECED),
        onErrorContainer = if (dark) Color(0xFFFFC1C6) else Color(0xFF961E29),
        surfaceTint = Color.Transparent,
        surfaceDim = background,
        surfaceBright = surface,
        surfaceContainerLowest = background,
        surfaceContainerLow = surface,
        surfaceContainer = surface,
        surfaceContainerHigh = elevated,
        surfaceContainerHighest = elevated,
    )
}

@Composable
fun GradeTheme(
    mode: String,
    reduceTransparency: Boolean = false,
    reduceMotion: Boolean = false,
    glassOpacity: Float = 0.25f,
    glassBlur: Float = 1.0f,
    content: @Composable () -> Unit,
) {
    val dark = mode == "dark" || (mode == "system" && isSystemInDarkTheme())
    val safeOpacity = glassOpacity.coerceIn(0.05f, 0.90f)
    val safeBlur = glassBlur.coerceIn(0.2f, 2.4f)
    CompositionLocalProvider(
        LocalAppearance provides Appearance(dark, reduceTransparency, reduceMotion, safeOpacity, safeBlur),
    ) {
        MaterialTheme(
            colorScheme = animatedColors(gradeColors(dark), reduceMotion),
            typography = Typography(
                headlineLarge = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 31.sp,
                    lineHeight = 37.sp,
                    letterSpacing = (-0.9).sp,
                ),
                headlineMedium = TextStyle(
                    fontWeight = FontWeight.Bold,
                    fontSize = 25.sp,
                    lineHeight = 31.sp,
                    letterSpacing = (-0.5).sp,
                ),
                titleLarge = TextStyle(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 20.sp,
                    lineHeight = 26.sp,
                    letterSpacing = (-0.3).sp,
                ),
                titleMedium = TextStyle(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    letterSpacing = (-0.1).sp,
                ),
                bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 23.sp),
                bodyMedium = TextStyle(fontSize = 13.sp, lineHeight = 20.sp),
                labelLarge = TextStyle(fontWeight = FontWeight.Medium, fontSize = 13.sp),
                labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.15.sp),
            ),
            shapes = Shapes(
                extraSmall = DesignShape.Control,
                small = DesignShape.Control,
                medium = DesignShape.Card,
                large = DesignShape.Card,
                extraLarge = DesignShape.Panel,
            ),
            content = content,
        )
    }
}

@Composable
private fun themeColor(color: Color, reduced: Boolean): Color =
    animateColorAsState(color, if (reduced) snap() else tween(180), label = "主题颜色").value

@Composable
private fun animatedColors(target: ColorScheme, reduced: Boolean) = target.copy(
    primary = themeColor(target.primary, reduced),
    onPrimary = themeColor(target.onPrimary, reduced),
    primaryContainer = themeColor(target.primaryContainer, reduced),
    onPrimaryContainer = themeColor(target.onPrimaryContainer, reduced),
    secondary = themeColor(target.secondary, reduced),
    onSecondary = themeColor(target.onSecondary, reduced),
    secondaryContainer = themeColor(target.secondaryContainer, reduced),
    onSecondaryContainer = themeColor(target.onSecondaryContainer, reduced),
    background = themeColor(target.background, reduced),
    onBackground = themeColor(target.onBackground, reduced),
    surface = themeColor(target.surface, reduced),
    onSurface = themeColor(target.onSurface, reduced),
    surfaceVariant = themeColor(target.surfaceVariant, reduced),
    onSurfaceVariant = themeColor(target.onSurfaceVariant, reduced),
    outlineVariant = themeColor(target.outlineVariant, reduced),
    outline = themeColor(target.outline, reduced),
)

object DesignShape {
    val Card = RoundedCornerShape(24.dp)
    val Control = RoundedCornerShape(14.dp)
    val Panel = RoundedCornerShape(30.dp)
    val Pill = RoundedCornerShape(percent = 50)
}
