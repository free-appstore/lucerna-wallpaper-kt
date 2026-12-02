package com.lucerna.ui.panel

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.lucerna.ui.state.PanelTab
import com.lucerna.ui.theme.LucernaColors
import com.lucerna.ui.theme.animateThemeColorAsState
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * 面板的动态背景。
 *
 * 参考 JetBrains Toolbox：深色底上铺一层大面积的双色柔光渐变，每个分页有自己的一套
 * 颜色（A → B）、渐变角度与光晕落点，四页的色相互不相近。切换分页时，颜色与角度
 * 都做补间，光晕也会滑到新位置；动画只在绘制阶段读取，不会让上层面板内容跟着重组。
 */

/** 渐变角度、光晕位置这类几何变化用长一点的补间，颜色略短，两者叠加出流动感。 */
private const val AngleMillis = 900
private const val ColorMillis = 760
private const val GlowMillis = 900

/** 一个柔光光晕：中心是相对面板的 0–1 比例，半径相对面板最长边。 */
private data class GlowSpec(
    val x: Float,
    val y: Float,
    val radius: Float,
    val color: Color,
)

/** 一个分页的整套背景参数：双色渐变的 A / B，加两团同色系柔光。 */
private data class BackdropSpec(
    val angle: Float,
    val baseTop: Color,
    val baseBottom: Color,
    val colorA: Color,
    val colorB: Color,
    /** 主渐变中心，相对面板的 0–1 比例。 */
    val beamX: Float,
    val beamY: Float,
    val glows: List<GlowSpec>,
    /** 深色底上用 Screen 提亮；浅色底上用 Multiply 压出淡彩。 */
    val blend: BlendMode,
    val sheen: Color,
    val vignette: Color,
)

private fun backdropSpec(tab: PanelTab, light: Boolean): BackdropSpec =
    if (light) lightBackdropSpec(tab) else darkBackdropSpec(tab)

/** 深色：底色压到接近纯黑，只保留每个分页的一点色相。 */
private fun darkBackdropSpec(tab: PanelTab): BackdropSpec = when (tab) {
    // 我的：琥珀 → 珊瑚红，A 在左上、B 在右下
    PanelTab.MINE -> BackdropSpec(
        angle = 45f,
        baseTop = Color(0xFF0D0A10),
        baseBottom = Color(0xFF000000),
        colorA = Color(0x30FFC46B),
        colorB = Color(0x30FF4D6D),
        beamX = 0.50f,
        beamY = 0.50f,
        glows = listOf(
            GlowSpec(0.15f, 0.10f, 0.55f, Color(0x4AFFC46B)),
            GlowSpec(0.85f, 0.90f, 0.55f, Color(0x44FF4D6D)),
        ),
        blend = BlendMode.Screen,
        sheen = Color(0x0CFFFFFF),
        vignette = Color(0x48000000),
    )

    // 色彩：玫红 → 蓝紫，A 在右上、B 在左下
    PanelTab.COLOR -> BackdropSpec(
        angle = 135f,
        baseTop = Color(0xFF0C0810),
        baseBottom = Color(0xFF000000),
        colorA = Color(0x30FF4FA3),
        colorB = Color(0x304E6BFF),
        beamX = 0.50f,
        beamY = 0.50f,
        glows = listOf(
            GlowSpec(0.85f, 0.10f, 0.55f, Color(0x4AFF4FA3)),
            GlowSpec(0.15f, 0.90f, 0.55f, Color(0x444E6BFF)),
        ),
        blend = BlendMode.Screen,
        sheen = Color(0x0CFFFFFF),
        vignette = Color(0x48000000),
    )

    // 导入：青草绿 → 湖水青，A 在右下、B 在左上
    PanelTab.IMPORT -> BackdropSpec(
        angle = 225f,
        baseTop = Color(0xFF06100B),
        baseBottom = Color(0xFF000000),
        colorA = Color(0x2A6FE06B),
        colorB = Color(0x2A14C2C4),
        beamX = 0.50f,
        beamY = 0.50f,
        glows = listOf(
            GlowSpec(0.85f, 0.90f, 0.55f, Color(0x3E6FE06B)),
            GlowSpec(0.15f, 0.10f, 0.55f, Color(0x3A14C2C4)),
        ),
        blend = BlendMode.Screen,
        sheen = Color(0x0CFFFFFF),
        vignette = Color(0x48000000),
    )

    // 设置：天蓝 → 深钴蓝，A 在左下、B 在右上，颜色最收
    PanelTab.SETTINGS -> BackdropSpec(
        angle = 315f,
        baseTop = Color(0xFF080B12),
        baseBottom = Color(0xFF000000),
        colorA = Color(0x2678B4FF),
        colorB = Color(0x262B3A9E),
        beamX = 0.50f,
        beamY = 0.50f,
        glows = listOf(
            GlowSpec(0.15f, 0.90f, 0.55f, Color(0x4078B4FF)),
            GlowSpec(0.85f, 0.10f, 0.55f, Color(0x3A2B3A9E)),
        ),
        blend = BlendMode.Screen,
        sheen = Color(0x0CFFFFFF),
        vignette = Color(0x48000000),
    )
}

/** 浅色：底色压到接近纯白，用柔和的淡彩保持每个分页自己的色相。 */
private fun lightBackdropSpec(tab: PanelTab): BackdropSpec = when (tab) {
    PanelTab.MINE -> BackdropSpec(
        angle = 45f,
        baseTop = Color(0xFFFFFCF7),
        baseBottom = Color(0xFFF7F1F3),
        colorA = Color(0x33FFE2C0),
        colorB = Color(0x33FFD7DF),
        beamX = 0.50f,
        beamY = 0.50f,
        glows = listOf(
            GlowSpec(0.15f, 0.10f, 0.55f, Color(0x59FFE9CC)),
            GlowSpec(0.85f, 0.90f, 0.55f, Color(0x4DFFDDE4)),
        ),
        blend = BlendMode.Multiply,
        sheen = Color(0x00FFFFFF),
        vignette = Color(0x12000000),
    )

    PanelTab.COLOR -> BackdropSpec(
        angle = 135f,
        baseTop = Color(0xFFFFFAFE),
        baseBottom = Color(0xFFF3F4FB),
        colorA = Color(0x33FFDCEE),
        colorB = Color(0x33DCE5FF),
        beamX = 0.50f,
        beamY = 0.50f,
        glows = listOf(
            GlowSpec(0.85f, 0.10f, 0.55f, Color(0x59FFE3F2)),
            GlowSpec(0.15f, 0.90f, 0.55f, Color(0x4DE3EAFF)),
        ),
        blend = BlendMode.Multiply,
        sheen = Color(0x00FFFFFF),
        vignette = Color(0x12000000),
    )

    PanelTab.IMPORT -> BackdropSpec(
        angle = 225f,
        baseTop = Color(0xFFFBFFFC),
        baseBottom = Color(0xFFF2F8F4),
        colorA = Color(0x33DEF4DD),
        colorB = Color(0x33D8F4F4),
        beamX = 0.50f,
        beamY = 0.50f,
        glows = listOf(
            GlowSpec(0.85f, 0.90f, 0.55f, Color(0x59E6F8E4)),
            GlowSpec(0.15f, 0.10f, 0.55f, Color(0x4DE3F8F8)),
        ),
        blend = BlendMode.Multiply,
        sheen = Color(0x00FFFFFF),
        vignette = Color(0x12000000),
    )

    PanelTab.SETTINGS -> BackdropSpec(
        angle = 315f,
        baseTop = Color(0xFFFBFDFF),
        baseBottom = Color(0xFFF2F5FB),
        colorA = Color(0x33DEEAFF),
        colorB = Color(0x33E2E4FA),
        beamX = 0.50f,
        beamY = 0.50f,
        glows = listOf(
            GlowSpec(0.15f, 0.90f, 0.55f, Color(0x4DE6F0FF)),
            GlowSpec(0.85f, 0.10f, 0.55f, Color(0x4DEAEBFC)),
        ),
        blend = BlendMode.Multiply,
        sheen = Color(0x00FFFFFF),
        vignette = Color(0x12000000),
    )
}

@Composable
fun PanelBackdrop(
    tab: PanelTab,
    modifier: Modifier = Modifier,
) {
    val light = LucernaColors.isLight
    val spec = remember(tab, light) { backdropSpec(tab, light) }

    val angle = animateFloatAsState(
        targetValue = spec.angle,
        animationSpec = tween(durationMillis = AngleMillis, easing = FastOutSlowInEasing),
        label = "backdropAngle",
    )
    val baseTop = backdropColor(spec.baseTop, "backdropBaseTop")
    val baseBottom = backdropColor(spec.baseBottom, "backdropBaseBottom")
    val colorA = backdropColor(spec.colorA, "backdropColorA")
    val colorB = backdropColor(spec.colorB, "backdropColorB")
    val glow1X = backdropFloat(spec.glows[0].x, "glow1X")
    val glow1Y = backdropFloat(spec.glows[0].y, "glow1Y")
    val glow2X = backdropFloat(spec.glows[1].x, "glow2X")
    val glow2Y = backdropFloat(spec.glows[1].y, "glow2Y")
    val glow1Color = backdropColor(spec.glows[0].color, "glow1Color")
    val glow2Color = backdropColor(spec.glows[1].color, "glow2Color")

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                // 1. 深色底：每页带一点自己的色相
                drawRect(Brush.verticalGradient(listOf(baseTop.value, baseBottom.value)))

                // 2. 双色极光：A → B 沿角度方向铺开，两侧淡出，转任意角度都不会露出硬边
                val radians = Math.toRadians(angle.value.toDouble())
                val dirX = cos(radians).toFloat()
                val dirY = sin(radians).toFloat()
                val center = Offset(size.width * spec.beamX, size.height * spec.beamY)
                val span = abs(dirX) * size.width + abs(dirY) * size.height
                drawRect(
                    Brush.linearGradient(
                        0f to Color.Transparent,
                        0.12f to colorA.value,
                        0.88f to colorB.value,
                        1f to Color.Transparent,
                        start = Offset(center.x - dirX * span / 2f, center.y - dirY * span / 2f),
                        end = Offset(center.x + dirX * span / 2f, center.y + dirY * span / 2f),
                    ),
                    // 深色底上用 Screen 提亮；浅色底上用 Multiply 把淡彩压进白底
                    blendMode = spec.blend,
                )

                // 3. 两团柔光：与渐变同色系，位置在分页之间滑动
                drawGlow(glow1X.value, glow1Y.value, spec.glows[0].radius, glow1Color.value, spec.blend)
                drawGlow(glow2X.value, glow2Y.value, spec.glows[1].radius, glow2Color.value, spec.blend)

                // 4. 顶部一层薄高光 + 四周压暗，让内容浮在暗角之上
                drawRect(
                    Brush.verticalGradient(
                        0f to spec.sheen,
                        1f to Color.Transparent,
                        startY = 0f,
                        endY = size.height * 0.42f,
                    ),
                )
                drawRect(
                    Brush.radialGradient(
                        0.50f to Color.Transparent,
                        1f to spec.vignette,
                        center = Offset(size.width / 2f, size.height / 2f),
                        radius = max(size.width, size.height) * 0.78f,
                    ),
                )
            },
    )
}

@Composable
private fun backdropColor(
    target: Color,
    label: String,
): State<Color> = animateThemeColorAsState(
    targetValue = target,
    animationSpec = tween(durationMillis = ColorMillis, easing = FastOutSlowInEasing),
    label = label,
)

@Composable
private fun backdropFloat(
    target: Float,
    label: String,
): State<Float> = animateFloatAsState(
    targetValue = target,
    animationSpec = tween(durationMillis = GlowMillis, easing = FastOutSlowInEasing),
    label = label,
)

private fun DrawScope.drawGlow(
    x: Float,
    y: Float,
    radiusFraction: Float,
    color: Color,
    blend: BlendMode,
) {
    val center = Offset(size.width * x, size.height * y)
    val radius = max(size.width, size.height) * radiusFraction
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color, Color.Transparent),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
        blendMode = blend,
    )
}
