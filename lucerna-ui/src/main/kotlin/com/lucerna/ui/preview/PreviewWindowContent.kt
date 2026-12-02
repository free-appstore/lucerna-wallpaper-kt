@file:OptIn(ExperimentalComposeUiApi::class)

package com.lucerna.ui.preview

import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.WindowScope
import coil3.compose.AsyncImage
import com.lucerna.core.files.FileBrowser
import com.lucerna.core.media.MediaFormats
import com.lucerna.core.model.ColorFill
import com.lucerna.core.model.WallpaperItem
import com.lucerna.core.model.WallpaperType
import com.lucerna.core.render.ColorRenderer
import com.lucerna.media.VideoFrames
import com.lucerna.media.VideoPreviewController
import com.lucerna.media.VideoSurface
import com.lucerna.ui.components.CloseGlyph
import com.lucerna.ui.components.MinusGlyph
import com.lucerna.ui.components.PauseGlyph
import com.lucerna.ui.components.PlayGlyph
import com.lucerna.ui.components.PlusGlyph
import com.lucerna.ui.components.SidebarGlyph
import com.lucerna.ui.components.VideoGlyph
import com.lucerna.ui.i18n.LocalStrings
import com.lucerna.ui.i18n.Strings
import com.lucerna.ui.theme.LucernaColors
import com.lucerna.ui.theme.animateThemeColorAsState
import java.awt.KeyEventDispatcher
import java.awt.KeyboardFocusManager
import java.awt.MouseInfo
import java.awt.Point
import java.awt.event.KeyEvent
import java.io.File
import javax.swing.JFrame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** 预览窗口标题栏高度。 */
private val PreviewHeaderHeight = 46.dp

/**
 * 预览窗口里标题栏的总高度（dp）。
 *
 * 视频控制条画在画面底部的半透明浮层里，不占窗口 chrome；图片则完全没有底栏。
 * 应用层用屏幕高度减去它来算中间的画面区域，保证画面区域正好是媒体宽高比。
 */
const val PREVIEW_CHROME_HEIGHT = 46

/** 色彩预览的虚拟媒体尺寸：只决定窗口比例和渲染分辨率，不需要写文件。 */
const val COLOR_PREVIEW_WIDTH = 1600
const val COLOR_PREVIEW_HEIGHT = 1000

/** +/- 按钮的固定缩放档位；自由捏合缩放后点 + / - 会跳到相邻档位。 */
private val ZoomLevels = listOf(1f, 1.5f, 2f, 3f, 4f, 6f, 8f)

/** 预览视频的倍速档位。 */
private val PreviewVideoSpeeds = listOf(0.5f, 1f, 1.5f, 2f, 3f)

internal fun nextZoomLevel(current: Float): Float =
    ZoomLevels.firstOrNull { it > current + 0.001f } ?: ZoomLevels.last()

internal fun previousZoomLevel(current: Float): Float =
    ZoomLevels.lastOrNull { it < current - 0.001f } ?: ZoomLevels.first()

/** 左侧缩略图列表的宽度（dp）；多选预览开窗时会额外留出同样的宽度。 */
const val PREVIEW_FILMSTRIP_WIDTH = 76

/** 列表里视频首帧的最大边长（像素）：缩略图只有 40dp 高，这个尺寸已经够清晰。 */
private const val FILMSTRIP_FRAME_SIDE = 160

/** 缩略图列表的循环切换：越过两端后回到另一头。 */
internal fun nextPreviewIndex(current: Int, delta: Int, size: Int): Int {
    if (size <= 0) return 0
    val next = (current + delta) % size
    return if (next < 0) next + size else next
}

/**
 * 预览窗口的正文：图片走 Coil3，视频走 MediaMP。
 *
 * [items] 多于一个时左侧出现缩略图列表，点击缩略图或按 ↑ / ↓ 可以在条目之间循环切换。
 * 支持 ⌘+滚轮 / 触控板双指捏合缩放 1–8 倍、按住拖拽平移；视频按原始比例完整显示。
 */
@Composable
fun WindowScope.PreviewWindowContent(
    items: List<WallpaperItem>,
    volume: Float,
    muted: Boolean,
    startIndex: Int = 0,
    colorFill: ColorFill? = null,
    onVideoSize: (width: Int, height: Int) -> Unit = { _, _ -> },
    onClose: () -> Unit,
) {
    if (items.isEmpty()) return
    val hostWindow = window
    val strings = LocalStrings.current
    var index by remember(items) { mutableIntStateOf(startIndex.coerceIn(0, items.lastIndex)) }
    val item = items[index]
    val multiple = items.size > 1
    // 多选预览时先展开缩略图列表；单个文件不显示列表，也没有开关按钮
    var listVisible by remember(items) { mutableStateOf(items.size > 1) }
    // 色彩壁纸没有文件：按固定的虚拟分辨率现画一张，和图片预览一样能缩放 / 平移
    val colorBitmap = remember(colorFill) {
        colorFill?.let {
            ColorRenderer.render(it, COLOR_PREVIEW_WIDTH, COLOR_PREVIEW_HEIGHT).toComposeImageBitmap()
        }
    }
    // 竖屏媒体的窗口会很窄：收起次要信息，避免标题栏 / 底栏互相挤压
    val compact = LocalWindowInfo.current.containerDpSize.width < 360.dp
    // 缩放 / 平移状态不跟条目绑定：捏合手势的回调只创建一次，切换条目时手动归位
    val zoomState = remember { mutableStateOf(1f) }
    val panState = remember { mutableStateOf(Offset.Zero) }
    val viewportState = remember { mutableStateOf(IntSize.Zero) }
    // 指针在预览区内的最后位置；捏合手势本身没有坐标，用它当缩放中心
    val pointerState = remember { mutableStateOf<Offset?>(null) }
    var zoom by zoomState
    var pan by panState

    var videoController by remember(item.id) { mutableStateOf<VideoPreviewController?>(null) }
    var videoSize by remember(item.id) { mutableStateOf<Pair<Int, Int>?>(null) }
    val latestVideoController by rememberUpdatedState(videoController)
    val latestOnClose by rememberUpdatedState(onClose)

    /** 切换到第 [next] 个条目；缩放和平移回到初始状态。 */
    fun select(next: Int) {
        val target = next.coerceIn(0, items.lastIndex)
        if (target == index) return
        index = target
        zoomState.value = 1f
        panState.value = Offset.Zero
    }

    fun step(delta: Int) {
        select(nextPreviewIndex(index, delta, items.size))
    }

    val latestSelect by rememberUpdatedState { next: Int -> select(next) }
    val latestStep by rememberUpdatedState { delta: Int -> step(delta) }

    // 预览窗口的键盘操作走 AWT dispatcher：空格 / Esc 关闭，↑ / ↓ 循环切换，
    // 视频再支持 ← / → 快退快进。用 dispatcher 而不是 Compose 焦点事件，
    // 避免焦点落在播放器 / 按钮上时收不到。
    DisposableEffect(hostWindow, items.size) {
        val dispatcher = KeyEventDispatcher { event ->
            if (!hostWindow.isActive || event.id != KeyEvent.KEY_PRESSED) {
                false
            } else {
                when (event.keyCode) {
                    // 空格只关闭预览，不交给视频控制播放 / 暂停
                    KeyEvent.VK_SPACE,
                    KeyEvent.VK_ESCAPE -> {
                        latestOnClose()
                        true
                    }

                    KeyEvent.VK_UP -> if (multiple) {
                        latestStep(-1)
                        true
                    } else {
                        false
                    }

                    KeyEvent.VK_DOWN -> if (multiple) {
                        latestStep(1)
                        true
                    } else {
                        false
                    }

                    KeyEvent.VK_LEFT -> latestVideoController?.let { controller ->
                        controller.skip(-15_000L)
                        true
                    } ?: false

                    KeyEvent.VK_RIGHT -> latestVideoController?.let { controller ->
                        controller.skip(15_000L)
                        true
                    } ?: false

                    else -> false
                }
            }
        }
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(dispatcher)
        onDispose {
            KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(dispatcher)
        }
    }

    /**
     * 把缩放调到 [next]，并保持 [anchor] 处的内容不动。
     *
     * [anchor] 为空时以预览区中心为锚点（头部 +/- 按钮）；滚轮与捏合都会传入指针位置。
     */
    fun setZoom(next: Float, anchor: Offset? = null) {
        val currentZoom = zoomState.value
        val target = next.coerceIn(1f, 8f)
        if (target == currentZoom) return
        val size = viewportState.value
        if (target <= 1f) {
            // 原尺寸时画面正好铺满，不需要平移
            panState.value = Offset.Zero
        } else {
            panState.value = anchoredPan(
                pan = panState.value,
                currentZoom = currentZoom,
                targetZoom = target,
                viewportSize = size,
                focus = anchor ?: Offset(size.width / 2f, size.height / 2f),
            )
        }
        zoomState.value = target
    }

    // 触控板双指捏合：JDK 的 eAWT 手势，挂到窗口的 rootPane 上
    DisposableEffect(hostWindow) {
        val rootPane = (hostWindow as? JFrame)?.rootPane
        val pinch = rootPane?.let { pane ->
            installPinchZoom(pane) { magnification ->
                setZoom(zoomState.value * (1f + magnification), pointerState.value)
            }
        }
        onDispose { pinch?.close() }
    }

    // 右上角信息：替换掉「图片 / 视频」类型，只留像素尺寸与文件大小
    val mediaMeta by produceState<PreviewMediaMeta?>(initialValue = null, item.id) {
        value = withContext(Dispatchers.IO) { readPreviewMediaMeta(item) }
    }
    val infoText = if (colorFill != null) {
        strings.colorSummary(colorFill)
    } else {
        previewMetaText(strings, mediaMeta, videoSize)
    }

    Column(
        modifier = Modifier.fillMaxSize()
            .clip(RoundedCornerShape(16.dp))
            .background(LucernaColors.ChromeSurface)
            .border(1.dp, LucernaColors.BorderStrong, RoundedCornerShape(16.dp)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(PreviewHeaderHeight)
                // 信息条用不透明底色：压在画面 / 视频上方时不透出下面的内容
                .background(LucernaColors.PanelTop)
                .pointerInput(hostWindow) {
                    // 拖拽时窗口会跟着指针移动，Compose 的 drag 增量是窗口内坐标，
                    // 窗口一动它就跟着变，再用增量移动窗口会形成反馈 → 瞬移。
                    // 所以用 MouseInfo 的屏幕坐标：记录按下时的指针和窗口位置，
                    // 之后只按「指针相对按下点移动了多少」设置窗口位置。
                    var pointerAtStart: Point? = null
                    var windowAtStart: Point? = null
                    detectDragGestures(
                        onDragStart = {
                            pointerAtStart = MouseInfo.getPointerInfo()?.location
                            windowAtStart = hostWindow.location
                        },
                        onDragEnd = {
                            pointerAtStart = null
                            windowAtStart = null
                        },
                        onDragCancel = {
                            pointerAtStart = null
                            windowAtStart = null
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val pointer = MouseInfo.getPointerInfo()?.location
                            val startPointer = pointerAtStart
                            val startWindow = windowAtStart
                            if (pointer != null && startPointer != null && startWindow != null) {
                                hostWindow.location = Point(
                                    startWindow.x + pointer.x - startPointer.x,
                                    startWindow.y + pointer.y - startPointer.y,
                                )
                            }
                        },
                    )
                }
                // 右侧留 11dp：关闭按钮 24dp + 上下各 11dp 正好填满 46dp 高的信息条
                .padding(start = if (compact) 10.dp else 12.dp, end = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (multiple) {
                HeaderIconButton(onClick = { listVisible = !listVisible }) {
                    SidebarGlyph(
                        modifier = Modifier.size(11.dp),
                        color = if (listVisible) LucernaColors.Accent else LucernaColors.TextSecondary,
                    )
                }
                Spacer(Modifier.width(if (compact) 6.dp else 8.dp))
            }
            Text(
                text = item.name,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = LucernaColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (!compact) {
                Text(
                    text = infoText,
                    fontSize = 9.5.sp,
                    color = LucernaColors.TextTertiary,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(start = 10.dp, end = 12.dp),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                ZoomButton { setZoom(previousZoomLevel(zoom)) }
                if (!compact) {
                    Text(
                        text = "${(zoom * 100).roundToInt()}%",
                        fontSize = 10.sp,
                        color = LucernaColors.TextSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        // 固定宽度 + 居中：百分比始终落在 - 和 + 中间
                        modifier = Modifier.width(38.dp),
                    )
                }
                ZoomButton(positive = true) { setZoom(nextZoomLevel(zoom)) }
            }
            Spacer(Modifier.width(11.dp))
            ClosePreviewButton(onClick = onClose)
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            if (multiple && listVisible) {
                PreviewFilmstrip(
                    entries = items,
                    selectedIndex = index,
                    onSelect = { latestSelect(it) },
                    modifier = Modifier
                        .width(PREVIEW_FILMSTRIP_WIDTH.dp)
                        .fillMaxHeight(),
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    // 画面区域始终用黑色垫底：视频偶尔缺帧时也不会闪出白色
                    .background(Color.Black)
                    .clipToBounds()
                    .onSizeChanged { viewportState.value = it }
                    .onPointerEvent(PointerEventType.Move) { event ->
                        pointerState.value = event.changes.firstOrNull()?.position
                    }
                    .onPointerEvent(PointerEventType.Exit) { pointerState.value = null }
                    .onPointerEvent(PointerEventType.Scroll) { event ->
                        if (!event.keyboardModifiers.isCtrlPressed) return@onPointerEvent
                        val change = event.changes.firstOrNull() ?: return@onPointerEvent
                        val delta = change.scrollDelta.y
                        if (delta != 0f) {
                            pointerState.value = change.position
                            setZoom(zoomState.value * (1f - delta * 0.1f), change.position)
                        }
                    }
                    .pointerInput(zoom) {
                        if (zoom <= 1.001f) return@pointerInput
                        detectDragGestures { change, drag ->
                            change.consume()
                            panState.value = clampPan(
                                pan = panState.value + drag,
                                viewportSize = viewportState.value,
                                zoom = zoomState.value,
                            )
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                ScaledViewport(
                    zoom = zoom,
                    pan = pan,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (colorBitmap != null) {
                        Image(
                            bitmap = colorBitmap,
                            contentDescription = item.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else if (!item.exists) {
                        Text(
                            text = strings.fileMissing,
                            fontSize = 12.sp,
                            color = LucernaColors.Danger,
                            modifier = Modifier.fillMaxSize().wrapContentSize(),
                        )
                    } else if (item.type == WallpaperType.VIDEO) {
                        VideoSurface(
                            path = item.path,
                            unavailableText = strings.videoUnavailable,
                            modifier = Modifier.fillMaxSize(),
                            volume = volume,
                            muted = muted,
                            // 预览播放到结尾自动停下，不循环
                            loop = false,
                            onVideoSize = { width, height ->
                                videoSize = width to height
                                onVideoSize(width, height)
                            },
                            onController = { videoController = it },
                        )
                    } else {
                        AsyncImage(
                            // 直接给 File：不经过 file: URI，路径里的空格 / 特殊字符不会被二次编码
                            model = File(item.path),
                            contentDescription = item.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                if (item.type == WallpaperType.VIDEO) {
                    videoController?.let { controller ->
                        VideoCenterControl(
                            controller = controller,
                            modifier = Modifier.align(Alignment.Center),
                        )
                        VideoBottomControls(
                            controller = controller,
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                }
            }
        }
    }
}

/** 预览窗口左侧的缩略图列表：点击切换，当前条目用琥珀色描边标出。 */
@Composable
private fun PreviewFilmstrip(
    entries: List<WallpaperItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    // 用上下键切换时让选中的缩略图自动滚进可视区
    LaunchedEffect(selectedIndex) {
        if (entries.isNotEmpty()) {
            listState.animateScrollToItem(selectedIndex.coerceIn(0, entries.lastIndex))
        }
    }
    Row(modifier = modifier) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(LucernaColors.SurfaceSubtle),
            state = listState,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // 用下标直接判断选中并回报，省掉每次点击对列表做一次 indexOf 查找
            itemsIndexed(entries, key = { _, entry -> entry.id }) { position, entry ->
                PreviewThumbnail(
                    item = entry,
                    selected = position == selectedIndex,
                    onClick = { onSelect(position) },
                )
            }
        }
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(LucernaColors.Divider),
        )
    }
}

@Composable
private fun PreviewThumbnail(
    item: WallpaperItem,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val borderColor by animateThemeColorAsState(
        targetValue = if (selected) LucernaColors.Accent else Color.Transparent,
        animationSpec = tween(durationMillis = 140),
        label = "thumbnailBorder",
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF14151A))
            // 描边始终保持 2dp：切换选中时缩略图不会跟着抖动
            .border(2.dp, borderColor, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val thumbnailFile = item.thumbnail?.let(::File)?.takeIf { it.isFile }
        when {
            thumbnailFile != null -> AsyncImage(
                model = thumbnailFile,
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )

            item.type == WallpaperType.VIDEO -> VideoFirstFrameThumbnail(item)

            else -> AsyncImage(
                model = File(item.path),
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * 视频还没导入、没有缩略图文件时，现抽一张首帧显示。
 *
 * 导入页多选预览的左侧列表走这里；抽帧完成前先显示视频图标。
 */
@Composable
private fun VideoFirstFrameThumbnail(item: WallpaperItem) {
    val frame by produceState<ImageBitmap?>(initialValue = null, item.path) {
        // 抽帧和转成 Compose 位图都在 IO 线程做，160px 的图不会占用 UI 线程
        value = withContext(Dispatchers.IO) {
            VideoFrames.firstFrame(item.path, FILMSTRIP_FRAME_SIDE)?.toComposeImageBitmap()
        }
    }
    val bitmap = frame
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = item.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        VideoGlyph(
            modifier = Modifier.size(14.dp),
            color = Color(0xCCFFFFFF),
        )
    }
}

/** 信息条上的小图标按钮（缩略图列表开关）。 */
@Composable
private fun HeaderIconButton(
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(LucernaColors.ControlSurface)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/** 关闭按钮：悬停时底色渐变成红色，图标同时换成高对比色。 */
@Composable
private fun ClosePreviewButton(
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val background by animateThemeColorAsState(
        targetValue = if (hovered) LucernaColors.Danger else LucernaColors.ControlSurface,
        animationSpec = tween(durationMillis = 80),
        label = "closeBackground",
    )
    val glyphColor by animateThemeColorAsState(
        targetValue = if (hovered) LucernaColors.OnAccent else LucernaColors.TextSecondary,
        animationSpec = tween(durationMillis = 80),
        label = "closeGlyph",
    )
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(background)
            .hoverable(interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        CloseGlyph(
            modifier = Modifier.size(11.dp),
            color = glyphColor,
        )
    }
}

/** 预览文件里读到的媒体信息；读不到的分量留空。 */
private data class PreviewMediaMeta(
    val width: Int?,
    val height: Int?,
    val bytes: Long?,
)

private fun readPreviewMediaMeta(item: WallpaperItem): PreviewMediaMeta {
    val file = item.file
    val exists = file.isFile
    val knownWidth = item.width
    val knownHeight = item.height
    val size = when {
        knownWidth != null && knownHeight != null && knownWidth > 0 && knownHeight > 0 -> {
            knownWidth to knownHeight
        }

        exists && item.type == WallpaperType.IMAGE -> MediaFormats.imageSize(file)

        else -> null
    }
    return PreviewMediaMeta(
        width = size?.first,
        height = size?.second,
        bytes = if (exists) file.length().takeIf { it > 0 } else null,
    )
}

/** 信息条右侧的文案，例如「尺寸：3840×2160  大小：10.0 MB」（两段之间两个空格）；视频尺寸由播放器回报后补上。 */
private fun previewMetaText(
    strings: Strings,
    meta: PreviewMediaMeta?,
    videoSize: Pair<Int, Int>?,
): String {
    val width = meta?.width ?: videoSize?.first
    val height = meta?.height ?: videoSize?.second
    return buildList {
        if (width != null && height != null && width > 0 && height > 0) {
            add(strings.previewDimensions(width, height))
        }
        meta?.bytes?.let { add(strings.previewFileSize(FileBrowser.humanSize(it))) }
    }.joinToString("  ")
}

@Composable
private fun VideoCenterControl(
    controller: VideoPreviewController,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(54.dp)
            .clip(CircleShape)
            .background(Color(0x66000000))
            .border(1.dp, Color(0x33FFFFFF), CircleShape)
            .clickable { controller.toggle() },
        contentAlignment = Alignment.Center,
    ) {
        if (controller.isPlaying) {
            PauseGlyph(Modifier.size(17.dp))
        } else {
            PlayGlyph(Modifier.size(19.dp))
        }
    }
}

@Composable
private fun VideoBottomControls(
    controller: VideoPreviewController,
    modifier: Modifier = Modifier,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(0f) }
    var speedMenuOpen by remember { mutableStateOf(false) }
    var sliderWidthPx by remember { mutableStateOf(0) }
    var framePreview by remember { mutableStateOf<ImageBitmap?>(null) }
    var controlsBounds by remember { mutableStateOf<Rect?>(null) }
    var sliderBounds by remember { mutableStateOf<Rect?>(null) }
    val duration = controller.durationMillis
    val progress = if (dragging) {
        dragProgress
    } else if (duration > 0L) {
        (controller.positionMillis.toFloat() / duration).coerceIn(0f, 1f)
    } else {
        0f
    }
    // M3 1.13 起 value 版本的 Slider 已废弃：进度由播放器 / 拖动共同驱动，同步回 SliderState
    val progressState = rememberSliderState(value = progress, trackRange = 0f..1f)
    progressState.value = progress

    LaunchedEffect(dragging, duration) {
        if (!dragging || duration <= 0L) {
            framePreview = null
            return@LaunchedEffect
        }
        // 新一次拖动从空开始；之后边拖边解码。用 conflate 只保留最新进度：
        // 解码期间拖动产生的位置会被合并，解完立刻补上最新位置的一帧，
        // 既不会排队积压，也不会越拖越落后。
        framePreview = null
        snapshotFlow { dragProgress.coerceIn(0f, 1f) }
            .distinctUntilChanged()
            .conflate()
            .collect { progressAtRequest ->
                val targetMillis = (progressAtRequest * duration).roundToLong()
                val frame = controller.previewFrame(targetMillis) ?: return@collect
                framePreview = frame.toComposeImageBitmap()
            }
    }

    // 外层 Box 负责让预览可以画到控制条上方；不能再放到 24dp 高的滑杆 Box 里面
    Box(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { controlsBounds = it.boundsInWindow() },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0x00000000), Color(0xCC000000)),
                    ),
                )
                .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color(0x22FFFFFF))
                    .clickable { controller.toggle() },
                contentAlignment = Alignment.Center,
            ) {
                if (controller.isPlaying) {
                    PauseGlyph(Modifier.size(10.dp))
                } else {
                    PlayGlyph(Modifier.size(12.dp))
                }
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(24.dp)
                    .onSizeChanged { sliderWidthPx = it.width }
                    .onGloballyPositioned { sliderBounds = it.boundsInWindow() },
            ) {
                Slider(
                    state = progressState,
                    onValueChange = { value ->
                        if (duration > 0L) {
                            dragging = true
                            dragProgress = value
                        }
                    },
                    onValueChangeFinished = {
                        if (duration > 0L) {
                            controller.seekTo((dragProgress * duration).roundToLong())
                            dragging = false
                        }
                    },
                    enabled = duration > 0L,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = LucernaColors.Accent,
                        inactiveTrackColor = Color(0x33FFFFFF),
                    ),
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(Modifier.width(8.dp))
            val shownPosition = if (dragging && duration > 0L) {
                (dragProgress.coerceIn(0f, 1f) * duration).roundToLong()
            } else {
                controller.positionMillis
            }
            Text(
                text = "${formatVideoTime(shownPosition)} / ${formatVideoTime(duration)}",
                fontSize = 9.sp,
                color = Color(0xD9FFFFFF),
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.width(6.dp))
            Box {
                Text(
                    text = formatSpeed(controller.speed),
                    fontSize = 9.5.sp,
                    color = Color(0xD9FFFFFF),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0x22FFFFFF))
                        .clickable { speedMenuOpen = true }
                        .padding(horizontal = 7.dp, vertical = 4.dp),
                )
                DropdownMenu(
                    expanded = speedMenuOpen,
                    onDismissRequest = { speedMenuOpen = false },
                ) {
                    PreviewVideoSpeeds.forEach { speed ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = formatSpeed(speed),
                                    fontSize = 11.sp,
                                    color = if (speed == controller.speed) LucernaColors.Accent else LucernaColors.TextPrimary,
                                )
                            },
                            onClick = {
                                controller.setPlaybackSpeed(speed)
                                speedMenuOpen = false
                            },
                        )
                    }
                }
            }
        }

        val frame = framePreview
        val controls = controlsBounds
        val slider = sliderBounds
        if (dragging && frame != null && sliderWidthPx > 0 && controls != null && slider != null) {
            val density = LocalDensity.current
            // 预览按视频比例显示，高度固定 150dp
            val aspect = frame.width.toFloat() / frame.height.toFloat()
            val previewHeight = 150.dp
            val previewWidth = previewHeight * aspect
            val previewWidthPx = with(density) { previewWidth.toPx() }
            val previewHeightPx = with(density) { previewHeight.toPx() }
            val sliderLeft = slider.left - controls.left
            val sliderTop = slider.top - controls.top
            // 用当前拖动进度定位，浮窗始终贴着滑块走；帧解码完成后再换内容，不拖着框等帧
            val centerX = progress.coerceIn(0f, 1f) * sliderWidthPx
            val targetX = (centerX - previewWidthPx / 2f)
                .coerceIn(0f, (sliderWidthPx - previewWidthPx).coerceAtLeast(0f))
            // 预览浮层必须脱离外层 Box 的尺寸计算，否则预览一出现就会把控制条那一行顶上去
            Box(modifier = Modifier.matchParentSize()) {
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (sliderLeft + targetX).roundToInt(),
                                y = (sliderTop - previewHeightPx - 8.dp.toPx()).roundToInt(),
                            )
                        }
                        // matchParentSize 只给到控制行（约 44dp）高的固定约束，
                        // 不放开约束的话 150dp 的预览会被压成控制行的高度
                        .wrapContentSize(Alignment.TopStart, unbounded = true)
                        .size(previewWidth, previewHeight)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black)
                        .border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(6.dp)),
                ) {
                    Image(
                        bitmap = frame,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

private fun formatVideoTime(millis: Long): String {
    val totalSeconds = millis.coerceAtLeast(0L) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "$hours:${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
    } else {
        "${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
    }
}

private fun formatSpeed(speed: Float): String =
    if (speed == speed.toInt().toFloat()) "${speed.toInt()}×" else "${speed}×"

@Composable
private fun ZoomButton(
    positive: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(LucernaColors.ControlSurface)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (positive) PlusGlyph(Modifier.size(9.dp))
        else MinusGlyph(Modifier.size(9.dp))
    }
}

/**
 * 按 zoom 放大子内容并平移。
 *
 * 用布局尺寸缩放而不是 graphicsLayer，原生视频表面（MediaMP）也能跟着变大。
 */
@Composable
private fun ScaledViewport(
    zoom: Float,
    pan: Offset,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val width = constraints.maxWidth.coerceAtLeast(1)
        val height = constraints.maxHeight.coerceAtLeast(1)
        val childWidth = (width * zoom).roundToInt().coerceAtLeast(1)
        val childHeight = (height * zoom).roundToInt().coerceAtLeast(1)
        val placeable = measurables.firstOrNull()?.measure(Constraints.fixed(childWidth, childHeight))
        layout(width, height) {
            if (placeable != null) {
                val dx = ((width - childWidth) / 2f + pan.x).roundToInt()
                val dy = ((height - childHeight) / 2f + pan.y).roundToInt()
                placeable.place(dx, dy)
            }
        }
    }
}

/**
 * 以 [focus]（预览区坐标，像素）为中心缩放到 [targetZoom]，返回新的平移量。
 *
 * 画面按 [currentZoom] 缩放后居中绘制、再平移 [pan]：预览区坐标 p 对应的内容坐标为
 * `(p - 中心 - pan) / zoom + 中心`。要让 [focus] 下的内容在缩放后仍停在 [focus]，
 * 新平移量必须满足 `factor * pan + (1 - factor) * (focus - 中心)`（factor = 新 / 旧缩放）。
 */
internal fun anchoredPan(
    pan: Offset,
    currentZoom: Float,
    targetZoom: Float,
    viewportSize: IntSize,
    focus: Offset,
): Offset {
    val center = Offset(viewportSize.width / 2f, viewportSize.height / 2f)
    val factor = targetZoom / currentZoom
    val shifted = Offset(
        x = factor * pan.x + (1f - factor) * (focus.x - center.x),
        y = factor * pan.y + (1f - factor) * (focus.y - center.y),
    )
    return clampPan(shifted, viewportSize, targetZoom)
}

/** 平移不能超过缩放后多出来的那部分，避免画面边缘露出空白。 */
internal fun clampPan(
    pan: Offset,
    viewportSize: IntSize,
    zoom: Float,
): Offset {
    val maxX = (viewportSize.width * (zoom - 1f) / 2f).coerceAtLeast(0f)
    val maxY = (viewportSize.height * (zoom - 1f) / 2f).coerceAtLeast(0f)
    return Offset(
        // 原始大小时没有可平移空间，直接归零（避免得到 -0.0）
        x = if (maxX > 0f) pan.x.coerceIn(-maxX, maxX) else 0f,
        y = if (maxY > 0f) pan.y.coerceIn(-maxY, maxY) else 0f,
    )
}
