package com.lucerna.ui.panel

import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lucerna.core.AppInfo
import com.lucerna.ui.components.FireflyLogo
import com.lucerna.ui.components.PowerGlyph
import com.lucerna.ui.components.RefreshGlyph
import com.lucerna.ui.i18n.LocalStrings
import com.lucerna.ui.pages.ColorPage
import com.lucerna.ui.pages.ImportPage
import com.lucerna.ui.pages.MinePage
import com.lucerna.ui.pages.SettingsPage
import com.lucerna.ui.state.LucernaState
import com.lucerna.ui.state.PanelTab
import com.lucerna.ui.theme.LucernaColors
import com.lucerna.ui.theme.LucernaText
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds

/** 面板内存占用的刷新间隔：顶部标题和设置页底部的数值都靠它更新。 */
private val MEMORY_REFRESH_INTERVAL = 3.seconds

/**
 * 状态栏弹出的主面板。
 *
 * 尺寸固定为 392×752（正好装下「色彩」页），四周留出 1px 半透明描边和一圈阴影；
 * 分页内容自行排布，面板本身不滚动。
 */
@Composable
fun LucernaPanel(
    state: LucernaState,
    modifier: Modifier = Modifier,
) {
    CompositionLocalProvider(LocalStrings provides state.strings) {
        PanelBody(state, modifier)
    }
}

@Composable
private fun PanelBody(
    state: LucernaState,
    modifier: Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .shadow(28.dp, RoundedCornerShape(18.dp), clip = false)
            .clip(RoundedCornerShape(18.dp)),
    ) {
        // 每个分页有自己的一套渐变配色与光晕位置，切换时颜色和角度一起补间
        PanelBackdrop(
            tab = state.tab,
            modifier = Modifier.fillMaxSize(),
        )
        // 顶部标题和设置页底部共用同一个内存值：每 3 秒在 IO 线程读一次进程 RSS
        LaunchedEffect(state) {
            while (true) {
                state.refreshUsedMemory()
                delay(MEMORY_REFRESH_INTERVAL)
            }
        }
        Column(Modifier.fillMaxSize()) {
            PanelHeader(
                memoryMb = state.usedMemoryMb,
                onClose = { state.actions.quit() },
            )
            // 一级菜单离头部近一点，下方仍留 16dp
            Spacer(Modifier.height(8.dp))
            TabBar(
                current = state.tab,
                onSelect = state::selectTab,
                // 正在编辑保存的色彩：其它分页禁用，必须先「取消」或「修改」
                locked = state.colorEdit != null,
            )
            Spacer(Modifier.height(16.dp))
            // 页面内容距面板左右各 16dp，底部同样由外面的 16dp 承担
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)) {
                when (state.tab) {
                    PanelTab.MINE -> MinePage(state)
                    PanelTab.COLOR -> ColorPage(state)
                    PanelTab.IMPORT -> ImportPage(state)
                    PanelTab.SETTINGS -> SettingsPage(state)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        // 描边叠在动态背景之上，避免被极光渐变盖住
        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(1.dp, LucernaColors.Border, RoundedCornerShape(18.dp)),
        )
        ToastOverlay(state)
    }
}

@Composable
private fun PanelHeader(
    memoryMb: Long,
    onClose: () -> Unit,
) {
    val strings = LocalStrings.current
    Box(Modifier.fillMaxWidth().height(66.dp)) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 16.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FireflyLogo(Modifier.size(40.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                // 版本号跟在标题右侧，和「Lucerna」基线（底边）对齐
                Row {
                    Text(
                        text = strings.appName,
                        style = LucernaText.title,
                        modifier = Modifier.alignByBaseline(),
                    )
                    Spacer(Modifier.width(12.dp))
                    VersionLabel()
                }
                Text(
                    text = strings.panelSubtitle(memoryMb),
                    style = LucernaText.subtitle,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            // 给右上角电源按钮留出位置，避免标题文字被盖住
            Spacer(Modifier.width(38.dp))
        }
        // 右侧与下方 TabBar / 页面内容的 16dp 对齐；上边距也和右边距一样是 16dp
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 16.dp, end = 16.dp)
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(LucernaColors.Danger.copy(alpha = 0.12f))
                .clickable(onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            PowerGlyph(Modifier.size(15.dp))
        }
    }
}

/** 标题右侧的版本号：只有文字，不用底色 / 描边，和标题基线对齐。 */
@Composable
private fun RowScope.VersionLabel() {
    Text(
        text = AppInfo.VERSION_LABEL,
        fontSize = 10.sp,
        color = LucernaColors.TextTertiary,
        modifier = Modifier.alignByBaseline(),
    )
}

@Composable
private fun TabBar(
    current: PanelTab,
    onSelect: (PanelTab) -> Unit,
    locked: Boolean = false,
) {
    val tabs = PanelTab.entries
    val strings = LocalStrings.current
    // 选中态的滑块是实心强调色，文字用主题给出的对比色
    val selectedInk = LucernaColors.OnAccent
    val spacing = 3.dp
    // 选中状态的滑块在分页之间平移，而不是直接跳过去
    val progress by animateFloatAsState(
        targetValue = tabs.indexOf(current).coerceAtLeast(0).toFloat(),
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "tabIndicator",
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(LucernaColors.SurfaceSubtle)
            .border(1.dp, LucernaColors.Border, RoundedCornerShape(10.dp))
            .padding(3.dp),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val itemWidth = (maxWidth - spacing * (tabs.size - 1)) / tabs.size
            Box(
                modifier = Modifier
                    .offset(x = (itemWidth + spacing) * progress)
                    .width(itemWidth)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(7.dp))
                    // 选中态是实心黄色，不加透明度
                    .background(LucernaColors.Accent),
            )
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(spacing),
            ) {
                tabs.forEachIndexed { index, tab ->
                    // 锁定时只保留当前分页可点：其它三项是禁用态，不能离开编辑页
                    val enabled = !locked || tab == current
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(7.dp))
                            .clickable(enabled = enabled) { onSelect(tab) },
                        contentAlignment = Alignment.Center,
                    ) {
                        // 文字颜色跟着滑块走：进入黄色滑块时渐变成深色，离开后回到浅色
                        val distance = abs(progress - index).coerceIn(0f, 1f)
                        Text(
                            text = strings.tabLabel(tab),
                            fontSize = 12.sp,
                            fontWeight = if (tab == current) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (enabled) {
                                lerp(LucernaColors.TextSecondary, selectedInk, 1f - distance)
                            } else {
                                // 禁用态比未选中更淡，明确表示现在不能切过去
                                LucernaColors.TextTertiary
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToastOverlay(
    state: LucernaState,
) {
    val message = state.toast
    val canUndo = state.canUndo
    val restoreLabel = LocalStrings.current.restore
    LaunchedEffect(message, canUndo) {
        if (message != null) {
            // 移除提示留 4 秒，给用户点「还原」的机会
            delay(if (canUndo) 4.seconds else 2.2.seconds)
            state.consumeToast()
        }
    }
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = message != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier.padding(bottom = 22.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(LucernaColors.ToastSurface)
                    .border(1.dp, LucernaColors.BorderStrong, RoundedCornerShape(20.dp))
                    .padding(start = 14.dp, end = if (canUndo) 8.dp else 14.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = message.orEmpty(),
                    fontSize = 11.sp,
                    color = LucernaColors.TextPrimary,
                )
                if (canUndo) {
                    Spacer(Modifier.width(10.dp))
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(LucernaColors.Accent.copy(alpha = 0.18f))
                            .semantics { contentDescription = restoreLabel }
                            .clickable { state.undoLastAction() },
                        contentAlignment = Alignment.Center,
                    ) {
                        RefreshGlyph(Modifier.size(12.dp), color = LucernaColors.Accent)
                    }
                }
            }
        }
    }
}
