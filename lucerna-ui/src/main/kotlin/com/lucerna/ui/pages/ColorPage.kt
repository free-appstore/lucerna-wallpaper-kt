@file:OptIn(ExperimentalFoundationApi::class)

package com.lucerna.ui.pages

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.*
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lucerna.core.model.*
import com.lucerna.core.render.ColorRenderer
import com.lucerna.ui.components.*
import com.lucerna.ui.i18n.LocalStrings
import com.lucerna.ui.state.LucernaState
import com.lucerna.ui.theme.LucernaColors
import com.lucerna.ui.theme.LucernaMetrics
import com.lucerna.ui.theme.LucernaText
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.*
import kotlin.time.Duration.Companion.milliseconds

/** 颜色卡标题行的高度：右侧的色值输入框与进制切换都是 24dp。 */
private val CardHeaderHeight = 24.dp

/** 方向 / 阶数一行的高度：三行 30dp 的九宫格正好放得下，从颜色卡手里让出高度。 */
private val BottomRowHeight = 114.dp

/** 色彩页各区块之间的统一间距（预览 / 类型 / 编辑卡 / 方向行 / 按钮）：页内元素间距 8dp。 */
private val SectionGap = 8.dp

/** 「色彩」页：纯色 / 渐变 / 色阶编辑器。 */
@Composable
fun ColorPage(
    state: LucernaState,
) {
    val fill = state.colorDraft
    Column(Modifier.fillMaxSize()) {
        // 预览与类型选择固定在顶部，下面的编辑区正好铺满剩余高度
        ColorPreview(
            fill = fill,
            selectedIndex = state.selectedColorIndex,
            onSelectColor = { state.selectedColorIndex = it },
            onReveal = state::openRenders,
            onFillChange = state::updateColorDraft,
            onDeleteColor = state::removeSelectedColor,
            onInsertColor = state::insertColorAt,
        )
        Spacer(Modifier.height(SectionGap))

        ColorKindSlider(
            current = fill.kind,
            onSelect = { kind ->
                state.updateColorDraft(fill.copy(kind = kind).normalized())
            },
        )
        Spacer(Modifier.height(SectionGap))

        val withAngle = fill.kind.usesAngle
        ColorEditorCard(
            fill = fill,
            state = state,
            stretch = withAngle,
            modifier = if (withAngle) Modifier.weight(1f).fillMaxWidth() else Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(SectionGap))

        if (withAngle) {
            val withSteps = fill.kind == ColorKind.STEPS
            Row(
                modifier = Modifier.height(BottomRowHeight).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SectionGap),
            ) {
                DirectionCard(
                    fill = fill,
                    state = state,
                    modifier = Modifier.weight(2f).fillMaxHeight(),
                )
                if (withSteps) {
                    StepsCard(
                        fill = fill,
                        state = state,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
            Spacer(Modifier.height(SectionGap))
        } else {
            Spacer(Modifier.weight(1f))
        }

        Row(
            modifier = Modifier.fillMaxWidth().height(38.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val strings = LocalStrings.current
            if (state.colorEdit != null) {
                // 编辑已保存的色彩：只能取消或修改，不会新增条目
                GhostButton(
                    text = strings.cancel,
                    modifier = Modifier.weight(1f),
                    height = 38.dp,
                    onClick = state::cancelColorEdit,
                )
                Spacer(Modifier.width(SectionGap))
                PrimaryButton(
                    text = strings.modify,
                    modifier = Modifier.weight(1f),
                    onClick = state::finishColorEdit,
                )
            } else {
                RefreshButton(
                    onClick = {
                        // 只换编辑区里的配色，不改壁纸；要生效需再点右侧「添加并应用」
                        val next = state.colorDraft.randomized()
                        state.updateColorDraft(next)
                        state.selectedColorIndex = 0
                    },
                )
                Spacer(Modifier.width(SectionGap))
                ColorPreviewButton(
                    text = if (state.isColorPreviewing) strings.restore else strings.preview,
                    restoring = state.isColorPreviewing,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        if (state.isColorPreviewing) {
                            state.restoreColorPreview()
                        } else {
                            state.startColorPreview(fill)
                        }
                    },
                )
                Spacer(Modifier.width(SectionGap))
                PrimaryButton(
                    text = strings.addAndApply,
                    modifier = Modifier.weight(1f),
                    onClick = { state.addAndApplyColor(fill) },
                )
            }
        }
    }
}

/**
 * 色彩类型（纯色 / 渐变 / 色阶）：一条三格滑动条。
 *
 * 选中格是半透明黄底 + 2dp 黄边，滑块在类型之间平移，文字颜色跟着滑块过渡。
 */
@Composable
private fun ColorKindSlider(
    current: ColorKind,
    onSelect: (ColorKind) -> Unit,
) {
    val kinds = ColorKind.entries
    val strings = LocalStrings.current
    val shape = RoundedCornerShape(LucernaMetrics.SecondaryRadius)
    val progress by animateFloatAsState(
        targetValue = kinds.indexOf(current).coerceAtLeast(0).toFloat(),
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "colorKindIndicator",
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(LucernaMetrics.SecondaryHeight)
            .clip(shape)
            .background(LucernaColors.SurfaceSubtle)
            .border(1.dp, LucernaColors.Border, shape)
            .padding(2.dp),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val itemWidth = maxWidth / kinds.size
            Box(
                modifier = Modifier
                    .offset(x = itemWidth * progress)
                    .width(itemWidth)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(6.dp))
                    .background(LucernaColors.AccentSoft)
                    .border(1.dp, LucernaColors.Accent, RoundedCornerShape(6.dp)),
            )
            Row(Modifier.fillMaxSize()) {
                kinds.forEachIndexed { index, kind ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onSelect(kind) },
                        contentAlignment = Alignment.Center,
                    ) {
                        val distance = abs(progress - index).coerceIn(0f, 1f)
                        Text(
                            text = strings.colorKindLabel(kind),
                            fontSize = 11.sp,
                            fontWeight = if (kind == current) FontWeight.SemiBold else FontWeight.Normal,
                            color = lerp(LucernaColors.TextSecondary, LucernaColors.Accent, 1f - distance),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 左下角的随机配色按钮：38dp 正方形，与右侧主按钮同高；点击时图标转一整圈。
 *
 * 只随机编辑区里的配色，不直接改壁纸；壁纸要等用户点「添加并应用」。
 */
@Composable
private fun RefreshButton(
    onClick: () -> Unit,
) {
    val rotation = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val strings = LocalStrings.current
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(LucernaColors.SurfaceMuted)
            .border(1.dp, LucernaColors.Border, RoundedCornerShape(10.dp))
            .semantics { contentDescription = strings.randomColors }
            .clickable {
                onClick()
                scope.launch {
                    rotation.snapTo(0f)
                    rotation.animateTo(360f, tween(durationMillis = 420, easing = FastOutSlowInEasing))
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        RefreshGlyph(
            modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = rotation.value },
            color = LucernaColors.TextSecondary,
        )
    }
}

/**
 * 颜色预览 / 还原按钮：尺寸和右侧主按钮一致（同高、同权重）。
 *
 * 「预览」态和左侧刷新按钮一样是灰色底 + 灰边 + 灰字；
 * 「还原」态（[restoring]）是黄色线框 + 半透明黄底 + 黄字。
 */
@Composable
private fun ColorPreviewButton(
    text: String,
    restoring: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (restoring) LucernaColors.AccentSoft else LucernaColors.SurfaceMuted)
            .border(
                1.dp,
                if (restoring) LucernaColors.Accent else LucernaColors.Border,
                RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = LucernaText.button,
            color = if (restoring) LucernaColors.Accent else LucernaColors.TextSecondary,
        )
    }
}

/** 卡片标题：贴着 GlassCard 的 10dp 内边距，左上距离一致。 */
@Composable
private fun CardLabel(
    text: String,
) {
    Text(
        text = text,
        fontSize = 10.5.sp,
        color = LucernaColors.TextTertiary,
    )
}

/** 颜色槽、分量滑杆与色值输入；色块多了自动换行，加减固定在右侧。 */
@Composable
private fun ColorEditorCard(
    fill: ColorFill,
    state: LucernaState,
    stretch: Boolean,
    modifier: Modifier = Modifier,
) {
    val index = state.selectedColorIndex.coerceIn(0, fill.wellCount - 1)
    val current = fill.colorAt(index)
    val strings = LocalStrings.current
    var decimal by remember { mutableStateOf(false) }
    val applyColor: (Rgb) -> Unit = { rgb -> state.updateColorDraft(fill.withColor(index, rgb)) }
    // 选中色块后 Delete / Backspace 也能删色：焦点放在色块行上，
    // 它一直留在组合里，连续按删除键可以一路删到最小颜色数
    val wellListFocus = remember { FocusRequester() }

    GlassCard(
        modifier = modifier,
        padding = 10,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(CardHeaderHeight),
            verticalAlignment = Alignment.Top,
        ) {
            CardLabel(strings.color)
            Spacer(Modifier.weight(1f))
            if (decimal) {
                RgbInputs(
                    color = current,
                    onColor = applyColor,
                )
            } else {
                HexColorInput(
                    color = current,
                    onColor = applyColor,
                )
            }
            Spacer(Modifier.width(6.dp))
            NumberModeToggle(decimal = decimal) { decimal = it }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            FlowRow(
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(wellListFocus)
                    .focusable()
                    .onKeyEvent { event -> removeColorOnKey(event, state::removeSelectedColor) },
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                repeat(fill.wellCount) { wellIndex ->
                    ColorWell(
                        color = fill.colorAt(wellIndex),
                        selected = state.selectedColorIndex == wellIndex,
                        label = strings.colorWell(wellIndex + 1),
                        onClick = {
                            wellListFocus.requestFocus()
                            state.selectedColorIndex = wellIndex
                        },
                    )
                }
            }
            if (fill.kind != ColorKind.SOLID) {
                Spacer(Modifier.width(8.dp))
                SmallRoundButton(
                    enabled = fill.canAddColor(),
                    positive = true,
                ) {
                    state.updateColorDraft(fill.addingColor())
                    state.selectedColorIndex = fill.colors.size
                }
                Spacer(Modifier.width(4.dp))
                SmallRoundButton(
                    enabled = fill.canRemoveColor(),
                    positive = false,
                    onClick = { state.removeSelectedColor() },
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        // 滑杆本身是渐变：R 条从「G、B 不变、R=0」到「R=1」，G / B 同理
        Column(
            modifier = (if (stretch) Modifier.weight(1f) else Modifier).fillMaxWidth(),
            verticalArrangement = if (stretch) Arrangement.SpaceEvenly else Arrangement.spacedBy(6.dp),
        ) {
            ColorComponentSlider(
                label = "R",
                value = current.r,
                tint = Color(0xFFFF6B6B),
                gradient = listOf(Color(0f, current.g, current.b), Color(1f, current.g, current.b)),
                modifier = Modifier.height(24.dp),
            ) { value -> applyColor(current.copy(r = value)) }
            ColorComponentSlider(
                label = "G",
                value = current.g,
                tint = Color(0xFF7EDB95),
                gradient = listOf(Color(current.r, 0f, current.b), Color(current.r, 1f, current.b)),
                modifier = Modifier.height(24.dp),
            ) { value -> applyColor(current.copy(g = value)) }
            ColorComponentSlider(
                label = "B",
                value = current.b,
                tint = Color(0xFF6BA8FF),
                gradient = listOf(Color(current.r, current.g, 0f), Color(current.r, current.g, 1f)),
                modifier = Modifier.height(24.dp),
            ) { value -> applyColor(current.copy(b = value)) }
        }
    }
}

/** 十六进制 / 十进制切换。 */
@Composable
private fun NumberModeToggle(
    decimal: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val strings = LocalStrings.current
    Row(
        modifier = Modifier
            .height(24.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(LucernaColors.SurfaceSubtle)
            .border(1.dp, LucernaColors.Border, RoundedCornerShape(6.dp))
            .padding(2.dp),
    ) {
        ModeSegment(
            text = strings.hexMode,
            selected = !decimal,
        ) { onChange(false) }
        ModeSegment(
            text = strings.decimalMode,
            selected = decimal,
        ) { onChange(true) }
    }
}

@Composable
private fun ModeSegment(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(4.dp))
            .background(if (selected) LucernaColors.AccentSoft else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 8.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) LucernaColors.Accent else LucernaColors.TextTertiary,
        )
    }
}

/** #FFFFFF：'#' 是前置文本，只有 6 位十六进制可输入。 */
@Composable
private fun HexColorInput(
    color: Rgb,
    onColor: (Rgb) -> Unit,
) {
    val currentHex = color.toHex().removePrefix("#")
    val textState = rememberTextFieldState(currentHex)
    var focused by remember { mutableStateOf(false) }
    val latestColor by rememberUpdatedState(color)
    val latestOnColor by rememberUpdatedState(onColor)
    LaunchedEffect(currentHex) {
        if (!focused) textState.setTextAndPlaceCursorAtEnd(currentHex)
    }
    // 输满 6 位立即上色。跟当前色值相同的输入不回写：hex 精度低于内部色值，
    // 回写会把打开颜色页时的高精度颜色按取整后的色值覆盖掉
    LaunchedEffect(textState) {
        snapshotFlow { textState.text.toString() }
            .collect { hex ->
                if (hex.length == 6 && hex != latestColor.toHex().removePrefix("#")) {
                    Rgb.parseHex(hex)?.let(latestOnColor)
                }
            }
    }
    Row(
        modifier = Modifier
            .width(104.dp)
            .height(24.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(LucernaColors.SurfaceMuted)
            .border(
                1.dp,
                if (focused) LucernaColors.Accent.copy(alpha = 0.65f) else LucernaColors.Border,
                RoundedCornerShape(7.dp),
            )
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "#",
            fontSize = 12.sp,
            color = LucernaColors.TextTertiary,
        )
        Spacer(Modifier.width(3.dp))
        BasicTextField(
            state = textState,
            inputTransformation = InputTransformation.byValue { _, proposed ->
                proposed
                    .filter { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }
                    .take(6)
                    .toString()
                    .uppercase()
            },
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = TextStyle(fontSize = 12.5.sp, color = LucernaColors.TextPrimary),
            cursorBrush = SolidColor(LucernaColors.Accent),
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { focus ->
                    focused = focus.isFocused
                    if (!focus.isFocused) {
                        val text = textState.text.toString()
                        // 输入框里的值本来就是当前颜色时不要再写回：打开颜色页的第一次
                        // 失焦会把非 8 位精度的颜色按取整后的色值覆盖掉
                        if (text.length == 6) {
                            if (text != currentHex) Rgb.parseHex(text)?.let(onColor)
                        } else {
                            textState.setTextAndPlaceCursorAtEnd(currentHex)
                        }
                    }
                },
        )
    }
}

/** 十进制模式：R / G / B 三个 0–255 输入框，支持上下方向键。 */
@Composable
private fun RgbInputs(
    color: Rgb,
    onColor: (Rgb) -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RgbChannelInput(
            label = "R",
            value = (color.r * 255f).roundToInt(),
            tint = Color(0xFFFF6B6B),
        ) { value ->
            onColor(color.copy(r = value / 255f))
        }
        RgbChannelInput(
            label = "G",
            value = (color.g * 255f).roundToInt(),
            tint = Color(0xFF7EDB95),
        ) { value ->
            onColor(color.copy(g = value / 255f))
        }
        RgbChannelInput(
            label = "B",
            value = (color.b * 255f).roundToInt(),
            tint = Color(0xFF6BA8FF),
        ) { value ->
            onColor(color.copy(b = value / 255f))
        }
    }
}

@Composable
private fun RgbChannelInput(
    label: String,
    value: Int,
    tint: Color,
    onValue: (Int) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            fontSize = 9.5.sp,
            color = tint,
            modifier = Modifier.width(10.dp),
        )
        NumericField(
            value = value,
            min = 0,
            max = 255,
            modifier = Modifier.width(42.dp),
            fontSize = 12.sp,
            fieldHeight = 24.dp,
            onValue = onValue,
        )
    }
}

/**
 * 九宫格里的 8 个方向，按 3×3 预先分行（中心留一个圆点）；
 * 角度必须与 [ColorFill.DIRECTIONS] 一致。
 */
private val DirectionRows: List<List<Pair<String?, Float>>> = listOf(
    listOf("↖" to 225f, "↑" to 270f, "↗" to 315f),
    listOf("←" to 180f, null to 0f, "→" to 0f),
    listOf("↙" to 135f, "↓" to 90f, "↘" to 45f),
)

/** 角度圆盘 + 读数 + 右侧 3x3 方向键；九宫格上下左右各留 10dp，与卡片等高。 */
@Composable
private fun DirectionCard(
    fill: ColorFill,
    state: LucernaState,
    modifier: Modifier = Modifier,
) {
    GlassCard(
        modifier = modifier,
        padding = 10,
    ) {
        val strings = LocalStrings.current
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxHeight()) {
                // 与颜色 / 阶数相同：label 距卡片左、上都是 10dp
                CardLabel(strings.angle)
                Spacer(Modifier.height(4.dp))
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AngleDial(angle = fill.angle) { angle ->
                            state.updateColorDraft(fill.copy(angle = angle.toFloat()))
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "${fill.angle.roundToInt().mod(360)}°",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = LucernaColors.Accent,
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.align(Alignment.CenterEnd),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                DirectionRows.forEach { rowCells ->
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        rowCells.forEach { [label, angle] ->
                            DirectionCell(
                                label = label,
                                angle = angle,
                                fill = fill,
                                state = state,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 九宫格里的一个方形方向键；label 为 null 时是中心圆点。 */
@Composable
private fun DirectionCell(
    label: String?,
    angle: Float,
    fill: ColorFill,
    state: LucernaState,
) {
    if (label == null) {
        Box(
            modifier = Modifier.size(30.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(LucernaColors.BorderStrong))
        }
        return
    }
    val selected = fill.angle.roundToInt().mod(360) == angle.roundToInt()
    Box(
        modifier = Modifier
            .size(30.dp)
            // clip 与 border 用同一个 6dp 圆角，选中时四个角不会被切掉
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) LucernaColors.AccentSoft else LucernaColors.SurfaceSubtle)
            .border(
                1.dp,
                if (selected) LucernaColors.Accent.copy(alpha = 0.65f) else LucernaColors.Border,
                RoundedCornerShape(6.dp),
            )
            .clickable { state.updateColorDraft(fill.copy(angle = angle)) },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) LucernaColors.Accent else LucernaColors.TextSecondary,
        )
    }
}

/** 色阶阶数：标题与方向对齐，数量居中并可点按 / 长按调节，右下角提示可用区间。 */
@Composable
private fun StepsCard(
    fill: ColorFill,
    state: LucernaState,
    modifier: Modifier = Modifier,
) {
    val minSteps = fill.colors.size.coerceIn(ColorFill.MIN_STEPS, ColorFill.MAX_STEPS)
    val strings = LocalStrings.current
    GlassCard(
        modifier = modifier,
        padding = 10,
    ) {
        Column(Modifier.fillMaxSize()) {
            // 与颜色 / 角度相同：label 距卡片左、上都是 10dp
            CardLabel(strings.stepsLabel)
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NumericField(
                        value = fill.steps,
                        min = minSteps,
                        max = ColorFill.MAX_STEPS,
                        modifier = Modifier.weight(1f),
                        fontSize = 13.sp,
                        fieldHeight = 28.dp,
                        onValue = { steps -> state.updateColorDraft(fill.copy(steps = steps).normalized()) },
                    )
                    Spacer(Modifier.width(4.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        StepperButton(
                            enabled = fill.steps < ColorFill.MAX_STEPS,
                            up = true,
                            description = strings.increaseSteps,
                        ) {
                            val draft = state.colorDraft
                            state.updateColorDraft(draft.copy(steps = draft.steps + 1).normalized())
                        }
                        StepperButton(
                            enabled = fill.steps > minSteps,
                            up = false,
                            description = strings.decreaseSteps,
                        ) {
                            val draft = state.colorDraft
                            state.updateColorDraft(draft.copy(steps = draft.steps - 1).normalized())
                        }
                    }
                }
            }
            // 颜色多到 20 个时区间只剩一个值，直接显示 20 阶
            val rangeHint = strings.stepsRange(minSteps, ColorFill.MAX_STEPS)
            Text(
                text = rangeHint,
                fontSize = 9.sp,
                color = LucernaColors.TextTertiary,
                modifier = Modifier.align(Alignment.End),
            )
        }
    }
}

/** 上下小按钮：点一下走一格，按住后每 60ms 连续走。 */
@Composable
private fun StepperButton(
    enabled: Boolean,
    up: Boolean,
    description: String,
    onStep: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val step by rememberUpdatedState(onStep)
    val tint = if (enabled) LucernaColors.TextSecondary else LucernaColors.TextTertiary
    Box(
        modifier = Modifier
            .size(14.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(LucernaColors.ControlSurface)
            .border(1.dp, LucernaColors.Border, RoundedCornerShape(4.dp))
            .semantics { contentDescription = description }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown().consume()
                    step()
                    val repeat = scope.launch {
                        delay(400.milliseconds)
                        while (true) {
                            step()
                            delay(60.milliseconds)
                        }
                    }
                    waitForUpOrCancellation()
                    repeat.cancel()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(6.dp)) {
            val path = Path().apply {
                if (up) {
                    moveTo(0f, size.height)
                    lineTo(size.width / 2f, 0f)
                    lineTo(size.width, size.height)
                } else {
                    moveTo(0f, 0f)
                    lineTo(size.width / 2f, size.height)
                    lineTo(size.width, 0f)
                }
                close()
            }
            drawPath(path, tint)
        }
    }
}

/** 数字输入框：只收数字，上下方向键加 / 减，失焦时夹到范围内。 */
@Composable
private fun NumericField(
    value: Int,
    min: Int,
    max: Int,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 12.sp,
    fieldHeight: Dp = 24.dp,
    onValue: (Int) -> Unit,
) {
    val maxDigits = max.toString().length
    val textState = rememberTextFieldState(value.toString())
    var focused by remember { mutableStateOf(false) }
    val latestOnValue by rememberUpdatedState(onValue)
    // 值变化（上下按钮、增删颜色、载入其它色彩）就同步显示；
    // 点击按钮不会让输入框失焦，所以这里不能用 focused 做条件
    LaunchedEffect(value) {
        val expected = value.toString()
        if (textState.text.toString() != expected) textState.setTextAndPlaceCursorAtEnd(expected)
    }
    // 输入合法数字就上抛；drop(1) 跳过订阅时的初始值（= 当前值，不需要回写）
    LaunchedEffect(textState) {
        snapshotFlow { textState.text.toString() }
            .drop(1)
            .collect { text ->
                text.toIntOrNull()?.let { parsed -> if (parsed in min..max) latestOnValue(parsed) }
            }
    }

    Box(
        modifier = modifier
            .height(fieldHeight)
            .clip(RoundedCornerShape(8.dp))
            .background(LucernaColors.SurfaceMuted)
            .border(
                1.dp,
                if (focused) LucernaColors.Accent.copy(alpha = 0.65f) else LucernaColors.Border,
                RoundedCornerShape(8.dp),
            )
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicTextField(
            state = textState,
            inputTransformation = InputTransformation.byValue { _, proposed ->
                proposed.filter { it.isDigit() }.take(maxDigits)
            },
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = TextStyle(fontSize = fontSize, color = LucernaColors.TextPrimary, textAlign = TextAlign.Center),
            cursorBrush = SolidColor(LucernaColors.Accent),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focus ->
                    focused = focus.isFocused
                    if (!focus.isFocused) {
                        val clamped = (textState.text.toString().toIntOrNull() ?: value).coerceIn(min, max)
                        textState.setTextAndPlaceCursorAtEnd(clamped.toString())
                        onValue(clamped)
                    }
                }
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val delta = when (event.key) {
                        Key.DirectionUp -> 1
                        Key.DirectionDown -> -1
                        else -> 0
                    }
                    if (delta == 0) return@onPreviewKeyEvent false
                    val next = (textState.text.toString().toIntOrNull() ?: value) + delta
                    if (next in min..max) {
                        textState.setTextAndPlaceCursorAtEnd(next.toString())
                        onValue(next)
                    }
                    true
                },
        )
    }
}

@Composable
private fun ColorPreview(
    fill: ColorFill,
    selectedIndex: Int,
    onSelectColor: (Int) -> Unit,
    onReveal: () -> Unit,
    onFillChange: (ColorFill) -> Unit,
    onDeleteColor: () -> Boolean,
    onInsertColor: (Float) -> Unit,
) {
    val bitmap = remember(fill) {
        ColorRenderer.render(fill, 720, 405).toComposeImageBitmap()
    }
    val strings = LocalStrings.current
    val menuState = remember { ContextMenuState() }
    ContextMenuArea(
        items = { listOf(ContextMenuItem(strings.openFileLocation) { onReveal() }) },
        state = menuState,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, LucernaColors.Border, RoundedCornerShape(12.dp)),
        ) {
            Image(
                bitmap = bitmap,
                contentDescription = strings.colorPreview,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Text(
                text = strings.colorSummary(fill),
                fontSize = 9.5.sp,
                color = Color.White.copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0x66000000))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            )
            // 渐变 / 色阶：两端的色点拖动控制角度，中间色点调整位置；
            // 空白处拖动也可以直接旋转方向
            if (fill.kind.usesAngle) {
                GradientHandles(
                    fill = fill,
                    selectedIndex = selectedIndex,
                    onSelectColor = onSelectColor,
                    onFillChange = onFillChange,
                    onDeleteColor = onDeleteColor,
                    onInsertColor = onInsertColor,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/**
 * 预览上的直接操作层。
 *
 * 两端的色点用来旋转渐变方向，中间色点沿渐变轴移动位置；拖动空白处也会旋转方向。
 * 渐变轴会裁到预览可见范围内：渐变线本来为了铺满画面会伸到预览外，不裁的话
 * 两端的颜色会看不见，也就没法抓住它们控制角度。
 *
 * 点中某个色点后预览会拿走焦点，此时 Delete / Backspace 删除选中的颜色
 * （不够删时不动，见 [LucernaState.removeSelectedColor]）；
 * 点在线条上（不拖动）则在该位置插一个颜色，颜色取那个位置原本显示的颜色。
 */
@Composable
private fun GradientHandles(
    fill: ColorFill,
    selectedIndex: Int,
    onSelectColor: (Int) -> Unit,
    onFillChange: (ColorFill) -> Unit,
    onDeleteColor: () -> Boolean,
    onInsertColor: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestFill by rememberUpdatedState(fill)
    val latestOnSelect by rememberUpdatedState(onSelectColor)
    val latestOnFill by rememberUpdatedState(onFillChange)
    val latestOnInsert by rememberUpdatedState(onInsertColor)
    // 焦点落在预览上：色点被选中后直接按 Delete / Backspace 就能删色
    val handlesFocus = remember { FocusRequester() }
    val handleRadius = 7.dp
    val hitRadius = 16.dp
    val handleInset = 11.dp
    // 判定「点在线条上」的距离：比色点的命中半径小，靠近色点时仍然是选色点
    val lineHitRadius = 8.dp
    val handleAccent = LucernaColors.Accent

    Canvas(
        modifier = modifier
            .focusRequester(handlesFocus)
            .focusable()
            .onKeyEvent { event -> removeColorOnKey(event, onDeleteColor) }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // 右键留给预览的「打开文件位置」上下文菜单
                    if (!currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
                    val canvasSize = Size(size.width.toFloat(), size.height.toFloat())
                    val inset = handleInset.toPx()
                    // 手势内用工作副本连续修改：越过邻居重排后索引会变，
                    // 不能等重组回写 latestFill，否则快速拖动时可能移动错颜色
                    val fillAtPress = latestFill
                    val hit = handleIndexAt(down.position, canvasSize, fillAtPress, hitRadius.toPx(), inset)
                    if (hit == null) {
                        // 按在线条上：松开时还没拖动就是在那个位置加一个颜色；
                        // 线条之外的空白只有拖动才旋转方向，单击不做事
                        val linePosition = lineFractionAt(
                            position = down.position,
                            size = canvasSize,
                            fill = fillAtPress,
                            tolerance = lineHitRadius.toPx(),
                            inset = inset,
                        )
                        // 移动超过手势阈值后才旋转，避免点击预览时角度乱跳
                        val change = awaitTouchSlopOrCancellation(down.id) { move, _ -> move.consume() }
                        if (change == null) {
                            if (linePosition != null) {
                                down.consume()
                                handlesFocus.requestFocus()
                                latestOnInsert(linePosition)
                            }
                            return@awaitEachGesture
                        }
                        var working = fillAtPress.copy(angle = gradientAngleAt(change.position, canvasSize))
                        latestOnFill(working)
                        drag(change.id) { move ->
                            move.consume()
                            working = working.copy(angle = gradientAngleAt(move.position, canvasSize))
                            latestOnFill(working)
                        }
                    } else {
                        down.consume()
                        // 点中色点就是「选中这个颜色」：把焦点从色值输入框挪到预览上，
                        // 这样紧接着按 Delete / Backspace 删的是它，而不是文本框里的字
                        handlesFocus.requestFocus()
                        latestOnSelect(hit)
                        val endpointFlip = when (hit) {
                            0 -> 180f
                            fillAtPress.colors.lastIndex -> 0f
                            else -> null
                        }
                        if (endpointFlip != null) {
                            // 两端的色点控制角度：和空白拖动一样等手势阈值，
                            // 按住不放只是选中颜色，不会因为按偏一点就转动。
                            val change = awaitTouchSlopOrCancellation(down.id) { move, _ -> move.consume() }
                                ?: return@awaitEachGesture
                            var working = fillAtPress.copy(
                                angle = pointerAngle(change.position, canvasSize, endpointFlip),
                            )
                            latestOnFill(working)
                            drag(change.id) { move ->
                                move.consume()
                                working = working.copy(
                                    angle = pointerAngle(move.position, canvasSize, endpointFlip),
                                )
                                latestOnFill(working)
                            }
                        } else {
                            var dragIndex: Int = hit
                            var working = fillAtPress
                            drag(down.id) { move ->
                                move.consume()
                                val moved = working.moveStop(
                                    index = dragIndex,
                                    position = axisFraction(move.position, canvasSize, working.angle, inset),
                                )
                                working = moved.fill
                                dragIndex = moved.index
                                latestOnSelect(dragIndex)
                                latestOnFill(working)
                            }
                        }
                    }
                }
            },
    ) {
        val [start, end] = gradientAxis(fill.angle, size, handleInset.toPx())
        val axis = end - start
        val length = axis.getDistance()
        if (length > 1f) {
            val unit = axis / length
            val normal = Offset(-unit.y, unit.x)
            val wing = 6.dp.toPx()
            val back = end - unit * wing
            val lineColor = Color.White.copy(alpha = 0.5f)
            drawLine(lineColor, start, end, strokeWidth = 1.dp.toPx())
            drawLine(lineColor, end, back + normal * (wing * 0.6f), strokeWidth = 1.dp.toPx())
            drawLine(lineColor, end, back - normal * (wing * 0.6f), strokeWidth = 1.dp.toPx())
        }
        val positions = fill.stopPositions()
        positions.forEachIndexed { index, position ->
            val center = start + (end - start) * position
            val rgb = fill.colorAt(index)
            val selected = index == selectedIndex
            val radius = handleRadius.toPx()
            drawCircle(
                color = Color.Black.copy(alpha = 0.35f),
                radius = radius + 1.5.dp.toPx(),
                center = center,
            )
            drawCircle(
                color = Color.White,
                radius = radius + if (selected) 1.5.dp.toPx() else 0.5.dp.toPx(),
                center = center,
            )
            drawCircle(
                color = Color(rgb.r, rgb.g, rgb.b),
                radius = radius - 2.dp.toPx(),
                center = center,
            )
            if (selected) {
                drawCircle(
                    color = handleAccent,
                    radius = radius + 3.dp.toPx(),
                    center = center,
                    style = Stroke(1.5.dp.toPx()),
                )
            }
        }
    }
}

/**
 * 渐变轴（画布坐标），裁到预览内缩 [inset] 像素的矩形里。
 *
 * [gradientEndpoints] 为了让渐变铺满画面，端点可能落在矩形外（斜角时常见）。
 * 直接按那些端点画色点会让两端的颜色跑出预览看不见；这里取渐变线与内缩矩形的
 * 两个交点，方向不变，但所有色点（包括两端）都能显示在预览里。
 */
internal fun gradientAxis(angle: Float, size: Size, inset: Float): Pair<Offset, Offset> {
    val [start, end] = gradientEndpoints(angle, size.width / size.height.coerceAtLeast(1f))
    val startPx = Offset(start.x * size.width, start.y * size.height)
    val endPx = Offset(end.x * size.width, end.y * size.height)
    val axis = endPx - startPx
    if (axis.getDistance() <= 0.001f) return startPx to endPx

    val right = size.width - inset
    val bottom = size.height - inset
    if (right <= inset || bottom <= inset) return startPx to endPx

    val intersections = ArrayList<Float>(4)
    fun addIfInside(t: Float, x: Float, y: Float) {
        if (x >= inset - 0.01f && x <= right + 0.01f && y >= inset - 0.01f && y <= bottom + 0.01f) {
            intersections += t
        }
    }
    // 与内缩矩形的四条边求交；只保留交点落在对应边范围内的 t
    if (abs(axis.x) > 0.0001f) {
        val txLeft = (inset - startPx.x) / axis.x
        addIfInside(txLeft, inset, startPx.y + axis.y * txLeft)
        val txRight = (right - startPx.x) / axis.x
        addIfInside(txRight, right, startPx.y + axis.y * txRight)
    }
    if (abs(axis.y) > 0.0001f) {
        val tyTop = (inset - startPx.y) / axis.y
        addIfInside(tyTop, startPx.x + axis.x * tyTop, inset)
        val tyBottom = (bottom - startPx.y) / axis.y
        addIfInside(tyBottom, startPx.x + axis.x * tyBottom, bottom)
    }
    if (intersections.isEmpty()) return startPx to endPx
    val tStart = intersections.min()
    val tEnd = intersections.max()
    return (startPx + axis * tStart) to (startPx + axis * tEnd)
}

/** 指针相对预览中心的角度；拖动起点色点时翻转 180°，让被拖的色点始终跟着指针。 */
private fun pointerAngle(position: Offset, size: Size, flip: Float): Float =
    (gradientAngleAt(position, size) + flip).mod(360f)

/** 指针在渐变轴上的位置（0..1）。 */
private fun axisFraction(position: Offset, size: Size, angle: Float, inset: Float): Float {
    val [start, end] = gradientAxis(angle, size, inset)
    val axis = end - start
    val lengthSquared = axis.x * axis.x + axis.y * axis.y
    if (lengthSquared <= 0.001f) return 0f
    val relative = position - start
    val projected = (relative.x * axis.x + relative.y * axis.y) / lengthSquared
    return projected.coerceIn(0f, 1f)
}

/**
 * 点是否落在渐变轴（画出来的那段线条）附近；是的话返回它在轴上的位置（0..1）。
 *
 * 和 [axisFraction] 不同：线段两端之外不算点中，且偏离线条超过 [tolerance] 像素
 * 也不算。单击线条会在返回的位置插一个颜色。
 */
internal fun lineFractionAt(
    position: Offset,
    size: Size,
    fill: ColorFill,
    tolerance: Float,
    inset: Float,
): Float? {
    val [start, end] = gradientAxis(fill.angle, size, inset)
    val axis = end - start
    val lengthSquared = axis.x * axis.x + axis.y * axis.y
    if (lengthSquared <= 0.001f) return null
    val relative = position - start
    val projected = (relative.x * axis.x + relative.y * axis.y) / lengthSquared
    if (projected !in 0f..1f) return null
    val closest = start + axis * projected
    if ((position - closest).getDistance() > tolerance) return null
    return projected
}

/** 以预览中心为起点、指向指针的角度，0° 向右，顺时针增长。 */
private fun gradientAngleAt(position: Offset, size: Size): Float {
    val radians = atan2(
        (position.y - size.height / 2f).toDouble(),
        (position.x - size.width / 2f).toDouble(),
    )
    return Math.toDegrees(radians).toFloat().mod(360f)
}

/** 距离指针最近的色点下标；超出 [hitRadius] 返回 null。 */
private fun handleIndexAt(
    position: Offset,
    size: Size,
    fill: ColorFill,
    hitRadius: Float,
    inset: Float,
): Int? {
    val [start, end] = gradientAxis(fill.angle, size, inset)
    var bestIndex: Int? = null
    var bestDistance = hitRadius
    fill.stopPositions().forEachIndexed { index, t ->
        val center = start + (end - start) * t
        val distance = (position - center).getDistance()
        if (distance <= bestDistance) {
            bestDistance = distance
            bestIndex = index
        }
    }
    return bestIndex
}

/**
 * Delete / Backspace 删除当前选中的颜色（预览色点、颜色色块共用）。
 *
 * 返回 true 表示这次按键处理掉了（真的删了一个颜色）；颜色已经到下限时返回 false，
 * 让事件继续往下传，避免在没有可删颜色时把按键吞掉。
 */
private fun removeColorOnKey(
    event: KeyEvent,
    remove: () -> Boolean,
): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    if (event.key != Key.Delete && event.key != Key.Backspace) return false
    return remove()
}

@Composable
private fun ColorWell(
    color: Rgb,
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(Color(color.r, color.g, color.b))
            .border(
                if (selected) 2.dp else 1.dp,
                if (selected) Color.White else LucernaColors.BorderStrong,
                CircleShape,
            )
            .semantics { contentDescription = label }
            .clickable(onClick = onClick),
    )
}

@Composable
private fun SmallRoundButton(
    enabled: Boolean,
    positive: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(LucernaColors.ControlSurface)
            .border(1.dp, LucernaColors.Border, CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val tint = if (enabled) LucernaColors.TextSecondary else LucernaColors.TextTertiary
        if (positive) PlusGlyph(
            modifier = Modifier.size(8.dp),
            color = tint,
        )
        else MinusGlyph(
            modifier = Modifier.size(8.dp),
            color = tint,
        )
    }
}

/** 系统 Slider 的拇指与轨道尺寸（M3）：轨道 16dp、拇指 4dp 宽、四周 6dp 间距。 */
private val TrackHeight = 16.dp
private val TrackThumbWidth = 4.dp
private val TrackThumbGap = 6.dp

/** 用系统 Slider 的样式，只把轨道换成渐变。 */
@Composable
private fun ColorComponentSlider(
    label: String,
    value: Float,
    tint: Color,
    gradient: List<Color>,
    modifier: Modifier = Modifier,
    onChange: (Float) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val sliderDescription = LocalStrings.current.componentSlider(label)
    val sliderColors = SliderDefaults.colors(
        thumbColor = LucernaColors.Accent,
        activeTrackColor = Color.Transparent,
        inactiveTrackColor = Color.Transparent,
        activeTickColor = Color.Transparent,
        inactiveTickColor = Color.Transparent,
    )
    val fraction = value.coerceIn(0f, 1f)
    // M3 1.13 起 value 版本的 Slider 已废弃（也不再接受自定义 thumb/track），
    // 统一走 SliderState：外部色值变化时同步回 state。
    val sliderState = rememberSliderState(value = fraction, trackRange = 0f..1f)
    sliderState.value = fraction

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = tint,
            modifier = Modifier.width(14.dp),
        )
        Slider(
            state = sliderState,
            onValueChange = onChange,
            colors = sliderColors,
            interactionSource = interactionSource,
            thumb = {
                SliderDefaults.Thumb(
                    interactionSource = interactionSource,
                    colors = sliderColors,
                    enabled = true,
                )
            },
            track = {
                GradientTrack(
                    fraction = fraction,
                    gradient = gradient,
                )
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .semantics { contentDescription = sliderDescription },
        )
        Text(
            text = "${(fraction * 255).roundToInt()}",
            fontSize = 9.5.sp,
            color = LucernaColors.TextTertiary,
            textAlign = TextAlign.End,
            modifier = Modifier.width(26.dp),
        )
    }
}

/**
 * 与 SliderDefaults.Track 相同的几何：16dp 高的圆角轨道、拇指两侧各留 8dp 缺口、
 * 末端一个 4dp 的停靠点；区别只是轨道填充用渐变。
 */
@Composable
private fun GradientTrack(
    fraction: Float,
    gradient: List<Color>,
) {
    Canvas(Modifier.fillMaxWidth().height(TrackHeight)) {
        val height = size.height
        val outerCorner = height / 2f
        val innerCorner = 2.dp.toPx()
        val halfGap = TrackThumbWidth.toPx() / 2f + TrackThumbGap.toPx()
        val valueX = size.width * fraction.coerceIn(0f, 1f)
        val brush = Brush.horizontalGradient(gradient, startX = 0f, endX = size.width)

        val activeEnd = valueX - halfGap
        if (activeEnd > 0f) {
            drawTrackPart(
                brush,
                start = 0f,
                end = activeEnd,
                height = height,
                startCorner = outerCorner,
                endCorner = innerCorner
            )
        }
        val inactiveStart = valueX + halfGap
        if (inactiveStart < size.width) {
            drawTrackPart(
                brush,
                start = inactiveStart,
                end = size.width,
                height = height,
                startCorner = innerCorner,
                endCorner = outerCorner
            )
        }
        // 轨道末端的停靠点，和默认 Slider 一样距端点 8dp
        drawCircle(
            color = Color.White.copy(alpha = 0.6f),
            radius = 2.dp.toPx(),
            center = Offset(size.width - outerCorner, height / 2f),
        )
    }
}

private fun DrawScope.drawTrackPart(
    brush: Brush,
    start: Float,
    end: Float,
    height: Float,
    startCorner: Float,
    endCorner: Float,
) {
    val path = Path().apply {
        addRoundRect(
            RoundRect(
                rect = Rect(Offset(start, 0f), Size(end - start, height)),
                topLeft = CornerRadius(startCorner),
                topRight = CornerRadius(endCorner),
                bottomRight = CornerRadius(endCorner),
                bottomLeft = CornerRadius(startCorner),
            ),
        )
    }
    drawPath(path, brush)
}

/** 可拖动的方向圆盘，0° 指向右侧，顺时针增长。 */
@Composable
private fun AngleDial(
    angle: Float,
    onChange: (Int) -> Unit,
) {
    val onAngle by rememberUpdatedState(onChange)
    // Canvas 的 draw 作用域不是 composable：先把随主题变化的颜色读出来
    val dialFill = LucernaColors.SurfaceMuted
    val dialStroke = LucernaColors.BorderStrong
    val dialAccent = LucernaColors.Accent
    val dialCenter = LucernaColors.PanelTop
    Canvas(
        modifier = Modifier
            .size(58.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onAngle(offset.toAngle(size.width, size.height))
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    onAngle(change.position.toAngle(size.width, size.height))
                }
            },
    ) {
        val radius = size.minDimension / 2f
        val center = Offset(radius, radius)
        drawCircle(color = dialFill, radius = radius)
        drawCircle(color = dialStroke, radius = radius, style = Stroke(1f))
        // 刻度
        repeat(12) { index ->
            val theta = index * 30.0 * PI / 180.0
            val inner = radius * 0.78f
            val outer = radius * 0.9f
            drawLine(
                color = dialStroke,
                start = Offset(center.x + (cos(theta) * inner).toFloat(), center.y + (sin(theta) * inner).toFloat()),
                end = Offset(center.x + (cos(theta) * outer).toFloat(), center.y + (sin(theta) * outer).toFloat()),
                strokeWidth = 1.2f,
            )
        }
        val theta = Math.toRadians(angle.roundToInt().mod(360).toDouble())
        val tip = Offset(
            center.x + (cos(theta) * radius * 0.66).toFloat(),
            center.y + (sin(theta) * radius * 0.66).toFloat(),
        )
        drawLine(
            color = dialAccent,
            start = center,
            end = tip,
            strokeWidth = 2.4f,
            cap = StrokeCap.Round,
        )
        drawCircle(color = dialAccent, radius = radius * 0.13f, center = tip)
        drawCircle(color = dialCenter, radius = radius * 0.09f, center = center)
    }
}

private fun Offset.toAngle(width: Int, height: Int): Int {
    val cx = width / 2f
    val cy = height / 2f
    val degrees = Math.toDegrees(atan2(y - cy, x - cx).toDouble()).toInt()
    return degrees.mod(360)
}
