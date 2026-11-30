@file:OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)

package com.lucerna.ui.pages

import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.ContextMenuState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lucerna.core.files.BrowserEntry
import com.lucerna.core.files.FileBrowser
import com.lucerna.core.files.ImportFilter
import com.lucerna.core.media.MediaFormats
import com.lucerna.core.model.WallpaperType
import com.lucerna.ui.components.FolderGlyph
import com.lucerna.ui.components.GhostButton
import com.lucerna.ui.components.PhotoGlyph
import com.lucerna.ui.components.PillButton
import com.lucerna.ui.components.PrimaryButton
import com.lucerna.ui.components.UpGlyph
import com.lucerna.ui.components.VideoGlyph
import com.lucerna.ui.i18n.LocalStrings
import com.lucerna.ui.state.ImportPreviewTarget
import com.lucerna.ui.state.LucernaState
import com.lucerna.ui.theme.LucernaColors
import com.lucerna.ui.theme.LucernaMetrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** 导入页点选文件的方式，对应 macOS Finder 的普通点击 / Shift / Command。 */
internal enum class FileSelectionMode {
    REPLACE,
    EXTEND,
    TOGGLE,
}

internal data class FileSelection(
    val selected: Set<String>,
    /** 下一次 Shift 范围选择的起点；按住 Shift 改范围时保持不变。 */
    val anchor: String?,
    /**
     * Shift 连选的基准：开始这次 Shift 之前的选择。
     *
     * Shift 只替换「锚点到点击项」这一段范围，范围之外之前选中的文件（例如用 Command
     * 逐个点选的）必须保留，所以范围选择的结果是 [base] 与范围求并集。
     */
    val base: Set<String>,
)

/**
 * 按 macOS Finder 的规则更新文件选择。
 *
 * [visibleFiles] 是当前列表里可选文件的路径（按显示顺序）；范围选择只跨越这些文件。
 * [base] 是一次 Shift 连选开始前的选择，不传时按「当前选择」处理。
 */
internal fun applyFileSelection(
    current: Set<String>,
    anchor: String?,
    visibleFiles: List<String>,
    clicked: String,
    mode: FileSelectionMode,
    base: Set<String> = current,
): FileSelection = when (mode) {
    FileSelectionMode.REPLACE -> FileSelection(
        selected = setOf(clicked),
        anchor = clicked,
        base = setOf(clicked),
    )

    FileSelectionMode.TOGGLE -> {
        val selected = if (clicked in current) current - clicked else current + clicked
        FileSelection(
            selected = selected,
            // Command 点选后锚点跟着走，下一次 Shift 从这里开始扩
            anchor = clicked,
            base = selected,
        )
    }

    FileSelectionMode.EXTEND -> {
        val anchorIndex = anchor?.let(visibleFiles::indexOf) ?: -1
        val clickedIndex = visibleFiles.indexOf(clicked)
        if (anchorIndex < 0 || clickedIndex < 0) {
            FileSelection(
                selected = setOf(clicked),
                anchor = clicked,
                base = setOf(clicked),
            )
        } else {
            val from = minOf(anchorIndex, clickedIndex)
            val to = maxOf(anchorIndex, clickedIndex)
            FileSelection(
                // 只重算锚点到点击项的这段范围，之前 Command 选中的其余文件保持选中
                selected = base + visibleFiles.subList(from, to + 1),
                anchor = anchor,
                base = base,
            )
        }
    }
}

/** 「导入」页：面板内嵌的文件浏览器，不弹系统对话框。 */
@Composable
fun ImportPage(
    state: LucernaState,
) {
    val scope = rememberCoroutineScope()
    var dir by remember { mutableStateOf(File(state.settings.importDir ?: System.getProperty("user.home"))) }
    var filter by remember { mutableStateOf(ImportFilter.ALL) }
    var entries by remember { mutableStateOf<List<BrowserEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var selection by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectionAnchor by remember { mutableStateOf<String?>(null) }
    // Shift 连选的基准：这段范围之外，之前 Command 点选的文件不会被清掉
    var selectionBase by remember { mutableStateOf<Set<String>>(emptySet()) }
    // 双击时第二次按下不该再改一次选择（Cmd 双击会被切换两次）
    var lastPressPath by remember { mutableStateOf<String?>(null) }
    var lastPressAt by remember { mutableStateOf(0L) }
    // 常用位置在进程内不会变，避免每次重组都去 stat 一遍文件系统
    val roots = remember { FileBrowser.roots() }
    val strings = LocalStrings.current
    // 列表里可以导入、也可以预览的文件，顺序与显示顺序一致；
    // 只有目录内容变化时才重新过滤，点选 / 悬停不会重复扫列表
    val previewableFiles = remember(entries) { entries.filter { !it.isDirectory && it.type != null } }
    val fileCount = remember(entries) { entries.count { !it.isDirectory } }

    LaunchedEffect(
        key1 = dir,
        key2 = filter,
    ) {
        loading = true
        selection = emptySet()
        selectionAnchor = null
        selectionBase = emptySet()
        lastPressPath = null
        entries = withContext(Dispatchers.IO) { FileBrowser.list(dir, filter) }
        loading = false
    }

    // 空格预览的目标跟着选中项走：整组选中文件一起进预览，先显示最后点选的那个
    LaunchedEffect(selection, entries) {
        val targets = previewableFiles.filter { it.path in selection }.mapNotNull { entry ->
            entry.type?.let { ImportPreviewTarget(entry.file, it) }
        }
        val focus = selectionAnchor?.takeIf { it in selection }
        state.updateImportPreviewTargets(targets, focus)
    }
    // 切到别的分页 / 关掉面板时，页面会被移出组合；别让空格还预览一个已经看不见的选中项
    DisposableEffect(Unit) {
        onDispose { state.updateImportPreviewTargets(emptyList(), null) }
    }

    fun navigate(target: File) {
        if (!target.isDirectory) return
        dir = target
        state.rememberImportDir(target)
    }

    /** 双击文件：预览当前选中的整组文件，先显示双击的这一个。 */
    fun previewEntry(entry: BrowserEntry) {
        val clicked = entry.type?.let { ImportPreviewTarget(entry.file, it) } ?: return
        val targets = previewableFiles
            .filter { it.path in selection }
            .mapNotNull { it.type?.let { type -> ImportPreviewTarget(it.file, type) } }
        val group = if (targets.any { it.file.absolutePath == clicked.file.absolutePath }) {
            targets
        } else {
            listOf(clicked)
        }
        val start = group.indexOfFirst { it.file.absolutePath == clicked.file.absolutePath }
        state.previewImportFiles(group, start.coerceAtLeast(0))
    }

    fun pressEntry(entry: BrowserEntry, modifiers: PointerKeyboardModifiers) {
        if (entry.isDirectory) return
        val now = System.currentTimeMillis()
        val secondClick = lastPressPath == entry.path && now - lastPressAt <= 400L
        lastPressPath = entry.path
        lastPressAt = now
        if (secondClick) return
        val mode = when {
            modifiers.isShiftPressed -> FileSelectionMode.EXTEND
            modifiers.isMetaPressed || modifiers.isCtrlPressed -> FileSelectionMode.TOGGLE
            else -> FileSelectionMode.REPLACE
        }
        val next = applyFileSelection(
            current = selection,
            anchor = selectionAnchor,
            visibleFiles = previewableFiles.map { it.path },
            clicked = entry.path,
            mode = mode,
            base = selectionBase,
        )
        selection = next.selected
        selectionAnchor = next.anchor
        selectionBase = next.base
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(LucernaMetrics.SecondaryGap),
        ) {
            roots.forEach { root ->
                PillButton(
                    text = strings.rootLabel(root.kind),
                    selected = dir.absolutePath == root.file.absolutePath,
                    onClick = { navigate(root.file) },
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(LucernaColors.SurfaceMuted)
                    .border(1.dp, LucernaColors.Border, RoundedCornerShape(7.dp))
                    .clickable { navigate(FileBrowser.parentOf(dir)) },
                contentAlignment = Alignment.Center,
            ) {
                UpGlyph(Modifier.size(11.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = dir.absolutePath,
                fontSize = 10.sp,
                color = LucernaColors.TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(LucernaMetrics.SecondaryGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ImportFilter.entries.forEach { option ->
                PillButton(
                    text = strings.importFilterLabel(option),
                    selected = filter == option,
                    onClick = { filter = option },
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = strings.fileCount(fileCount),
                fontSize = 9.5.sp,
                color = LucernaColors.TextTertiary,
            )
        }
        Spacer(Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(LucernaColors.SurfaceFaint)
                .border(1.dp, LucernaColors.Border, RoundedCornerShape(10.dp)),
        ) {
            when {
                loading -> Text(
                    text = strings.readingDirectory,
                    fontSize = 11.sp,
                    color = LucernaColors.TextTertiary,
                    modifier = Modifier.align(Alignment.Center),
                )

                entries.isEmpty() -> Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = strings.noImportableFiles,
                        fontSize = 11.sp,
                        color = LucernaColors.TextSecondary,
                    )
                    Text(
                        text = strings.supportedFormats,
                        fontSize = 9.5.sp,
                        color = LucernaColors.TextTertiary,
                    )
                }

                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(entries, key = { it.path }) { entry ->
                        BrowserRow(
                            entry = entry,
                            selected = entry.path in selection,
                            onPress = { modifiers -> pressEntry(entry, modifiers) },
                            onOpenDirectory = { navigate(entry.file) },
                            onDoubleClick = { previewEntry(entry) },
                            onPreview = {
                                entry.type?.let { type ->
                                    state.previewFile(entry.file, type)
                                }
                            },
                            onReveal = { state.revealFile(entry.path) },
                        )
                    }
                }
            }

            val busy = state.busyMessage
            if (busy != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(LucernaColors.Veil),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = busy,
                        fontSize = 11.sp,
                        color = LucernaColors.Accent,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))

        // 「导入全部」用的文件列表跟着目录内容走，不必每次重组都重新映射一遍
        val importableFiles = remember(previewableFiles) { previewableFiles.map { it.file } }
        // 三个按钮共用同一个宽度：等分时不会因为取整出现 1px 差；按钮之间 8dp
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val buttonWidth = (maxWidth - 8.dp * 2) / 3f
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GhostButton(
                    text = strings.clear,
                    modifier = Modifier.width(buttonWidth),
                    enabled = selection.isNotEmpty(),
                    height = 38.dp,
                ) {
                    selection = emptySet()
                }
                PrimaryButton(
                    text = strings.importCount(selection.size),
                    enabled = selection.isNotEmpty() && state.busyMessage == null,
                    modifier = Modifier.width(buttonWidth),
                    onClick = {
                        val files = selection.map { File(it) }
                        scope.launch { state.importFiles(files) }
                    },
                )
                PrimaryButton(
                    text = strings.importAll,
                    enabled = importableFiles.isNotEmpty() && state.busyMessage == null,
                    modifier = Modifier.width(buttonWidth),
                    onClick = {
                        scope.launch { state.importFiles(importableFiles) }
                    },
                )
            }
        }
    }
}

@Composable
private fun BrowserRow(
    entry: BrowserEntry,
    selected: Boolean,
    onPress: (PointerKeyboardModifiers) -> Unit,
    onOpenDirectory: () -> Unit,
    onDoubleClick: () -> Unit,
    onPreview: () -> Unit,
    onReveal: () -> Unit,
) {
    if (entry.isDirectory) {
        BrowserRowContent(
            entry = entry,
            selected = selected,
            onPress = onPress,
            onOpenDirectory = onOpenDirectory,
            onDoubleClick = onDoubleClick,
        )
        return
    }
    // 文件行右键：预览 / 在系统文件管理器里定位
    val strings = LocalStrings.current
    ContextMenuArea(
        items = {
            listOf(
                ContextMenuItem(strings.preview) { onPreview() },
                ContextMenuItem(strings.openFileLocation) { onReveal() },
            )
        },
        state = remember(entry.path) { ContextMenuState() },
    ) {
        BrowserRowContent(
            entry = entry,
            selected = selected,
            onPress = onPress,
            onOpenDirectory = onOpenDirectory,
            onDoubleClick = onDoubleClick,
        )
    }
}

@Composable
private fun BrowserRowContent(
    entry: BrowserEntry,
    selected: Boolean,
    onPress: (PointerKeyboardModifiers) -> Unit,
    onOpenDirectory: () -> Unit,
    onDoubleClick: () -> Unit,
) {
    // pointerInput 只在 key 变化时重建，用 rememberUpdatedState 保证拿到的是最新回调
    val latestPress by rememberUpdatedState(onPress)
    val latestOpen by rememberUpdatedState(onOpenDirectory)
    val latestDoubleClick by rememberUpdatedState(onDoubleClick)
    // 图片只读文件头里的宽高，不整张解码；视频要启动播放器才能知道尺寸，列表里只显示大小
    val imageSize by produceState<Pair<Int, Int>?>(initialValue = null, entry.path) {
        value = if (!entry.isDirectory && entry.type == WallpaperType.IMAGE) {
            withContext(Dispatchers.IO) { MediaFormats.imageSize(entry.file) }
        } else {
            null
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .background(if (selected) LucernaColors.AccentSoft else Color.Transparent)
            // 按下鼠标就改选择（和 Finder 一样不等到抬起）；双击的第二次按下跳过
            .onPointerEvent(PointerEventType.Press) { event ->
                if (event.buttons.isPrimaryPressed) latestPress(event.keyboardModifiers)
            }
            .pointerInput(entry.path) {
                if (entry.isDirectory) {
                    detectTapGestures(onTap = { latestOpen() })
                } else {
                    detectTapGestures(onDoubleTap = { latestDoubleClick() })
                }
            }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (entry.isDirectory) {
            FolderGlyph(Modifier.size(15.dp))
        } else if (entry.type == WallpaperType.VIDEO) {
            VideoGlyph(
                modifier = Modifier.size(15.dp),
                color = LucernaColors.Info,
            )
        } else {
            PhotoGlyph(
                modifier = Modifier.size(15.dp),
                color = LucernaColors.Success,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = entry.name,
            fontSize = 11.sp,
            color = if (selected) LucernaColors.Accent else LucernaColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (!entry.isDirectory) {
            val dimensions = imageSize?.let { "${it.first}×${it.second}" }
            // 尺寸与大小之间不再用分隔符，整体贴右对齐
            val meta = listOfNotNull(dimensions, FileBrowser.humanSize(entry.size)).joinToString("  ")
            Spacer(Modifier.width(8.dp))
            Text(
                text = meta,
                fontSize = 9.sp,
                color = LucernaColors.TextTertiary,
                textAlign = TextAlign.End,
                maxLines = 1,
                softWrap = false,
            )
        } else {
            Text(
                text = "›",
                fontSize = 14.sp,
                color = LucernaColors.TextTertiary,
            )
        }
    }
}
