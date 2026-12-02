package com.lucerna.ui.pages

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lucerna.core.media.MediaFormats
import com.lucerna.core.model.Appearance
import com.lucerna.core.model.TrayIconStyle
import com.lucerna.core.model.VideoPlaybackSpeed
import com.lucerna.ui.components.*
import com.lucerna.ui.i18n.LocalStrings
import com.lucerna.ui.i18n.Strings
import com.lucerna.ui.i18n.TranslationKeys
import com.lucerna.ui.state.LanguageDraft
import com.lucerna.ui.state.LanguageEntry
import com.lucerna.ui.state.LucernaState
import com.lucerna.ui.state.SettingsSubpage
import com.lucerna.ui.theme.LucernaColors
import com.lucerna.ui.theme.animateThemeColorAsState
import com.lucerna.ui.theme.LucernaMetrics
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

private val TRAY_ICON_OPTIONS = listOf(TrayIconStyle.MONO, TrayIconStyle.COLOR)

/** 「设置」页：外观、语言、壁纸、登录启动与存储位置。 */
@Composable
fun SettingsPage(
    state: LucernaState,
) {
    when (state.subpage) {
        SettingsSubpage.LANGUAGE_LIST -> LanguageListPage(state)
        SettingsSubpage.LANGUAGE_EDITOR -> {
            val draft = state.languageDraft
            if (draft != null) LanguageEditorPage(state, draft) else LanguageListPage(state)
        }

        SettingsSubpage.FORMATS -> FormatSupportPage(state)

        SettingsSubpage.ROOT -> SettingsRoot(state)
    }
}

@Composable
private fun SettingsRoot(
    state: LucernaState,
) {
    val settings = state.settings
    val strings = LocalStrings.current
    // 每个设置分组是一个 item：滚动时只组合可见的分组
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item(key = "appearance") {
            SectionLabel(strings.sectionAppearance)
            GlassCard(Modifier.fillMaxWidth()) {
                Text(
                text = strings.menuBarIcon,
                fontSize = 12.sp,
                color = LucernaColors.TextPrimary,
                )
                Text(
                text = strings.menuBarIconHint,
                fontSize = 10.sp,
                color = LucernaColors.TextTertiary,
                modifier = Modifier.padding(top = 2.dp),
                )
                Spacer(Modifier.height(10.dp))
                SegmentedControl(
                options = TRAY_ICON_OPTIONS,
                selected = settings.trayIconStyle,
                label = strings::trayStyleLabel,
                onSelect = state::setTrayIconStyle,
                fontSize = 11.sp,
                modifier = Modifier.fillMaxWidth(),
                )
                ThinDivider(Modifier.padding(vertical = 10.dp))
                Text(
                text = strings.themeMode,
                fontSize = 12.sp,
                color = LucernaColors.TextPrimary,
                )
                Text(
                text = strings.themeModeHint,
                fontSize = 10.sp,
                color = LucernaColors.TextTertiary,
                modifier = Modifier.padding(top = 2.dp),
                )
                Spacer(Modifier.height(10.dp))
                SegmentedControl(
                options = Appearance.entries,
                selected = settings.appearance,
                label = strings::appearanceLabel,
                onSelect = state::setAppearance,
                fontSize = 11.sp,
                modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        item(key = "language") {
            Spacer(Modifier.height(8.dp))
            GlassCard(Modifier.fillMaxWidth(), padding = 4) {
                SettingsEntryRow(
                title = strings.sectionLanguage,
                current = state.activeLanguageName,
                hint = strings.interfaceLanguageHint,
                onClick = state::openLanguagePage,
                )
            }
        }

        item(key = "playback") {
            Spacer(Modifier.height(8.dp))
            SectionLabel(strings.sectionPlayback)
            GlassCard(Modifier.fillMaxWidth()) {
                ToggleRow(
                    title = strings.videoSound,
                    subtitle = strings.videoSoundHint,
                    checked = settings.audioEnabled,
                    onCheckedChange = state::setAudioEnabled,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = strings.volume,
                        fontSize = 10.5.sp,
                        color = LucernaColors.TextTertiary,
                    )
                    // M3 1.13 起 value 版本的 Slider 已废弃，改用 SliderState
                    val volumeState = rememberSliderState(value = settings.volume, trackRange = 0f..1f)
                    volumeState.value = settings.volume
                    Slider(
                        state = volumeState,
                        onValueChange = state::setVolume,
                        enabled = settings.audioEnabled,
                        colors = SliderDefaults.colors(
                            thumbColor = if (settings.audioEnabled) LucernaColors.Accent else LucernaColors.TextTertiary,
                            activeTrackColor = if (settings.audioEnabled) LucernaColors.Accent else LucernaColors.Track,
                            inactiveTrackColor = LucernaColors.Track,
                        ),
                        modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                    )
                    Text(
                        text = "${(settings.volume * 100).roundToInt()}%",
                        fontSize = 10.sp,
                        color = if (settings.audioEnabled) LucernaColors.TextSecondary else LucernaColors.TextTertiary,
                    )
                }
                Spacer(Modifier.height(6.dp))
                val currentSpeed = VideoPlaybackSpeed.fromSpeed(settings.videoSpeed)
                val paused = currentSpeed == VideoPlaybackSpeed.PAUSED
                val speedInk = if (paused) LucernaColors.Danger else LucernaColors.Accent
                val speedTint = if (paused) {
                    LucernaColors.Danger.copy(alpha = 0.22f)
                } else {
                    LucernaColors.AccentSoft
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = strings.playbackSpeed,
                        fontSize = 10.5.sp,
                        color = LucernaColors.TextTertiary,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = strings.speedLabel(currentSpeed),
                        fontSize = 10.sp,
                        color = speedInk,
                    )
                }
                Spacer(Modifier.height(4.dp))
                SegmentedControl(
                    options = VideoPlaybackSpeed.entries,
                    selected = currentSpeed,
                    label = strings::speedLabel,
                    onSelect = { state.setVideoPlaybackSpeed(it.speed) },
                    fontSize = 9.5.sp,
                    inactiveColor = LucernaColors.TextTertiary,
                    selectedInk = speedInk,
                    selectedTint = speedTint,
                    description = strings.videoSpeedDescription,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = strings.desktopVideoOnlyHint,
                    fontSize = 9.sp,
                    color = LucernaColors.TextTertiary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            // 格式支持：和语言入口一样单独一张卡片，整行可点、悬停底色贴着卡片边缘
            Spacer(Modifier.height(8.dp))
            GlassCard(Modifier.fillMaxWidth(), padding = 4) {
                SettingsEntryRow(
                    title = strings.formatSupport,
                    hint = strings.formatSupportHint,
                    current = strings.formatSupportSummary(
                        images = MediaFormats.IMAGE_EXTENSIONS.size,
                        videos = MediaFormats.VIDEO_EXTENSIONS.size,
                    ),
                    onClick = state::openFormatPage,
                )
            }
        }

        item(key = "startup") {
            Spacer(Modifier.height(8.dp))
            SectionLabel(strings.sectionStartup)
            GlassCard(Modifier.fillMaxWidth()) {
                ToggleRow(
                title = strings.launchAtLogin,
                subtitle = strings.launchAtLoginHint,
                checked = settings.launchAtLogin,
                onCheckedChange = state::setLaunchAtLogin,
                )
                ThinDivider(Modifier.padding(vertical = 4.dp))
                ToggleRow(
                title = strings.screensaver,
                subtitle = strings.screensaverHint,
                checked = settings.screensaverWallpaper,
                onCheckedChange = state::setScreensaverWallpaper,
                )
            }
        }

        item(key = "storage") {
            Spacer(Modifier.height(8.dp))
            SectionLabel(strings.sectionStorage)
            GlassCard(Modifier.fillMaxWidth()) {
                StorageRow(
                title = strings.libraryFiles,
                path = state.paths.mediaDir.toFile().absolutePath,
                openLabel = strings.open,
                onOpen = state::openMediaLibrary,
                )
                Spacer(Modifier.height(6.dp))
                StorageRow(
                title = strings.colorRenders,
                path = state.paths.renderDir.toFile().absolutePath,
                openLabel = strings.open,
                onOpen = state::openRenders,
                )
            }
        }

        item(key = "memory") {
            Spacer(Modifier.height(8.dp))
            GlassCard(Modifier.fillMaxWidth(), padding = 4) {
                MemorySettingsRow(state)
            }
        }
    }
}

/**
 * 设置页底部的「清理内存」：布局和语言入口一致（左侧标题 + 提示，右侧当前值），
 * 但它是一个即时动作而不是跳转，所以不用强调色、也不显示箭头。
 *
 * 右侧显示整个进程的 RSS，数值和面板顶部标题共用同一个状态（每 3 秒刷新）；
 * 点一下会清缓存并请求一次 GC，稍后重新读一次，让数值尽量贴近清理后的占用。
 */
@Composable
private fun MemorySettingsRow(state: LucernaState) {
    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()

    SettingsEntryRow(
        title = strings.clearMemory,
        hint = strings.clearMemoryHint,
        // 和面板顶部标题共用同一个值（面板每 3 秒刷新一次），两处不会对不上
        current = strings.formatMemory(state.usedMemoryMb),
        accent = false,
        showChevron = false,
        onClick = {
            state.clearMemory()
            // 并发 GC 是异步的：过一会儿再读一次 RSS（写回共享状态，顶部标题一起变）
            scope.launch {
                delay(600.milliseconds)
                state.refreshUsedMemory()
            }
        },
    )
}

/**
 * 水平分段开关：点一下选中，或者左右拖拽切换。
 *
 * 轨道上有一个跟着选项滑动的胶囊，选中项是半透明黄底 + 1dp 黄边；文字压在胶囊上面。
 */
@Composable
private fun <T> SegmentedControl(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 11.sp,
    inactiveColor: Color = LucernaColors.TextSecondary,
    selectedInk: Color = LucernaColors.Accent,
    selectedTint: Color = LucernaColors.AccentSoft,
    description: String? = null,
) {
    val index = options.indexOf(selected).coerceAtLeast(0)
    val density = LocalDensity.current
    val shape = RoundedCornerShape(LucernaMetrics.SecondaryRadius)
    val semanticsModifier = if (description == null) {
        Modifier
    } else {
        Modifier.semantics { contentDescription = description }
    }

    BoxWithConstraints(
        modifier = modifier
            .height(LucernaMetrics.SecondaryHeight)
            .clip(shape)
            .background(LucernaColors.SurfaceMuted)
            .border(1.dp, LucernaColors.Border, shape)
            .then(semanticsModifier),
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val segment = maxWidth / options.size
        val thumbOffset by animateDpAsState(
            targetValue = segment * index,
            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
            label = "segmentedControl",
        )

        fun pick(x: Float) {
            val ratio = (x / widthPx).coerceIn(0f, 0.999f)
            onSelect(options[(ratio * options.size).toInt()])
        }

        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(segment)
                .fillMaxHeight()
                .padding(2.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(selectedTint)
                .border(1.dp, selectedInk, RoundedCornerShape(6.dp)),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(widthPx) { detectTapGestures { pick(it.x) } }
                .pointerInput(widthPx) {
                detectHorizontalDragGestures { change, _ ->
                    pick(change.position.x)
                    change.consume()
                }
                },
        ) {
            Row(Modifier.fillMaxSize()) {
                options.forEachIndexed { optionIndex, option ->
                Box(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label(option),
                        fontSize = fontSize,
                        fontWeight = if (optionIndex == index) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (optionIndex == index) selectedInk else inactiveColor,
                    )
                }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(
    text: String,
) {
    Text(
        text = text,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.Medium,
        color = LucernaColors.TextTertiary,
        modifier = Modifier.padding(start = 2.dp, bottom = 6.dp),
    )
}

@Composable
private fun StorageRow(
    title: String,
    path: String,
    openLabel: String,
    onOpen: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 11.sp,
                color = LucernaColors.TextPrimary,
            )
            Text(
                text = path,
                fontSize = 9.sp,
                color = LucernaColors.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        GhostButton(
            text = openLabel,
            onClick = onOpen,
        )
    }
}

/**
 * 设置页里的可点击入口：左侧标题 + 提示，右侧当前值（可选箭头），整行可点。
 *
 * [accent] 为 true 时悬停 / 按下用强调色，适合跳转类入口（语言）；
 * 为 false 时只做中性背景反馈，适合「清理内存」这种即时动作。
 * [showChevron] 只在会跳到子页面的入口上显示箭头。
 */
@Composable
private fun SettingsEntryRow(
    title: String,
    current: String,
    hint: String,
    onClick: () -> Unit,
    accent: Boolean = true,
    showChevron: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val highlighted = accent && (hovered || pressed)
    val background by animateThemeColorAsState(
        targetValue = when {
            accent && pressed -> LucernaColors.AccentSoft
            hovered || pressed -> LucernaColors.SurfaceMuted
            else -> Color.Transparent
        },
        animationSpec = tween(durationMillis = 120),
        label = "settingsEntryBackground",
    )
    val valueInk = if (highlighted) LucernaColors.Accent else LucernaColors.TextSecondary
    val arrowInk = if (highlighted) LucernaColors.Accent else LucernaColors.TextTertiary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(background)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .semantics { contentDescription = title }
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 12.sp,
                color = LucernaColors.TextPrimary,
            )
            Text(
                text = hint,
                fontSize = 9.5.sp,
                color = LucernaColors.TextTertiary,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = current,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = valueInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 140.dp),
        )
        if (showChevron) {
            Spacer(Modifier.width(6.dp))
            ChevronRightGlyph(
                modifier = Modifier.size(14.dp),
                color = arrowInk,
            )
        }
    }
}

/** 设置子页面的标题行：返回按钮 + 标题，右侧可以放导入 / 导出这类操作。 */
@Composable
internal fun SettingsSubpageHeader(
    title: String,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {},
) {
    val strings = LocalStrings.current
    Row(
        modifier = Modifier.fillMaxWidth().height(30.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(LucernaColors.SurfaceMuted)
                .semantics { contentDescription = strings.back }
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            ChevronLeftGlyph(Modifier.size(12.dp), color = LucernaColors.TextSecondary)
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = title,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = LucernaColors.TextPrimary,
        )
        Spacer(Modifier.weight(1f))
        actions()
    }
}

/**
 * 语言列表页：中文 / 英文固定前两条，悬停时行尾淡入「内置」；
 * 自定义语言悬停时在行尾显示编辑 / 删除。
 */
@Composable
private fun LanguageListPage(
    state: LucernaState,
) {
    val strings = LocalStrings.current
    val entries = state.languageEntries
    Column(Modifier.fillMaxSize()) {
        SettingsSubpageHeader(
            title = strings.interfaceLanguage,
            onBack = state::closeSubpage,
        )
        Spacer(Modifier.height(8.dp))
        // 自定义语言没有数量上限：只组合可见行，「添加语言」固定在列表下方始终可点
        GlassCard(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            padding = 4,
        ) {
            LazyColumn(Modifier.fillMaxSize()) {
                itemsIndexed(entries, key = { _, entry -> entry.id }) { index, entry ->
                LanguageRow(
                    entry = entry,
                    onSelect = { state.selectLanguage(entry.id) },
                    onEdit = if (entry.custom) ({ state.editLanguage(entry.id) }) else null,
                    onDelete = if (entry.custom) ({ state.deleteLanguage(entry.id) }) else null,
                )
                if (index != entries.lastIndex) {
                    ThinDivider(Modifier.padding(horizontal = 6.dp))
                }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        AddLanguageRow(onClick = state::addLanguage)
    }
}

@Composable
private fun LanguageRow(
    entry: LanguageEntry,
    onSelect: () -> Unit,
    onEdit: (() -> Unit)?,
    onDelete: (() -> Unit)?,
) {
    val strings = LocalStrings.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    // 编辑 / 删除 / 内置标签只在悬停时淡入；位置固定在行尾，鼠标划过时文字宽度不会跟着跳
    val trailingAlpha by animateFloatAsState(
        targetValue = if (hovered) 1f else 0f,
        animationSpec = tween(durationMillis = 120),
        label = "languageRowTrailing",
    )
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (entry.selected) LucernaColors.AccentSoft else Color.Transparent)
            .border(
                1.dp,
                if (entry.selected) LucernaColors.Accent.copy(alpha = 0.5f) else Color.Transparent,
                shape,
            )
            .hoverable(interaction)
            .clickable(onClick = onSelect)
            // 所有语言行统一高度：比内置语言原来的单行略高，点起来更舒服
            .heightIn(min = 44.dp)
            .padding(horizontal = 8.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 选中时只在左侧显示一个勾，和语言名称垂直居中
        Box(Modifier.width(16.dp), contentAlignment = Alignment.Center) {
            if (entry.selected) {
                CheckGlyph(Modifier.size(11.dp), color = LucernaColors.Accent)
            }
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = entry.name,
            fontSize = 11.5.sp,
            fontWeight = if (entry.selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (entry.selected) LucernaColors.Accent else LucernaColors.TextPrimary,
            modifier = Modifier.weight(1f),
        )
        if (!entry.custom) {
            Text(
                text = if (entry.default) "${strings.languageBuiltIn} · ${strings.languageDefault}" else strings.languageBuiltIn,
                fontSize = 9.sp,
                fontWeight = FontWeight.Medium,
                color = LucernaColors.Accent,
                maxLines = 1,
                modifier = Modifier
                .alpha(trailingAlpha)
                .padding(start = 6.dp),
            )
        }
        if (onEdit != null || onDelete != null) {
            Row(
                modifier = Modifier.alpha(trailingAlpha),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onEdit != null) {
                LanguageIconButton(
                    description = strings.editLanguage,
                    onTap = onEdit,
                ) {
                    EditGlyph(Modifier.size(13.dp), color = LucernaColors.TextSecondary)
                }
                }
                if (onDelete != null) {
                LanguageIconButton(
                    description = strings.deleteLanguage,
                    onTap = onDelete,
                ) {
                    CloseGlyph(Modifier.size(12.dp), color = LucernaColors.Danger)
                }
                }
            }
        }
    }
}

@Composable
private fun LanguageIconButton(
    description: String,
    onTap: () -> Unit,
    glyph: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(7.dp))
            .semantics { contentDescription = description }
            .clickable(onClick = onTap),
        contentAlignment = Alignment.Center,
    ) {
        glyph()
    }
}

@Composable
private fun AddLanguageRow(
    onClick: () -> Unit,
) {
    val strings = LocalStrings.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val plusInk by animateThemeColorAsState(
        targetValue = if (hovered || pressed) LucernaColors.Accent else LucernaColors.TextTertiary,
        animationSpec = tween(durationMillis = 120),
        label = "addLanguagePlus",
    )
    val shape = RoundedCornerShape(9.dp)
    // 只保留一个居中的 + 号；无障碍描述仍然保留，方便键盘 / 读屏和测试定位
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .clip(shape)
            .background(LucernaColors.SurfaceMuted)
            .border(1.dp, LucernaColors.Border, shape)
            .semantics { contentDescription = strings.addLanguage }
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        PlusGlyph(Modifier.size(13.dp), color = plusInk)
    }
}

/** 自定义语言编辑页：名称 + 所有 key 的 value 列表 + 底部应用 / 完成 / 重置。 */
@Composable
private fun LanguageEditorPage(
    state: LucernaState,
    draft: LanguageDraft,
) {
    val strings = LocalStrings.current
    Column(Modifier.fillMaxSize()) {
        SettingsSubpageHeader(
            title = if (draft.isNew) strings.addLanguage else strings.languageEditTitle,
            onBack = state::closeLanguageEditor,
        ) {
            GhostButton(
                text = strings.importJson,
                height = 26.dp,
                onClick = state::importLanguageFile,
            )
            Spacer(Modifier.width(6.dp))
            GhostButton(
                text = strings.exportJson,
                height = 26.dp,
                onClick = state::exportLanguageFile,
            )
        }
        Spacer(Modifier.height(8.dp))
        GlassCard(Modifier.fillMaxWidth()) {
            Text(
                text = strings.languageName,
                fontSize = 10.5.sp,
                color = LucernaColors.TextTertiary,
            )
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(7.dp))
                .background(LucernaColors.SurfaceMuted)
                .border(1.dp, LucernaColors.Border, RoundedCornerShape(7.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                // M3/Foundation 1.13 起 value 版 BasicTextField 已废弃，改用 TextFieldState
                val nameState = rememberTextFieldState(draft.name)
                val latestUpdateName by rememberUpdatedState(state::updateLanguageDraftName)
                // 草稿名称被外部改写（重置 / 应用 / 切换语言）时同步回输入框
                LaunchedEffect(draft.name) {
                if (nameState.text.toString() != draft.name) {
                    nameState.setTextAndPlaceCursorAtEnd(draft.name)
                }
                }
                // 输入即写回草稿；drop(1) 跳过订阅时的初始值
                LaunchedEffect(nameState) {
                snapshotFlow { nameState.text.toString() }
                    .drop(1)
                    .collect { latestUpdateName(it) }
                }
                if (draft.name.isEmpty()) {
                Text(
                    text = strings.languageDefaultName,
                    fontSize = 12.sp,
                    color = LucernaColors.TextTertiary,
                )
                }
                BasicTextField(
                state = nameState,
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = TextStyle(fontSize = 12.sp, color = LucernaColors.TextPrimary),
                cursorBrush = SolidColor(LucernaColors.Accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = strings.languageName },
                )
            }
            Text(
                text = strings.languageNameHint,
                fontSize = 9.sp,
                color = LucernaColors.TextTertiary,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = strings.languageTranslations,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = LucernaColors.TextSecondary,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "${TranslationKeys.ALL.size}",
                fontSize = 9.sp,
                color = LucernaColors.TextTertiary,
            )
        }
        Text(
            text = strings.languageTranslationHint,
            fontSize = 9.sp,
            color = LucernaColors.TextTertiary,
            modifier = Modifier.padding(top = 2.dp),
        )
        Spacer(Modifier.height(4.dp))
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            items(items = TranslationKeys.ALL, key = { it }) { key ->
                TranslationRow(
                key = key,
                placeholders = Strings.placeholdersFor(key),
                value = draft.values[key].orEmpty(),
                onValueChange = { state.updateLanguageDraftValue(key, it) },
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GhostButton(
                text = strings.reset,
                height = 32.dp,
                onClick = state::resetLanguageDraft,
            )
            Spacer(Modifier.weight(1f))
            GhostButton(
                text = strings.apply,
                height = 32.dp,
                onClick = state::applyLanguageDraft,
            )
            Spacer(Modifier.width(6.dp))
            PrimaryButton(
                text = strings.done,
                height = 32.dp,
                horizontalPadding = 12.dp,
                onClick = state::finishLanguageDraft,
            )
        }
    }
}

@Composable
private fun TranslationRow(
    key: String,
    placeholders: List<String>,
    value: String,
    onValueChange: (String) -> Unit,
) {
    val textState = rememberTextFieldState(value)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    // 重置 / 应用语言包时草稿值会整体回写，输入框跟着同步
    LaunchedEffect(value) {
        if (textState.text.toString() != value) textState.setTextAndPlaceCursorAtEnd(value)
    }
    // 输入即写回草稿；drop(1) 跳过订阅时的初始值
    LaunchedEffect(textState) {
        snapshotFlow { textState.text.toString() }
            .drop(1)
            .collect { latestOnValueChange(it) }
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = key,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                color = LucernaColors.TextTertiary,
            )
            if (placeholders.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                Text(
                text = placeholders.joinToString(", "),
                fontSize = 8.5.sp,
                fontFamily = FontFamily.Monospace,
                color = LucernaColors.Accent.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        BasicTextField(
            state = textState,
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = TextStyle(fontSize = 11.sp, color = LucernaColors.TextPrimary),
            cursorBrush = SolidColor(LucernaColors.Accent),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(7.dp))
                .background(LucernaColors.SurfaceMuted)
                .border(1.dp, LucernaColors.Border, RoundedCornerShape(7.dp))
                .semantics { contentDescription = key }
                .padding(horizontal = 8.dp, vertical = 6.dp),
        )
    }
    ThinDivider()
}
