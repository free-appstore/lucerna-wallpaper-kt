@file:OptIn(ExperimentalComposeUiApi::class)

package com.lucerna.ui.pages

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import com.lucerna.core.files.FileBrowser
import com.lucerna.core.model.ColorFill
import com.lucerna.core.model.WallpaperItem
import com.lucerna.core.model.WallpaperType
import com.lucerna.core.render.ColorRenderer
import com.lucerna.ui.components.CloseGlyph
import com.lucerna.ui.components.EmptyHint
import com.lucerna.ui.components.PillButton
import com.lucerna.ui.components.PlayGlyph
import com.lucerna.ui.i18n.LocalStrings
import com.lucerna.ui.state.LucernaState
import com.lucerna.ui.state.MineFilter
import com.lucerna.ui.theme.LucernaColors
import com.lucerna.ui.theme.LucernaMetrics
import java.io.File
import java.util.*

/** 「我的」页：顶部二级分类切换，下方是所选类型的图库。 */
@Composable
fun MinePage(
    state: LucernaState,
) {
    // 图库 / 色彩列表只在数据变化时重新过滤：切换分类或悬停卡片不必再扫一遍整个列表
    val libraryItems = state.items
    val images = remember(libraryItems) { libraryItems.filter { it.type == WallpaperType.IMAGE } }
    val videos = remember(libraryItems) { libraryItems.filter { it.type == WallpaperType.VIDEO } }
    val colors = state.savedColors
    val strings = LocalStrings.current

    if (images.isEmpty() && videos.isEmpty() && colors.isEmpty()) {
        Column(Modifier.fillMaxSize()) {
            EmptyHint(
                title = strings.emptyLibraryTitle,
                detail = strings.emptyLibraryDetail,
            )
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        MineFilterBar(
            current = state.mineFilter,
            counts = mapOf(
                MineFilter.IMAGE to images.size,
                MineFilter.VIDEO to videos.size,
                MineFilter.COLOR to colors.size,
            ),
            onSelect = state::selectMineFilter,
        )
        when (state.mineFilter) {
            MineFilter.IMAGE -> if (images.isEmpty()) {
                EmptyHint(
                    title = strings.noImagesTitle,
                    detail = strings.noImagesDetail,
                )
            } else {
                TwoColumnGrid(images) { item ->
                    WallpaperCard(
                        item = item,
                        selected = state.settings.currentWallpaperId == item.id && !state.usingColor,
                        onApply = { state.applyItem(item) },
                        onPreview = { state.openPreview(item) },
                        onReveal = { state.openItemLocation(item) },
                        onRemove = { state.removeItem(item) },
                        onHoverChange = { hovering -> state.hoverItem(if (hovering) item else null) },
                    )
                }
            }

            MineFilter.VIDEO -> if (videos.isEmpty()) {
                EmptyHint(
                    title = strings.noVideosTitle,
                    detail = strings.noVideosDetail,
                )
            } else {
                TwoColumnGrid(videos) { item ->
                    WallpaperCard(
                        item = item,
                        selected = state.settings.currentWallpaperId == item.id && !state.usingColor,
                        onApply = { state.applyItem(item) },
                        onPreview = { state.openPreview(item) },
                        onReveal = { state.openItemLocation(item) },
                        onRemove = { state.removeItem(item) },
                        onHoverChange = { hovering -> state.hoverItem(if (hovering) item else null) },
                    )
                }
            }

            MineFilter.COLOR -> if (colors.isEmpty()) {
                EmptyHint(
                    title = strings.noColorsTitle,
                    detail = strings.noColorsDetail,
                )
            } else {
                TwoColumnGrid(colors) { fill ->
                    ColorCard(
                        fill = fill,
                        selected = fill == state.activeColor,
                        state = state,
                    )
                }
            }
        }
    }
}

/**
 * 二级分类切换：三枚小胶囊，靠左排列，尺寸与「导入」页的胶囊一致。
 *
 * 和一级分页条刻意拉开差距：不做整条底框、不做滑动指示器，也没有任何动画；
 * 选中项只是换成琥珀色底和文字。
 */
@Composable
private fun MineFilterBar(
    current: MineFilter,
    counts: Map<MineFilter, Int>,
    onSelect: (MineFilter) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(LucernaMetrics.SecondaryGap),
    ) {
        val strings = LocalStrings.current
        MineFilter.entries.forEach { filter ->
            PillButton(
                text = strings.mineFilterLabel(filter),
                count = counts[filter] ?: 0,
                selected = filter == current,
                onClick = { onSelect(filter) },
            )
        }
    }
}

/** 两列卡片；最后一行只有一张时用占位保持半宽。 */
@Composable
private fun <T> TwoColumnGrid(
    entries: List<T>,
    itemContent: @Composable (T) -> Unit,
) {
    // 分行结果跟着列表走：列表没变就不必每次重组都重新 chunked 一份
    val rows = remember(entries) { entries.chunked(2) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(rows) { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowItems.forEach { item ->
                    Box(Modifier.weight(1f)) {
                        itemContent(item)
                    }
                }
                if (rowItems.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun WallpaperCard(
    item: WallpaperItem,
    selected: Boolean,
    onApply: () -> Unit,
    onPreview: () -> Unit,
    onReveal: () -> Unit,
    onRemove: () -> Unit,
    onHoverChange: (Boolean) -> Unit,
) {
    val menuState = remember { ContextMenuState() }
    val strings = LocalStrings.current
    var hovering by remember { mutableStateOf(false) }
    ContextMenuArea(
        items = {
            listOf(
                ContextMenuItem(strings.preview) { onPreview() },
                ContextMenuItem(strings.setAsWallpaper) { onApply() },
                ContextMenuItem(strings.openFileLocation) { onReveal() },
                ContextMenuItem(strings.removeFromLibrary) { onRemove() },
            )
        },
        state = menuState,
    ) {
        HoverTrackingBox(
            onHoverChange = { hoveringNow ->
                hovering = hoveringNow
                onHoverChange(hoveringNow)
            },
        ) {
            CardShell(
                selected = selected,
                onClick = onApply,
            ) {
                val thumbnailFile = item.thumbnail?.let(::File)?.takeIf { it.isFile }
                val imageFile = thumbnailFile ?: if (item.type == WallpaperType.IMAGE) File(item.path) else null
                if (imageFile != null) {
                    val context = LocalPlatformContext.current
                    val request = remember(imageFile.path, item.thumbnailFrameMs, imageFile.lastModified()) {
                        ImageRequest.Builder(context)
                            .data(imageFile)
                            // 缩略图重新生成时文件路径可能不变，用帧时间和 mtime 让 Coil 不使用旧缓存
                            .memoryCacheKey("${imageFile.path}#${item.thumbnailFrameMs ?: imageFile.lastModified()}")
                            .build()
                    }
                    AsyncImage(
                        model = request,
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    VideoPlaceholder(item)
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.45f to Color.Transparent,
                                1f to Color(0xE6000000),
                            ),
                        ),
                )
                // 底部一行：格式贴左，尺寸 · 大小贴右
                val meta = remember(item.path, item.width, item.height) { fileMeta(item) }
                val format = remember(item.path) { formatLabel(item.path) }
                CardFooter(
                    left = format,
                    right = meta,
                    modifier = Modifier.align(Alignment.BottomStart),
                )
                if (hovering) {
                    RemoveButton(
                        description = strings.removeFromLibrary,
                        onClick = onRemove,
                        modifier = Modifier.align(Alignment.TopEnd).padding(7.dp),
                    )
                } else if (item.type == WallpaperType.VIDEO) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(7.dp)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(Color(0x99000000)),
                        contentAlignment = Alignment.Center,
                    ) {
                        PlayGlyph(Modifier.size(8.dp), color = LucernaColors.TextOnScrim)
                    }
                }
            }
        }
    }
}

/** 卡片底部的一行信息；左侧自动省略，右侧保持完整。 */
@Composable
private fun CardFooter(
    left: String,
    right: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 9.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = left,
            fontSize = 8.5.sp,
            color = LucernaColors.TextOnScrim.copy(alpha = 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (right.isNotEmpty()) {
            Spacer(Modifier.size(8.dp))
            Text(
                text = right,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = LucernaColors.TextOnScrim,
                maxLines = 1,
            )
        }
    }
}

/** 悬停时右上角的移除按钮。 */
@Composable
private fun RemoveButton(
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(Color(0x59000000))
            .semantics { contentDescription = description }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        CloseGlyph(Modifier.size(8.dp), color = Color.White)
    }
}

/** 文件后缀的大写格式；JPG 统一显示成 JPEG。 */
private fun formatLabel(path: String): String {
    val extension = File(path).extension.uppercase(Locale.US)
    return if (extension == "JPG") "JPEG" else extension
}

/** 图片 / 视频卡片底部的元信息：宽×高 · 文件大小。 */
private fun fileMeta(item: WallpaperItem): String = buildList {
    val width = item.width
    val height = item.height
    if (width != null && height != null && width > 0 && height > 0) {
        add("${width}×$height")
    }
    val bytes = runCatching { File(item.path).length() }.getOrDefault(0L)
    if (bytes > 0L) add(FileBrowser.humanSize(bytes))
}.joinToString(" · ")

/** 视频没有缩略图时用的一张小插画。 */
@Composable
private fun VideoPlaceholder(
    item: WallpaperItem,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(
                        LucernaColors.PlaceholderTop,
                        LucernaColors.PlaceholderMid,
                        LucernaColors.PlaceholderBottom,
                    ),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(Color(0x33FFC46B))
                .border(1.dp, Color(0x66FFC46B), RoundedCornerShape(13.dp)),
            contentAlignment = Alignment.Center,
        ) {
            PlayGlyph(
                modifier = Modifier.size(10.dp),
                color = LucernaColors.Accent,
            )
        }
    }
}

/** 「我的」里保存下来的一份色彩壁纸。 */
@Composable
private fun ColorCard(
    fill: ColorFill,
    selected: Boolean,
    state: LucernaState,
) {
    val bitmap = remember(fill) {
        ColorRenderer.render(fill, 360, 240).toComposeImageBitmap()
    }
    val menuState = remember { ContextMenuState() }
    val strings = LocalStrings.current
    var hovering by remember { mutableStateOf(false) }
    ContextMenuArea(
        items = {
            listOf(
                ContextMenuItem(strings.preview) { state.previewColor(fill) },
                ContextMenuItem(strings.setAsWallpaper) { state.applyColor(fill) },
                ContextMenuItem(strings.edit) { state.editColor(fill) },
                ContextMenuItem(strings.removeFromColors) { state.removeSavedColor(fill) },
            )
        },
        state = menuState,
    ) {
        HoverTrackingBox(
            onHoverChange = { hoveringNow ->
                hovering = hoveringNow
                state.hoverColor(if (hoveringNow) fill else null)
            },
        ) {
            CardShell(
                selected = selected,
                onClick = { state.applyColor(fill) },
            ) {
                Image(
                    bitmap = bitmap,
                    contentDescription = strings.colorWallpaper,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier.fillMaxSize().background(
                        Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color(0xD9000000)),
                    ),
                )
                // 底部一行：类别在左，颜色数量 / 角度 / 阶数贴右
                CardFooter(
                    left = strings.colorKindLabel(fill.kind),
                    right = strings.colorCardMeta(fill),
                    modifier = Modifier.align(Alignment.BottomStart),
                )
                if (hovering) {
                    RemoveButton(
                        description = strings.removeFromColors,
                        onClick = { state.removeSavedColor(fill) },
                        modifier = Modifier.align(Alignment.TopEnd).padding(7.dp),
                    )
                }
            }
        }
    }
}

/**
 * 记录鼠标是否停在卡片上：空格预览优先用悬停的卡片。
 *
 * 只包一层 Box，不改变卡片尺寸与布局。
 */
@Composable
private fun HoverTrackingBox(
    onHoverChange: (Boolean) -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .onPointerEvent(PointerEventType.Enter) { onHoverChange(true) }
            .onPointerEvent(PointerEventType.Exit) { onHoverChange(false) },
    ) {
        content()
    }
}

/** 统一卡片外框：圆角、描边、选中高亮。 */
@Composable
private fun CardShell(
    selected: Boolean,
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1.52f)
            .clip(RoundedCornerShape(11.dp))
            .background(LucernaColors.CardStrong)
            .border(
                if (selected) 1.5.dp else 1.dp,
                if (selected) LucernaColors.Accent else LucernaColors.Border,
                RoundedCornerShape(11.dp),
            )
            .clickable(onClick = onClick),
    ) {
        content()
        if (selected) {
            Text(
                text = LocalStrings.current.inUse,
                fontSize = 8.sp,
                color = LucernaColors.OnAccent,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(7.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(LucernaColors.Accent)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}
