package com.lucerna.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalContextMenuRepresentation
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lucerna.core.model.Appearance

/**
 * 一套主题的全部颜色角色。
 *
 * 深色以近黑为底，浅色以近白为底；两个主题只交换这一份数据，
 * 界面里不再直接写白色 / 黑色半透明遮罩。
 */
@Immutable
internal data class LucernaPalette(
    val isLight: Boolean,
    val accent: Color,
    val accentDeep: Color,
    val accentSoft: Color,
    val panelTop: Color,
    val panelBottom: Color,
    val card: Color,
    val cardStrong: Color,
    val border: Color,
    val borderStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val danger: Color,
    val track: Color,
    val menuSurface: Color,
    val toastSurface: Color,
    val chromeSurface: Color,
    val surfaceSubtle: Color,
    val surfaceMuted: Color,
    val surfaceFaint: Color,
    val controlSurface: Color,
    val divider: Color,
    val onAccent: Color,
    /** 压在图片 / 视频暗角上的文字，两个主题都保持浅色。 */
    val textOnScrim: Color,
    val info: Color,
    val success: Color,
    /** 导入 / 预览加载时盖在内容上的半透明层。 */
    val veil: Color,
    val placeholderTop: Color,
    val placeholderMid: Color,
    val placeholderBottom: Color,
)

private val DarkPalette = LucernaPalette(
    isLight = false,
    accent = Color(0xFFFFC46B),
    accentDeep = Color(0xFFF2A24C),
    accentSoft = Color(0x33FFC46B),
    // 深色背景压到近黑：面板四周不再发灰
    panelTop = Color(0xFF0C0D12),
    panelBottom = Color(0xFF000000),
    card = Color(0x0DFFFFFF),
    cardStrong = Color(0x14FFFFFF),
    border = Color(0x1FFFFFFF),
    borderStrong = Color(0x2EFFFFFF),
    textPrimary = Color(0xFFF7F2E8),
    textSecondary = Color(0xA6FFFFFF),
    textTertiary = Color(0x66FFFFFF),
    danger = Color(0xFFFF7A7A),
    track = Color(0x26FFFFFF),
    menuSurface = Color(0xF7090A0E),
    toastSurface = Color(0xF20A0B10),
    chromeSurface = Color(0xF2060709),
    surfaceSubtle = Color(0x0CFFFFFF),
    surfaceMuted = Color(0x12FFFFFF),
    surfaceFaint = Color(0x08FFFFFF),
    controlSurface = Color(0x14FFFFFF),
    divider = Color(0x10FFFFFF),
    onAccent = Color(0xFF1A1408),
    textOnScrim = Color(0xFFF7F2E8),
    info = Color(0xFF9FB7FF),
    success = Color(0xFFB9E3C5),
    veil = Color(0xCC05060A),
    placeholderTop = Color(0xFF2A2233),
    placeholderMid = Color(0xFF121620),
    placeholderBottom = Color(0xFF0B0D13),
)

private val LightPalette = LucernaPalette(
    isLight = true,
    // 浅色底上把琥珀压深一档，小字号文字才有足够对比度
    accent = Color(0xFFA5650A),
    accentDeep = Color(0xFF875006),
    accentSoft = Color(0x26A5650A),
    // 浅色背景压到近白：面板以白色为主，只留很淡的冷灰
    panelTop = Color(0xFFFFFFFF),
    panelBottom = Color(0xFFF1F3F8),
    card = Color(0xD9FFFFFF),
    cardStrong = Color(0xF2FFFFFF),
    border = Color(0x1A000000),
    borderStrong = Color(0x2E000000),
    textPrimary = Color(0xFF1A1B20),
    textSecondary = Color(0x99000000),
    textTertiary = Color(0x61000000),
    danger = Color(0xFFC23B3B),
    track = Color(0x1F000000),
    menuSurface = Color(0xFAFFFFFF),
    toastSurface = Color(0xF5FFFFFF),
    chromeSurface = Color(0xF8FFFFFF),
    surfaceSubtle = Color(0x0A000000),
    surfaceMuted = Color(0x10000000),
    surfaceFaint = Color(0x06000000),
    controlSurface = Color(0x14000000),
    divider = Color(0x0F000000),
    onAccent = Color(0xFFFFFFFF),
    textOnScrim = Color(0xFFF7F2E8),
    info = Color(0xFF3D63C9),
    success = Color(0xFF2C7A4B),
    veil = Color(0xCCF7F8FB),
    placeholderTop = Color(0xFFE9E6EE),
    placeholderMid = Color(0xFFF1F3F8),
    placeholderBottom = Color(0xFFFBFBFC),
)

internal val LocalLucernaPalette = staticCompositionLocalOf { DarkPalette }

/**
 * 颜色动画，但深色 / 浅色切换时不做补间。
 *
 * 切主题会整块换掉调色板，如果颜色还继续过渡，屏幕上会看到一段从深到浅的染色过程。
 * 这里以当前配色为 key：主题一变就重建动画状态，让颜色直接从新主题的目标值起步；
 * 悬停、选中这类交互仍然按 [animationSpec] 渐变。
 */
@Composable
fun animateThemeColorAsState(
    targetValue: Color,
    animationSpec: AnimationSpec<Color> = tween(durationMillis = 120),
    label: String = "themeColor",
): State<Color> = key(LocalLucernaPalette.current) {
    animateColorAsState(
        targetValue = targetValue,
        animationSpec = animationSpec,
        label = label,
    )
}

/** 面板的视觉语言：底色与文字跟随深浅色主题，强调色始终是琥珀色。 */
object LucernaColors {
    val isLight: Boolean
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.isLight

    val Accent: Color
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.accent

    val AccentSoft: Color
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.accentSoft

    val PanelTop: Color
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.panelTop

    val Card: Color
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.card

    val CardStrong: Color
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.cardStrong

    val Border: Color
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.border

    val BorderStrong: Color
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.borderStrong
    val TextPrimary: Color
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.textPrimary
    val TextSecondary: Color
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.textSecondary
    val TextTertiary: Color
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.textTertiary
    val Danger: Color
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.danger
    val Track: Color
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.track

    /** 右键菜单的底色：比面板深一档（浅色主题则更白），弹出时能和背后的卡片区分开。 */
    val MenuSurface: Color
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.menuSurface
    val ToastSurface: Color
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.toastSurface
    val ChromeSurface: Color
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.chromeSurface
    val SurfaceSubtle: Color
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.surfaceSubtle
    val SurfaceMuted: Color
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.surfaceMuted
    val SurfaceFaint: Color
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.surfaceFaint
    val ControlSurface: Color
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.controlSurface
    val Divider: Color
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.divider

    /** 压在实心强调色上的文字 / 图标。 */
    val OnAccent: Color
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.onAccent

    /** 图片 / 视频暗角上的文字，不随主题变深。 */
    val TextOnScrim: Color
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.textOnScrim

    val Info: Color
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.info

    val Success: Color
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.success

    val Veil: Color
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.veil

    val PlaceholderTop: Color
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.placeholderTop

    val PlaceholderMid: Color
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.placeholderMid

    val PlaceholderBottom: Color
        @Composable @ReadOnlyComposable get() = LocalLucernaPalette.current.placeholderBottom
}

/** 面板字号层级。 */
object LucernaText {
    val title: TextStyle
        @Composable @ReadOnlyComposable get() = TextStyle(
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            color = LucernaColors.TextPrimary,
        )
    val subtitle: TextStyle
        @Composable @ReadOnlyComposable get() = TextStyle(
            fontSize = 10.sp,
            fontWeight = FontWeight.Normal,
            color = LucernaColors.TextTertiary,
        )
    val button: TextStyle
        @Composable @ReadOnlyComposable get() = TextStyle(
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = LucernaColors.OnAccent,
        )
}

/**
 * 二级控件（一级分页下方那排小胶囊）的统一尺寸。
 *
 * 以「导入」页的胶囊为基准：「我的」的分类、导入的位置与筛选、色彩的类型
 * 都使用这一份尺寸，不要各自写 height / radius。
 */
object LucernaMetrics {
    val SecondaryHeight = 26.dp
    val SecondaryRadius = 8.dp
    val SecondaryHorizontalPadding = 10.dp

    /** 页面内元素之间的间距：统一 8dp。 */
    val SecondaryGap = 8.dp
}

@Composable
fun LucernaTheme(
    appearance: Appearance = Appearance.DARK,
    content: @Composable () -> Unit,
) {
    val palette = if (appearance == Appearance.LIGHT) LightPalette else DarkPalette
    // 右键菜单的默认实现是白底黑字，这里统一换成和面板一致的圆角版本
    CompositionLocalProvider(
        LocalLucernaPalette provides palette,
        LocalContextMenuRepresentation provides LucernaContextMenuRepresentation,
    ) {
        MaterialTheme(
            colorScheme = if (palette.isLight) {
                lightColorScheme(
                    primary = palette.accent,
                    onPrimary = palette.onAccent,
                    secondary = palette.accentDeep,
                    background = palette.panelBottom,
                    surface = palette.panelTop,
                    onSurface = palette.textPrimary,
                    onSurfaceVariant = palette.textSecondary,
                    error = palette.danger,
                )
            } else {
                darkColorScheme(
                    primary = palette.accent,
                    onPrimary = palette.onAccent,
                    secondary = palette.accentDeep,
                    background = palette.panelBottom,
                    surface = palette.panelTop,
                    onSurface = palette.textPrimary,
                    onSurfaceVariant = palette.textSecondary,
                    error = palette.danger,
                )
            },
            typography = Typography(
                bodyLarge = TextStyle(fontFamily = FontFamily.Default, fontSize = 13.sp),
                bodyMedium = TextStyle(fontFamily = FontFamily.Default, fontSize = 12.sp),
                labelLarge = TextStyle(
                    fontFamily = FontFamily.Default,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                ),
            ),
            content = content,
        )
    }
}
