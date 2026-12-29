package com.kutv.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.kutv.data.ThemePrefs

/**
 * KuTV 设计系统 (手机 / 平板 / TV 同源).
 *
 * 影院暖金体系: 深墨底 #0A0D13 + 表面 #141922 + 暖金强调 #E6B566;
 * 浅色语义对应: 暖白 #F7F5F2 + 铜金 #A9712B.
 * 背景为纯色 + 顶部轻微渐变过渡, 不使用旧版双层径向氛围光, 让海报色彩成为视觉主角.
 *
 * 播放器控制层 / 直播全屏页 / 海报角标叠在画面上, 始终保持黑底白字, 不随主题切换.
 */
private val KuTvDarkColors = darkColorScheme(
    primary = Color(0xFFE6B566),
    onPrimary = Color(0xFF1B1408),
    primaryContainer = Color(0xFF3A2E1B),
    onPrimaryContainer = Color(0xFFF6D9A8),
    secondary = Color(0xFF9BA8B8),
    onSecondary = Color(0xFF111820),
    secondaryContainer = Color(0xFF232C38),
    onSecondaryContainer = Color(0xFFD5DFEA),
    tertiary = Color(0xFF6EC5C0),
    onTertiary = Color(0xFF0C2322),
    background = Color(0xFF0A0D13),
    onBackground = Color(0xFFEAECEF),
    surface = Color(0xFF141922),
    onSurface = Color(0xFFEAECEF),
    surfaceVariant = Color(0xFF2A3340),
    onSurfaceVariant = Color(0xFFAAB6C4),
    surfaceContainerLowest = Color(0xFF080B10),
    surfaceContainerLow = Color(0xFF10151D),
    surfaceContainer = Color(0xFF1A212C),
    surfaceContainerHigh = Color(0xFF232B38),
    surfaceContainerHighest = Color(0xFF2C3645),
    error = Color(0xFFE57373),
    onError = Color(0xFF1F1212),
    outline = Color(0xFF7E8A99),
    outlineVariant = Color(0xFF2A3340),
    inverseSurface = Color(0xFFEAECEF),
    inverseOnSurface = Color(0xFF1A212C),
)

private val KuTvLightColors = lightColorScheme(
    primary = Color(0xFFA9712B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF3E3C9),
    onPrimaryContainer = Color(0xFF4A3210),
    secondary = Color(0xFF5A6673),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE4E8ED),
    onSecondaryContainer = Color(0xFF1B2530),
    tertiary = Color(0xFF2E7D78),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF7F5F2),
    onBackground = Color(0xFF1B222C),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1B222C),
    surfaceVariant = Color(0xFFE7E2DA),
    onSurfaceVariant = Color(0xFF5E6875),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBF9F6),
    surfaceContainer = Color(0xFFF0ECE5),
    surfaceContainerHigh = Color(0xFFE8E2D9),
    surfaceContainerHighest = Color(0xFFDED7CC),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    outline = Color(0xFF87909B),
    outlineVariant = Color(0xFFD8D2C8),
    inverseSurface = Color(0xFF1B222C),
    inverseOnSurface = Color(0xFFF7F5F2),
)

/** 形状令牌: 海报 12dp / 卡片 16dp / 胶囊 chip. */
object KuTvShapes {
    val Poster = RoundedCornerShape(12.dp)
    val Card = RoundedCornerShape(16.dp)
    val Panel = RoundedCornerShape(12.dp)
    val Chip = RoundedCornerShape(50)
}

/** 字阶令牌: Display / Title / Body / Label 四级, 标题更紧字距、减少全粗体滥用. */
object KuTvType {
    val Display = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.SemiBold, lineHeight = 34.sp)
    val Title = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, lineHeight = 28.sp)
    val Section = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp)
    val Body = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Normal, lineHeight = 20.sp)
    val Label = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 16.sp)
}

val KuTvTypography = Typography(
    displayMedium = KuTvType.Display,
    titleLarge = KuTvType.Title,
    titleMedium = KuTvType.Section,
    bodyMedium = KuTvType.Body,
    labelLarge = KuTvType.Label,
)

val KuTvShapeSet = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = KuTvShapes.Panel,
    large = KuTvShapes.Card,
    extraLarge = RoundedCornerShape(24.dp),
)

/** 当前是否深色主题. */
val LocalKuTvDarkTheme = compositionLocalOf { true }

/** 直播画面与频道面板始终深色, 不随主题切换. */
object LiveColors {
    val Blue = Color(0xFF1890FF)
    val SelectedBg = Color(0x331890FF)
    val BadgeBg = Color(0x6C3D3D3D)
}

/** 焦点与角标令牌 (TV 焦点体系共用). */
object KuTvColors {
    val Accent = Color(0xFFE6B566)
    val AccentDeep = Color(0xFFB67A2E)
    val FocusGlow = Color(0x80E6B566)
    val FocusFill = Color(0x1AE6B566)
    val BadgeGold = Color(0xD9E6B566)

    val AccentLight = Color(0xFFA9712B)
    val AccentDeepLight = Color(0xFF7A4E17)
    val FocusGlowLight = Color(0x55A9712B)
    val FocusFillLight = Color(0x14A9712B)
    val FocusStrokeLight = Color(0xFF2B313A)

    @Composable
    fun accent(dark: Boolean = LocalKuTvDarkTheme.current): Color =
        if (dark) Accent else AccentLight

    @Composable
    fun accentDeep(dark: Boolean = LocalKuTvDarkTheme.current): Color =
        if (dark) AccentDeep else AccentDeepLight

    @Composable
    fun focusGlow(dark: Boolean = LocalKuTvDarkTheme.current): Color =
        if (dark) FocusGlow else FocusGlowLight

    @Composable
    fun focusFill(dark: Boolean = LocalKuTvDarkTheme.current): Color =
        if (dark) FocusFill else FocusFillLight

    @Composable
    fun focusStroke(dark: Boolean = LocalKuTvDarkTheme.current): Color =
        if (dark) Color.White else FocusStrokeLight
}

/** 全 App 统一页面背景: 纯色底 + 顶部极轻渐变, 让海报色彩成为视觉主角. */
@Composable
fun Modifier.kutvBackground(): Modifier {
    val dark = LocalKuTvDarkTheme.current
    val base = if (dark) Color(0xFF0A0D13) else Color(0xFFF7F5F2)
    val topTint = if (dark) Color(0x14E6B566) else Color(0x0FA9712B)
    return drawBehind {
        drawRect(base)
        drawRect(
            Brush.verticalGradient(
                colors = listOf(topTint, Color.Transparent),
                startY = 0f,
                endY = size.height * 0.22f,
            ),
        )
    }
}

@Suppress("DEPRECATION")
@Composable
private fun ThemeSystemBarsEffect(darkTheme: Boolean) {
    val view = LocalView.current
    DisposableEffect(darkTheme) {
        val window = view.context.findThemeActivity()?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
            val barColor = if (darkTheme) 0xFF0A0D13.toInt() else 0xFFF7F5F2.toInt()
            window.statusBarColor = barColor
            window.navigationBarColor = barColor
            window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(barColor))
        }
        onDispose { }
    }
}

private tailrec fun android.content.Context.findThemeActivity(): android.app.Activity? =
    when (this) {
        is android.app.Activity -> this
        is android.content.ContextWrapper -> baseContext.findThemeActivity()
        else -> null
    }

@Composable
fun KuTvTheme(content: @Composable () -> Unit) {
    val mode by ThemePrefs.mode.collectAsState()
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    val darkTheme = when (mode) {
        ThemePrefs.MODE_LIGHT -> false
        ThemePrefs.MODE_DARK -> true
        else -> systemDark
    }
    ThemeSystemBarsEffect(darkTheme)
    CompositionLocalProvider(LocalKuTvDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = if (darkTheme) KuTvDarkColors else KuTvLightColors,
            typography = KuTvTypography,
            shapes = KuTvShapeSet,
            content = {
                CompositionLocalProvider(
                    LocalContentColor provides MaterialTheme.colorScheme.onBackground,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .kutvBackground(),
                    ) { content() }
                }
            },
        )
    }
}
