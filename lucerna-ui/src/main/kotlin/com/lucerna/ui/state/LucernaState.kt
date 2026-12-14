package com.lucerna.ui.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.lucerna.core.actions.WallpaperActions
import com.lucerna.core.i18n.LanguageJson
import com.lucerna.core.media.Importer
import com.lucerna.core.media.VideoThumbnailer
import com.lucerna.core.media.deleteLibraryFiles
import com.lucerna.core.model.*
import com.lucerna.core.paths.AppPaths
import com.lucerna.core.store.LibraryStore
import com.lucerna.core.store.SettingsStore
import com.lucerna.core.util.MemoryStats
import com.lucerna.ui.i18n.Strings
import com.lucerna.ui.i18n.TranslationKeys
import com.lucerna.ui.preview.COLOR_PREVIEW_HEIGHT
import com.lucerna.ui.preview.COLOR_PREVIEW_WIDTH
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.awt.MouseInfo
import java.awt.Point
import java.io.File
import java.util.*

/** 面板顶部的四个分页。 */
enum class PanelTab {
    MINE,
    COLOR,
    IMPORT,
    SETTINGS,
}

/** 「我的」页顶部的二级分类。 */
enum class MineFilter {
    IMAGE,
    VIDEO,
    COLOR,
}

/** 请求打开预览窗口。 */
data class PreviewRequest(
    /** 预览列表：导入页多选时会一次预览多个文件，左侧缩略图列表可在它们之间切换。 */
    val items: List<WallpaperItem>,
    /** 打开时先显示第几个。 */
    val index: Int = 0,
    /** 触发预览时鼠标的屏幕坐标；预览窗口的展开动画以它为原点。 */
    val anchor: Point? = null,
    /** 非空时预览的是这条色彩壁纸：不读文件，直接在预览窗口里按 [item] 的宽高渲染。 */
    val colorFill: ColorFill? = null,
) {
    constructor(
        item: WallpaperItem,
        anchor: Point? = null,
        colorFill: ColorFill? = null,
    ) : this(listOf(item), 0, anchor, colorFill)

    val item: WallpaperItem get() = items[index.coerceIn(0, items.lastIndex.coerceAtLeast(0))]
}

/** 导入页里当前选中、可以按空格预览的文件。 */
data class ImportPreviewTarget(
    val file: File,
    val type: WallpaperType,
)

/** 刚刚被移除、等待撤销的内容；撤销窗口结束后图片 / 视频文件才真正删除。 */
sealed interface PendingRemoval {
    data class Item(val item: WallpaperItem) : PendingRemoval
    data class Color(val fill: ColorFill, val index: Int) : PendingRemoval
}

/**
 * 正在编辑的一条已保存色彩。
 *
 * [original] 用来在 [LucernaState.finishColorEdit] 时原位替换，[previousDraft] 是
 * 进入编辑前的草稿，「取消」时原样还原。
 */
data class ColorEdit(
    val original: ColorFill,
    val previousDraft: ColorFill,
)

/**
 * 颜色页「预览」前的桌面壁纸快照。
 *
 * 预览只临时把草稿铺到桌面，不写入设置、不加入「我的 - 颜色」；
 * 点「还原」时按这份快照把壁纸切回去。
 */
data class ColorPreviewBackup(
    val currentWallpaperId: String?,
    val currentSource: WallpaperSource,
    val colorFill: ColorFill,
)

/** 语言相关操作留下的撤销点。 */
sealed interface PendingLanguageChange {
    /** 从 [previousId] 切换到当前语言。 */
    data class Switch(val previousId: String) : PendingLanguageChange

    /** 删除了一条自定义语言；[index] 用来撤销时放回原来的位置。 */
    data class Delete(
        val language: CustomLanguage,
        val index: Int,
        val wasActive: Boolean,
    ) : PendingLanguageChange
}

/**
 * 设置页当前显示的子页面。
 *
 * 同一时间只显示一个：[LANGUAGE_LIST] / [LANGUAGE_EDITOR] 是语言的两级页面，
 * [FORMATS] 是「壁纸」分组里的格式支持页，[ROOT] 是设置根页面。
 */
enum class SettingsSubpage {
    ROOT,
    LANGUAGE_LIST,
    LANGUAGE_EDITOR,
    FORMATS,
}

/** 语言列表里的一行。 */
data class LanguageEntry(
    val id: String,
    val name: String,
    val custom: Boolean,
    val selected: Boolean,
    val default: Boolean = false,
)

/**
 * 自定义语言编辑器的草稿。
 *
 * [savedName] / [savedValues] 是进入编辑器时的状态，重置按钮回到这里；
 * [previewing] 表示已经点过「应用」，当前界面正在使用这份草稿。
 */
data class LanguageDraft(
    val id: String,
    val isNew: Boolean,
    val name: String,
    val base: Language,
    val values: Map<String, String>,
    val savedName: String,
    val savedValues: Map<String, String>,
    val previewing: Boolean = false,
) {
    fun toLanguage(): CustomLanguage = CustomLanguage(
        id = id,
        name = name.trim(),
        base = base,
        translations = values.filterKeys { it in TranslationKeys.ALL },
    )
}

/** 导出语言 JSON 时文件名里不允许出现的字符，统一替换成连字符。 */
private val UnsafeFileNameChars = Regex("[^A-Za-z0-9._-]+")

/**
 * 面板的界面状态。
 *
 * 只依赖 core 的存储与动作接口，测试时可以传入假实现直接渲染。
 */
class LucernaState(
    val paths: AppPaths,
    private val settingsStore: SettingsStore,
    private val libraryStore: LibraryStore,
    val actions: WallpaperActions,
    private val importer: Importer,
    private val videoThumbnailer: VideoThumbnailer? = null,
    private val onPreviewRequest: (PreviewRequest) -> Unit = {},
) {
    var tab by mutableStateOf(PanelTab.MINE)

    var settings by mutableStateOf(settingsStore.load())
        private set

    var library by mutableStateOf(libraryStore.load())
        private set

    /** 色彩页的实时草稿，点“应用”后才写进 settings。 */
    var colorDraft by mutableStateOf(settings.colorFill)
        private set

    /**
     * 非空时色彩页处于「编辑已保存色彩」模式：底部只有「取消 / 修改」，
     * 其它分页被锁住，必须先取消或修改才能离开。
     */
    var colorEdit by mutableStateOf<ColorEdit?>(null)
        private set

    var selectedColorIndex by mutableStateOf(0)

    /** 非空表示颜色页正在预览草稿，底部按钮显示「还原」。 */
    private var colorPreviewBackup by mutableStateOf<ColorPreviewBackup?>(null)

    /** 颜色页是否正在预览草稿。 */
    val isColorPreviewing: Boolean
        get() = colorPreviewBackup != null

    var toast by mutableStateOf<String?>(null)

    /** 非空时底部提示带「还原」按钮；撤销窗口结束后才真正删掉图片 / 视频文件。 */
    var pendingRemoval by mutableStateOf<PendingRemoval?>(null)
        private set

    /** 语言切换 / 删除的撤销点；底部提示的「还原」按钮也复用它。 */
    var pendingLanguageChange by mutableStateOf<PendingLanguageChange?>(null)
        private set

    /** 当前有没有可以撤销的操作。 */
    val canUndo: Boolean
        get() = pendingRemoval != null || pendingLanguageChange != null

    var busyMessage by mutableStateOf<String?>(null)

    private val thumbnailMutex = Mutex()

    /**
     * 导入、抽帧这类会跨分页继续跑的后台任务挂在这里。
     *
     * 不能用页面的 `rememberCoroutineScope`：导入完成会切到「我的」，ImportPage 随即
     * 被销毁，页面作用域一取消，导入协程后面的抽帧就再也不会执行——视频卡片会一直
     * 停在黑色占位图上（数据库里 thumbnail 永远是 null）。
     */
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** 当前语言对应的文案；提示与导入进度都用它。语言切换后整块面板跟着重组。 */
    var strings by mutableStateOf(buildStrings(settings, null))
        private set

    /** 设置页里当前显示的子页面，见 [SettingsSubpage]。 */
    var subpage by mutableStateOf(SettingsSubpage.ROOT)
        private set

    /** 正在编辑的自定义语言；为空表示不在编辑页。 */
    var languageDraft by mutableStateOf<LanguageDraft?>(null)
        private set

    /** 「应用」后的预览语言；非空时当前界面先用它渲染，不写数据库。 */
    private var languagePreview by mutableStateOf<CustomLanguage?>(null)

    /** 「我的」页当前显示的类型。 */
    var mineFilter by mutableStateOf(MineFilter.IMAGE)
        private set

    /** 「我的」页里鼠标正悬停的图片 / 视频；空格预览优先用它。 */
    var hoveredItem by mutableStateOf<WallpaperItem?>(null)
        private set

    /** 「我的」页里鼠标正悬停的色彩壁纸。 */
    var hoveredColor by mutableStateOf<ColorFill?>(null)
        private set

    init {
        // 旧版本只保存了「当前色彩」，没有列表：启动时把这一份补进「我的 - 色彩」
        if (settings.currentSource == WallpaperSource.COLOR && settings.colorFill !in settings.savedColors) {
            settings = settings.copy(savedColors = listOf(settings.colorFill) + settings.savedColors)
            persistSettings()
        }
    }

    /** 当前可选择的语言：前两个是内置中文 / 英文，后面是用户自定义语言。 */
    val languageEntries: List<LanguageEntry>
        get() {
            val current = settings.resolvedLanguageId
            return buildList {
                add(
                    LanguageEntry(
                        Language.ZH.name,
                        Strings.CHINESE,
                        custom = false,
                        selected = current == Language.ZH.name,
                        default = true,
                    ),
                )
                add(LanguageEntry(Language.EN.name, Strings.ENGLISH, custom = false, selected = current == Language.EN.name))
                settings.customLanguages.forEach { language ->
                    add(LanguageEntry(language.id, language.name, custom = true, selected = current == language.id))
                }
            }
        }

    /** 当前语言的显示名称。 */
    val activeLanguageName: String
        get() = languageName(settings.resolvedLanguageId)

    private fun languageName(id: String): String = when (id) {
        Language.ZH.name -> Strings.CHINESE
        Language.EN.name -> Strings.ENGLISH
        else -> settings.customLanguages.firstOrNull { it.id == id }?.name ?: id
    }

    private fun buildStrings(current: Settings, preview: CustomLanguage?): Strings {
        val active = preview ?: current.activeCustomLanguage()
        return Strings(active?.base ?: current.language, active)
    }

    private fun refreshStrings() {
        strings = buildStrings(settings, languagePreview)
    }

    private fun clearLanguagePreview() {
        if (languagePreview == null) return
        languagePreview = null
        refreshStrings()
    }

    val items: List<WallpaperItem> get() = library.items

    /** 「我的 - 色彩」里的色彩壁纸，最近添加的在前。 */
    val savedColors: List<ColorFill> get() = settings.savedColors

    /** 正在使用的色彩；当前壁纸不是色彩时为 null。 */
    val activeColor: ColorFill? get() = if (usingColor) settings.colorFill else null

    fun selectMineFilter(next: MineFilter) {
        mineFilter = next
        hoveredItem = null
        hoveredColor = null
    }

    val usingColor: Boolean
        get() = settings.currentSource == WallpaperSource.COLOR

    fun selectTab(next: PanelTab) {
        // 正在编辑保存的色彩：必须先点「取消」或「修改」回到「我的」，不能直接切走
        if (colorEdit != null && next != PanelTab.COLOR) return
        // 离开颜色页时退出临时预览，把桌面壁纸还原成预览前的那张
        if (next != PanelTab.COLOR) restoreColorPreview()
        // 离开设置页时把子页面收起来，下次进来从设置根页面开始
        if (next != PanelTab.SETTINGS) closeSubpage()
        tab = next
    }

    fun applyItem(item: WallpaperItem) {
        colorPreviewBackup = null
        settings = settings.copy(
            currentWallpaperId = item.id,
            currentSource = WallpaperSource.LIBRARY,
        )
        persistSettings()
        actions.applyLibrary(item)
    }

    fun applyColor(fill: ColorFill) {
        val normalized = fill.normalized()
        colorPreviewBackup = null
        colorDraft = normalized
        settings = settings.copy(colorFill = normalized, currentSource = WallpaperSource.COLOR)
        persistSettings()
        actions.applyColor(normalized)
    }

    /** 「添加并应用」：把当前草稿存进「我的 - 色彩」，同时立刻设为壁纸。 */
    fun addAndApplyColor(fill: ColorFill) {
        val normalized = fill.normalized()
        colorPreviewBackup = null
        colorDraft = normalized
        settings = settings.copy(
            colorFill = normalized,
            currentSource = WallpaperSource.COLOR,
            savedColors = listOf(normalized) + settings.savedColors.filterNot { it == normalized },
        )
        persistSettings()
        actions.applyColor(normalized)
    }

    /**
     * 颜色页「预览」：把当前草稿临时铺到桌面。
     *
     * 只调用平台动作，不写设置、不加入「我的 - 颜色」；[colorPreviewBackup]
     * 记住预览前的壁纸，供 [restoreColorPreview] 还原。
     */
    fun startColorPreview(fill: ColorFill) {
        val normalized = fill.normalized()
        colorDraft = normalized
        if (colorPreviewBackup == null) {
            colorPreviewBackup = ColorPreviewBackup(
                currentWallpaperId = settings.currentWallpaperId,
                currentSource = settings.currentSource,
                colorFill = settings.colorFill,
            )
        }
        actions.applyColor(normalized, preview = true)
    }

    /** 颜色页「还原」：把桌面恢复成预览前的壁纸，草稿保持不变。 */
    fun restoreColorPreview() {
        val backup = colorPreviewBackup ?: return
        colorPreviewBackup = null
        when (backup.currentSource) {
            WallpaperSource.COLOR -> actions.applyColor(backup.colorFill.normalized(), preview = true)
            WallpaperSource.LIBRARY -> {
                val id = backup.currentWallpaperId ?: return
                library.items.firstOrNull { it.id == id }?.let { actions.applyLibrary(it, preview = true) }
            }
        }
    }

    /** 从「我的 - 色彩」移除一条；正在使用的壁纸保持不变，4 秒内可以撤销。 */
    fun removeSavedColor(fill: ColorFill) {
        finalizePendingRemoval()
        if (hoveredColor == fill) hoveredColor = null
        val index = settings.savedColors.indexOf(fill)
        settings = settings.copy(savedColors = settings.savedColors.filterNot { it == fill })
        persistSettings()
        pendingRemoval = PendingRemoval.Color(fill, index.coerceAtLeast(0))
        toast = strings.removedColor(strings.colorSummary(fill))
    }

    /**
     * 把一条已保存的色彩载入色彩页继续编辑。
     *
     * 进入编辑模式后底部只有「取消 / 修改」，其它分页被锁住；
     * 修改会原位替换这一条，不会新增。
     */
    fun editColor(fill: ColorFill) {
        if (fill !in settings.savedColors) return
        restoreColorPreview()
        colorEdit = ColorEdit(original = fill, previousDraft = colorDraft)
        updateColorDraft(fill.normalized())
        tab = PanelTab.COLOR
    }

    /** 取消编辑：草稿回到进入编辑前，「我的 - 色彩」里的条目保持原样。 */
    fun cancelColorEdit() {
        val edit = colorEdit ?: return
        colorEdit = null
        updateColorDraft(edit.previousDraft)
        tab = PanelTab.MINE
    }

    /**
     * 保存编辑：原位替换「我的 - 色彩」里的那一条，不新增。
     *
     * 编辑的如果正是当前壁纸，同步更新色彩并重新铺到桌面；
     * 否则只更新列表，不动桌面上的壁纸。
     */
    fun finishColorEdit() {
        val edit = colorEdit ?: return
        val updated = colorDraft.normalized()
        colorPreviewBackup = null
        colorEdit = null
        val isActive = settings.currentSource == WallpaperSource.COLOR && settings.colorFill == edit.original
        val saved = settings.savedColors.toMutableList()
        val position = saved.indexOfFirst { it == edit.original }
        if (position >= 0) saved[position] = updated else saved.add(updated)
        settings = settings.copy(
            // 改成和已有色彩完全一样时按原有规则去重，和写库时的结果保持一致
            savedColors = saved.distinct(),
            colorFill = if (isActive) updated else settings.colorFill,
        )
        updateColorDraft(updated)
        persistSettings()
        if (isActive && updated != edit.original) actions.applyColor(updated)
        tab = PanelTab.MINE
    }

    fun updateColorDraft(fill: ColorFill) {
        colorDraft = fill
        selectedColorIndex = selectedColorIndex.coerceIn(0, (fill.wellCount - 1).coerceAtLeast(0))
    }

    /**
     * 删除当前选中的颜色：预览里的色点、颜色列表里的色块、右侧减号按钮共用。
     *
     * 纯色只有 1 个颜色，渐变 / 色阶至少要留 2 个（见 [ColorFill.canRemoveColor]），
     * 不够删时什么都不做并返回 false。
     */
    fun removeSelectedColor(): Boolean {
        val fill = colorDraft
        if (!fill.canRemoveColor()) return false
        // updateColorDraft 会把选中下标夹回新的颜色范围（删掉最后一个时选到前一个）
        updateColorDraft(fill.removingColor(selectedColorIndex))
        return true
    }

    /**
     * 在预览线条的 [position]（0..1）处插一个颜色并选中它。
     *
     * 颜色取那个位置原本显示的颜色（渐变是插值色，色阶取所在那一阶的颜色），
     * 所以点下去不会改变画面。纯色或颜色数量已经到上限时不动。
     */
    fun insertColorAt(position: Float) {
        val insert = colorDraft.insertingColorAt(position) ?: return
        updateColorDraft(insert.fill)
        selectedColorIndex = insert.index
    }

    /**
     * 从图库移除一条。
     *
     * 先只删图库记录，图片 / 视频文件保留到撤销窗口结束：这样底部提示里的「还原」
     * 能把条目和文件一起恢复，无需回收站或临时复制。
     */
    fun removeItem(item: WallpaperItem) {
        finalizePendingRemoval()
        library = libraryStore.remove(item.id)
        if (hoveredItem?.id == item.id) hoveredItem = null
        if (settings.currentWallpaperId == item.id) {
            settings = settings.copy(currentWallpaperId = null)
            persistSettings()
        }
        pendingRemoval = PendingRemoval.Item(item)
        toast = strings.removedFromLibrary
    }

    /** 撤销窗口结束：此时才真正删除已经移出图库的文件，并清掉语言侧的撤销点。 */
    private fun finalizePendingRemoval() {
        pendingLanguageChange = null
        val pending = pendingRemoval ?: return
        pendingRemoval = null
        if (pending is PendingRemoval.Item) {
            deleteLibraryFiles(pending.item)
        }
    }

    fun openPreview(item: WallpaperItem) {
        onPreviewRequest(PreviewRequest(item, pointerLocation()))
    }

    fun hoverItem(item: WallpaperItem?) {
        hoveredItem = item
    }

    fun hoverColor(fill: ColorFill?) {
        hoveredColor = fill
    }

    /**
     * 预览一条保存的色彩壁纸。
     *
     * 和图片共用同一个预览窗口，只是不读磁盘：按 [COLOR_PREVIEW_WIDTH]×[COLOR_PREVIEW_HEIGHT]
     * 的虚拟比例开窗，窗口里直接用 ColorRenderer 画出来。
     */
    fun previewColor(fill: ColorFill) {
        val normalized = fill.normalized()
        onPreviewRequest(
            PreviewRequest(
                item = WallpaperItem(
                    id = "color:${normalized.hashCode()}",
                    name = strings.colorWallpaper,
                    type = WallpaperType.IMAGE,
                    path = "",
                    width = COLOR_PREVIEW_WIDTH,
                    height = COLOR_PREVIEW_HEIGHT,
                ),
                anchor = pointerLocation(),
                colorFill = normalized,
            ),
        )
    }

    /**
     * 「我的」页按空格：优先预览鼠标悬停的卡片，其次当前壁纸，最后当前分类的第一项。
     *
     * 返回 false 表示当前分类没有可预览的内容。
     */
    fun previewFromKeyboard(): Boolean {
        hoveredItem?.let {
            openPreview(it)
            return true
        }
        hoveredColor?.let {
            previewColor(it)
            return true
        }
        if (!usingColor) {
            val currentId = settings.currentWallpaperId
            items.firstOrNull { it.id == currentId }?.let {
                openPreview(it)
                return true
            }
        } else if (mineFilter == MineFilter.COLOR) {
            previewColor(settings.colorFill)
            return true
        }
        return when (mineFilter) {
            MineFilter.IMAGE -> items.firstOrNull { it.type == WallpaperType.IMAGE }?.let {
                openPreview(it)
                true
            } ?: false

            MineFilter.VIDEO -> items.firstOrNull { it.type == WallpaperType.VIDEO }?.let {
                openPreview(it)
                true
            } ?: false

            MineFilter.COLOR -> savedColors.firstOrNull()?.let {
                previewColor(it)
                true
            } ?: false
        }
    }

    /** 预览一个还没导入的文件（导入页右键菜单）。 */
    fun previewFile(file: File, type: WallpaperType) {
        onPreviewRequest(
            PreviewRequest(
                item = WallpaperItem(
                    id = "import:${file.absolutePath}",
                    name = file.name,
                    type = type,
                    path = file.absolutePath,
                ),
                anchor = pointerLocation(),
            ),
        )
    }

    /** 导入页当前选中的可预览文件，按文件列表顺序排列；按空格时整组一起预览。 */
    var importPreviewTargets by mutableStateOf<List<ImportPreviewTarget>>(emptyList())
        private set

    /** 空格预览时先显示的文件（最后点选的那个）。 */
    var importPreviewFocus by mutableStateOf<String?>(null)
        private set

    fun updateImportPreviewTargets(targets: List<ImportPreviewTarget>, focus: String?) {
        importPreviewTargets = targets
        importPreviewFocus = focus
    }

    /** 用一组文件打开预览；[start] 是缩略图列表里先显示的下标。 */
    fun previewImportFiles(targets: List<ImportPreviewTarget>, start: Int = 0) {
        if (targets.isEmpty()) return
        val items = targets.map { target ->
            WallpaperItem(
                id = "import:${target.file.absolutePath}",
                name = target.file.name,
                type = target.type,
                path = target.file.absolutePath,
            )
        }
        onPreviewRequest(
            PreviewRequest(
                items = items,
                index = start.coerceIn(0, items.lastIndex),
                anchor = pointerLocation(),
            ),
        )
    }

    /** 导入页按空格：预览当前选中的文件（多选时一起预览）；没有选中文件时返回 false。 */
    fun previewImportSelection(): Boolean {
        val targets = importPreviewTargets
        if (targets.isEmpty()) return false
        val start = targets.indexOfFirst { it.file.absolutePath == importPreviewFocus }
        previewImportFiles(targets, if (start >= 0) start else 0)
        return true
    }

    /** 光标在屏幕上的位置；无头环境（测试）返回 null。 */
    private fun pointerLocation(): Point? =
        runCatching { MouseInfo.getPointerInfo()?.location }.getOrNull()

    /** 在系统文件管理器里定位文件。 */
    fun revealFile(path: String) {
        actions.openFileLocation(path)
    }

    fun openItemLocation(item: WallpaperItem) {
        actions.openFileLocation(item.path)
    }

    fun openRenders() {
        actions.openDirectory(paths.renderDir.toFile().absolutePath)
    }

    fun openMediaLibrary() {
        actions.openDirectory(paths.mediaDir.toFile().absolutePath)
    }

    fun setVolume(volume: Float) {
        val safe = volume.coerceIn(0f, 1f)
        settings = settings.copy(volume = safe)
        persistSettings()
        actions.setVolume(safe)
    }

    fun setAudioEnabled(enabled: Boolean) {
        settings = settings.copy(audioEnabled = enabled)
        persistSettings()
        actions.setAudioEnabled(enabled)
    }

    /** 设置视频壁纸播放速度；0 = 暂停。 */
    fun setVideoPlaybackSpeed(speed: Float) {
        val normalized = VideoPlaybackSpeed.normalize(speed)
        settings = settings.copy(videoSpeed = normalized)
        persistSettings()
        actions.setVideoPlaybackSpeed(normalized)
    }

    fun setLaunchAtLogin(enabled: Boolean) {
        settings = settings.copy(launchAtLogin = enabled)
        persistSettings()
        actions.setLaunchAtLogin(enabled)
    }

    fun setScreensaverWallpaper(enabled: Boolean) {
        settings = settings.copy(screensaverWallpaper = enabled)
        persistSettings()
        actions.setScreensaverWallpaper(enabled)
    }

    fun setTrayIconStyle(style: TrayIconStyle) {
        settings = settings.copy(trayIconStyle = style)
        persistSettings()
        actions.setTrayIconStyle(style)
        toast = strings.trayStyleSwitched(strings.trayStyleLabel(style))
    }

    /**
     * 进程内存占用（MB）。
     *
     * 面板顶部标题和设置页底部的「清理内存」共用这一个值，
     * 由面板每 3 秒刷新一次，两处显示不会再对不上。
     */
    var usedMemoryMb by mutableStateOf(MemoryStats.usedMegabytes())
        private set

    /** 在 IO 线程重新读一次进程 RSS（`ps` / `tasklist` 是进程查询，不能卡 UI）。 */
    suspend fun refreshUsedMemory() {
        usedMemoryMb = withContext(Dispatchers.IO) { MemoryStats.usedMegabytes() }
    }

    /** 设置页的「清理内存」：清掉图片 / 首帧缓存并回收空闲堆，用底部提示给出反馈。 */
    fun clearMemory() {
        actions.trimMemory()
        toast = strings.memoryCleared
    }

    /** 打开语言列表页。 */
    fun openLanguagePage() {
        subpage = SettingsSubpage.LANGUAGE_LIST
        languageDraft = null
        clearLanguagePreview()
    }

    /** 打开「格式支持」页：只读的一个子页面，草稿和语言预览都不需要保留。 */
    fun openFormatPage() {
        subpage = SettingsSubpage.FORMATS
        languageDraft = null
        clearLanguagePreview()
    }

    /** 收起子页面，回到设置根页面。 */
    fun closeSubpage() {
        subpage = SettingsSubpage.ROOT
        languageDraft = null
        clearLanguagePreview()
    }

    /**
     * 选中一种语言。内置语言和自定义语言走同一条路径；底部提示可以撤销。
     */
    fun selectLanguage(id: String) {
        val custom = settings.customLanguages.firstOrNull { it.id == id }
        val builtIn = Language.entries.firstOrNull { it.name == id }
        if (custom == null && builtIn == null) return
        val previousId = settings.resolvedLanguageId
        if (previousId == id) return

        finalizePendingRemoval()
        languageDraft = null
        languagePreview = null
        if (subpage == SettingsSubpage.LANGUAGE_EDITOR) subpage = SettingsSubpage.LANGUAGE_LIST
        settings = settings.copy(
            language = custom?.base ?: builtIn!!,
            activeLanguageId = id,
        )
        persistSettings()
        refreshStrings()
        pendingLanguageChange = PendingLanguageChange.Switch(previousId)
        toast = strings.languageSwitched(languageName(id))
    }

    /** 添加语言：名称留空，显示 placeholder；文案默认用当前语言的全部 value。 */
    fun addLanguage() {
        val base = settings.language
        val values = strings.values
        languageDraft = LanguageDraft(
            id = "custom-${UUID.randomUUID()}",
            isNew = true,
            name = "",
            base = base,
            values = values,
            savedName = "",
            savedValues = values,
        )
        subpage = SettingsSubpage.LANGUAGE_EDITOR
        clearLanguagePreview()
    }

    /** 编辑一条已保存的自定义语言。 */
    fun editLanguage(id: String) {
        val language = settings.customLanguages.firstOrNull { it.id == id } ?: return
        val values = resolvedLanguageValues(language)
        languageDraft = LanguageDraft(
            id = language.id,
            isNew = false,
            name = language.name,
            base = language.base,
            values = values,
            savedName = language.name,
            savedValues = values,
        )
        subpage = SettingsSubpage.LANGUAGE_EDITOR
        clearLanguagePreview()
    }

    private fun resolvedLanguageValues(language: CustomLanguage): Map<String, String> {
        // 缺少的 key 和运行时一致：先回退英文，再回退 base
        val english = Strings.builtIn(Language.EN)
        val base = Strings.builtIn(language.base)
        return TranslationKeys.ALL.associateWith { key ->
            language.translations[key] ?: english[key] ?: base[key] ?: ""
        }
    }

    fun updateLanguageDraftName(name: String) {
        val draft = languageDraft ?: return
        val next = draft.copy(name = name.take(CustomLanguage.MAX_NAME_LENGTH))
        languageDraft = next
        if (next.previewing) {
            languagePreview = next.toLanguage()
            refreshStrings()
        }
    }

    fun updateLanguageDraftValue(key: String, value: String) {
        if (key !in TranslationKeys.ALL) return
        val draft = languageDraft ?: return
        val next = draft.copy(values = draft.values + (key to value))
        languageDraft = next
        if (next.previewing) {
            languagePreview = next.toLanguage()
            refreshStrings()
        }
    }

    /** 应用：当前界面立刻改用草稿文案，但先不写数据库、不加入语言列表。 */
    fun applyLanguageDraft() {
        val draft = languageDraft ?: return
        val name = draft.name.trim()
        if (name.isEmpty()) {
            toast = strings.languageNameRequired
            return
        }
        languageDraft = draft.copy(name = name, previewing = true)
        languagePreview = draft.copy(name = name).toLanguage()
        refreshStrings()
        toast = strings.languagePreviewApplied
    }

    /** 重置：回到进入编辑页时的名称与文案。 */
    fun resetLanguageDraft() {
        val draft = languageDraft ?: return
        clearLanguagePreview()
        languageDraft = draft.copy(
            name = draft.savedName,
            values = draft.savedValues,
            previewing = false,
        )
        toast = strings.languageResetDone
    }

    /**
     * 完成：保存到语言列表并立即使用。
     *
     * 新增语言追加到列表末尾；编辑已有语言则原位替换。
     */
    fun finishLanguageDraft() {
        val draft = languageDraft ?: return
        val name = draft.name.trim()
        if (name.isEmpty()) {
            toast = strings.languageNameRequired
            return
        }
        if (name == Strings.CHINESE || name == Strings.ENGLISH ||
            settings.customLanguages.any { it.id != draft.id && it.name == name }
        ) {
            toast = strings.languageNameExists
            return
        }
        val language = draft.copy(name = name).toLanguage().normalized()
        if (language.name.isEmpty()) {
            toast = strings.languageNameRequired
            return
        }
        finalizePendingRemoval()
        val languages = settings.customLanguages.toMutableList()
        val index = languages.indexOfFirst { it.id == language.id }
        if (index >= 0) languages[index] = language else languages.add(language)
        settings = settings.copy(
            language = language.base,
            activeLanguageId = language.id,
            customLanguages = languages,
        )
        persistSettings()
        languagePreview = null
        languageDraft = null
        subpage = SettingsSubpage.LANGUAGE_LIST
        refreshStrings()
        toast = if (draft.isNew) strings.languageAdded(name) else strings.languageSaved(name)
    }

    /** 返回语言列表；未保存的草稿和预览直接丢弃。 */
    fun closeLanguageEditor() {
        languageDraft = null
        clearLanguagePreview()
        subpage = SettingsSubpage.LANGUAGE_LIST
    }

    /** 删除自定义语言；底部提示可以撤销。 */
    fun deleteLanguage(id: String) {
        val language = settings.customLanguages.firstOrNull { it.id == id } ?: return
        val index = settings.customLanguages.indexOf(language)
        finalizePendingRemoval()
        val wasActive = settings.resolvedLanguageId == id
        settings = settings.copy(customLanguages = settings.customLanguages.filterNot { it.id == id })
        if (wasActive) {
            settings = settings.copy(
                language = language.base,
                activeLanguageId = language.base.name,
            )
        }
        persistSettings()
        languageDraft = null
        languagePreview = null
        subpage = SettingsSubpage.LANGUAGE_LIST
        refreshStrings()
        pendingLanguageChange = PendingLanguageChange.Delete(language, index, wasActive)
        toast = strings.languageDeleted(language.name)
    }

    /**
     * 导入 JSON：只合并文件里包含、并且是已知 key 的字符串值；
     * 未知 / 拼错 / 类型不对的 key 和缺失的 key 都保持编辑器当前值。
     */
    fun importLanguageJson(text: String) {
        val draft = languageDraft ?: return
        val result = LanguageJson.merge(draft.values, text, TranslationKeys.ALL.toSet())
        if (result == null) {
            toast = strings.languageImportFailed
            return
        }
        if (result.imported == 0) {
            toast = strings.languageNoKeysImported
            return
        }
        val next = draft.copy(values = result.values, previewing = draft.previewing)
        languageDraft = next
        if (next.previewing) {
            languagePreview = next.toLanguage()
            refreshStrings()
        }
        toast = strings.languageImported(result.imported)
    }

    fun importLanguageFile() {
        val content = actions.openJsonFile(strings.importJson) ?: return
        importLanguageJson(content)
    }

    /** 当前草稿的 JSON；由界面交给系统保存对话框。 */
    fun languageJsonForExport(): String? {
        val draft = languageDraft ?: return null
        return LanguageJson.encode(draft.values)
    }

    fun exportLanguageFile() {
        val content = languageJsonForExport() ?: return
        val name = languageExportName()
        val ok = actions.saveJsonFile(strings.exportJson, name, content)
        toast = if (ok) strings.languageExported else strings.languageExportFailed
    }

    private fun languageExportName(): String {
        val raw = languageDraft?.name?.trim().orEmpty().ifEmpty { "language" }
        val safe = raw
            .replace(UnsafeFileNameChars, "-")
            .trim('-')
            .ifEmpty { "language" }
        return "lucerna-$safe.json"
    }

    /** 撤销切换 / 删除（以及原有的图库移除）。 */
    fun undoLastAction() {
        val removal = pendingRemoval
        if (removal != null) {
            when (removal) {
                is PendingRemoval.Item -> {
                    library = libraryStore.add(listOf(removal.item))
                }

                is PendingRemoval.Color -> {
                    val restored = settings.savedColors.toMutableList().apply {
                        add(removal.index.coerceIn(0, size), removal.fill)
                    }.distinct()
                    settings = settings.copy(savedColors = restored)
                    persistSettings()
                }
            }
            pendingRemoval = null
            toast = null
            return
        }

        when (val change = pendingLanguageChange) {
            is PendingLanguageChange.Switch -> {
                applyLanguageId(change.previousId)
            }

            is PendingLanguageChange.Delete -> {
                val restored = settings.customLanguages.toMutableList().apply {
                    add(change.index.coerceIn(0, size), change.language)
                }.distinctBy { it.id }
                settings = settings.copy(customLanguages = restored)
                if (change.wasActive) {
                    settings = settings.copy(
                        language = change.language.base,
                        activeLanguageId = change.language.id,
                    )
                }
                persistSettings()
                refreshStrings()
            }

            null -> return
        }
        pendingLanguageChange = null
        toast = null
    }

    /** 兼容旧调用：撤销最近一次操作。 */
    fun undoRemoval() = undoLastAction()

    private fun applyLanguageId(id: String) {
        val custom = settings.customLanguages.firstOrNull { it.id == id }
        val builtIn = Language.entries.firstOrNull { it.name == id }
        if (custom == null && builtIn == null) return
        settings = settings.copy(
            language = custom?.base ?: builtIn!!,
            activeLanguageId = id,
        )
        persistSettings()
        refreshStrings()
    }

    /** 切换深浅色主题；设置立即写盘，面板与预览窗口同步换色。 */
    fun setAppearance(appearance: Appearance) {
        if (settings.appearance == appearance) return
        settings = settings.copy(appearance = appearance)
        persistSettings()
    }

    fun rememberImportDir(dir: File) {
        settings = settings.copy(importDir = dir.absolutePath)
        persistSettings()
    }

    /**
     * 从界面触发导入。
     *
     * 任务挂在 [backgroundScope] 上而不是调用方的页面作用域：导入结束后会切到「我的」，
     * 那一页一销毁，页面作用域连同「生成视频缩略图」一起被取消。
     */
    fun importFilesInBackground(files: List<File>) {
        if (files.isEmpty()) return
        backgroundScope.launch { importFiles(files) }
    }

    /** 导入文件，内部切到 IO 线程；进度通过 [busyMessage] 显示。 */
    suspend fun importFiles(files: List<File>) {
        if (files.isEmpty()) return
        busyMessage = strings.importingFiles(files.size)
        val added = withContext(Dispatchers.IO) {
            importer.importFiles(files) { file ->
                busyMessage = strings.importingFile(file.name)
            }
        }
        // 导入器已经把合并后的结果写盘；这里直接在内存里按同样的规则合并，省掉一次读盘与解析
        if (added.isNotEmpty()) {
            library = LibraryData(
                (added + library.items)
                    .distinctBy { it.id }
                    .sortedByDescending { it.addedAt },
            )
        }
        busyMessage = null
        toast = if (added.isEmpty()) strings.nothingToImport else strings.imported(added.size)
        if (added.isNotEmpty()) {
            tab = PanelTab.MINE
            ensureVideoThumbnails()
        }
    }

    /**
     * 给还没有缩略图的视频补一张首帧。
     *=
     * 单个视频抽帧 / 读尺寸失败只跳过它，不影响其它视频。
     */
    suspend fun ensureVideoThumbnails() {
        val thumbnailer = videoThumbnailer ?: return
        // 启动补图和导入补图可能同时发生：串行执行，后来者会重新读一次最新图库
        thumbnailMutex.withLock {
            val videos = library.items.filter { it.type == WallpaperType.VIDEO }
            for (item in videos) {
                val currentThumbnail = item.thumbnail?.let(::File)
                val cached = item.thumbnailFrameMs != null && currentThumbnail?.isFile == true
                val needsSize = (item.width ?: 0) <= 0 || (item.height ?: 0) <= 0
                if (cached && !needsSize) continue

                var updatedItem = item
                if (!cached) {
                    val generated = withContext(Dispatchers.IO) {
                        runCatching { thumbnailer.generate(updatedItem) }
                            .onFailure {
                                if (it is CancellationException) {
                                    ensureActive()
                                }
                            }.getOrNull()
                    } ?: continue
                    updatedItem = updatedItem.copy(
                        thumbnail = generated.file.absolutePath,
                        thumbnailFrameMs = generated.frameMillis,
                    )
                }
                if (needsSize) {
                    val size = withContext(Dispatchers.IO) {
                        runCatching { thumbnailer.probeSize(updatedItem) }
                            .onFailure {
                                if (it is CancellationException) {
                                    ensureActive()
                                }
                            }.getOrNull()
                    }
                    if (size != null) {
                        updatedItem = updatedItem.copy(width = size.first, height = size.second)
                    }
                }
                if (updatedItem == item) continue

                val updatedLibrary = LibraryData(
                    library.items.map { if (it.id == updatedItem.id) updatedItem else it },
                )
                withContext(Dispatchers.IO) { libraryStore.save(updatedLibrary) }
                library = updatedLibrary
            }
        }
    }

    fun consumeToast() {
        finalizePendingRemoval()
        toast = null
    }

    private fun persistSettings() {
        settingsStore.save(settings)
    }
}
