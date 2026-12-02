package com.lucerna.ui.i18n

import androidx.compose.runtime.staticCompositionLocalOf
import com.lucerna.core.AppInfo
import com.lucerna.core.files.ImportFilter
import com.lucerna.core.files.RootKind
import com.lucerna.core.model.*
import com.lucerna.ui.state.MineFilter
import com.lucerna.ui.state.PanelTab
import kotlin.math.roundToInt

/**
 * 所有可翻译文案的 key。
 *
 * key 一律是全大写 + 下划线，也是自定义语言编辑器 / 导入导出 JSON 里使用的键名。
 * 新增界面文案时：先在这里加 key，再在 [ZH] 和 [EN] 里各补一条；
 * [ALL] 的顺序就是自定义语言编辑器里的显示顺序。
 */
object TranslationKeys {
    const val PANEL_SUBTITLE = "PANEL_SUBTITLE"

    const val TAB_MINE = "TAB_MINE"
    const val TAB_COLOR = "TAB_COLOR"
    const val TAB_IMPORT = "TAB_IMPORT"
    const val TAB_SETTINGS = "TAB_SETTINGS"

    const val MINE_FILTER_IMAGE = "MINE_FILTER_IMAGE"
    const val MINE_FILTER_VIDEO = "MINE_FILTER_VIDEO"
    const val MINE_FILTER_COLOR = "MINE_FILTER_COLOR"

    const val COLOR_KIND_SOLID = "COLOR_KIND_SOLID"
    const val COLOR_KIND_GRADIENT = "COLOR_KIND_GRADIENT"
    const val COLOR_KIND_STEPS = "COLOR_KIND_STEPS"

    const val TRAY_STYLE_COLOR = "TRAY_STYLE_COLOR"
    const val TRAY_STYLE_MONO = "TRAY_STYLE_MONO"

    const val APPEARANCE_DARK = "APPEARANCE_DARK"
    const val APPEARANCE_LIGHT = "APPEARANCE_LIGHT"

    const val SPEED_PAUSED = "SPEED_PAUSED"

    const val IMPORT_FILTER_ALL = "IMPORT_FILTER_ALL"
    const val IMPORT_FILTER_IMAGE = "IMPORT_FILTER_IMAGE"
    const val IMPORT_FILTER_VIDEO = "IMPORT_FILTER_VIDEO"

    const val ROOT_HOME = "ROOT_HOME"
    const val ROOT_PICTURES = "ROOT_PICTURES"
    const val ROOT_MOVIES = "ROOT_MOVIES"
    const val ROOT_DOWNLOADS = "ROOT_DOWNLOADS"
    const val ROOT_DESKTOP = "ROOT_DESKTOP"

    const val TYPE_IMAGE = "TYPE_IMAGE"
    const val TYPE_VIDEO = "TYPE_VIDEO"

    const val COLOR_SUMMARY_SOLID = "COLOR_SUMMARY_SOLID"
    const val COLOR_SUMMARY_GRADIENT = "COLOR_SUMMARY_GRADIENT"
    const val COLOR_SUMMARY_STEPS = "COLOR_SUMMARY_STEPS"
    const val COLOR_CARD_META_GRADIENT = "COLOR_CARD_META_GRADIENT"
    const val COLOR_CARD_META_STEPS = "COLOR_CARD_META_STEPS"

    const val EMPTY_LIBRARY_TITLE = "EMPTY_LIBRARY_TITLE"
    const val EMPTY_LIBRARY_DETAIL = "EMPTY_LIBRARY_DETAIL"
    const val EMPTY_IMAGES_TITLE = "EMPTY_IMAGES_TITLE"
    const val EMPTY_IMAGES_DETAIL = "EMPTY_IMAGES_DETAIL"
    const val EMPTY_VIDEOS_TITLE = "EMPTY_VIDEOS_TITLE"
    const val EMPTY_VIDEOS_DETAIL = "EMPTY_VIDEOS_DETAIL"
    const val EMPTY_COLORS_TITLE = "EMPTY_COLORS_TITLE"
    const val EMPTY_COLORS_DETAIL = "EMPTY_COLORS_DETAIL"
    const val PREVIEW = "PREVIEW"
    const val SET_AS_WALLPAPER = "SET_AS_WALLPAPER"
    const val OPEN_FILE_LOCATION = "OPEN_FILE_LOCATION"
    const val REMOVE_FROM_LIBRARY = "REMOVE_FROM_LIBRARY"
    const val EDIT = "EDIT"
    const val REMOVE_FROM_COLORS = "REMOVE_FROM_COLORS"
    const val IN_USE = "IN_USE"
    const val COLOR_WALLPAPER = "COLOR_WALLPAPER"
    const val MODIFY = "MODIFY"
    const val CANCEL = "CANCEL"

    const val ADD_AND_APPLY = "ADD_AND_APPLY"
    const val COLOR = "COLOR"
    const val COLOR_WELL = "COLOR_WELL"
    const val ANGLE = "ANGLE"
    const val STEPS = "STEPS"
    const val HEX_MODE = "HEX_MODE"
    const val DECIMAL_MODE = "DECIMAL_MODE"
    const val RANDOM_COLORS = "RANDOM_COLORS"
    const val COLOR_PREVIEW = "COLOR_PREVIEW"
    const val INCREASE_STEPS = "INCREASE_STEPS"
    const val DECREASE_STEPS = "DECREASE_STEPS"
    const val STEPS_RANGE_ONE = "STEPS_RANGE_ONE"
    const val STEPS_RANGE = "STEPS_RANGE"
    const val COMPONENT_SLIDER = "COMPONENT_SLIDER"

    const val FILE_COUNT_ONE = "FILE_COUNT_ONE"
    const val FILE_COUNT_MANY = "FILE_COUNT_MANY"
    const val READING_DIRECTORY = "READING_DIRECTORY"
    const val NO_IMPORTABLE_FILES = "NO_IMPORTABLE_FILES"
    const val SUPPORTED_FORMATS = "SUPPORTED_FORMATS"
    const val CLEAR = "CLEAR"
    const val IMPORT_COUNT = "IMPORT_COUNT"
    const val SELECT_ALL = "SELECT_ALL"

    const val SECTION_APPEARANCE = "SECTION_APPEARANCE"
    const val SECTION_PLAYBACK = "SECTION_PLAYBACK"
    const val SECTION_STARTUP = "SECTION_STARTUP"
    const val SECTION_LANGUAGE = "SECTION_LANGUAGE"
    const val SECTION_STORAGE = "SECTION_STORAGE"

    // ---- 「壁纸」分组里的格式支持子页面 ----
    const val FORMAT_SUPPORT = "FORMAT_SUPPORT"
    const val FORMAT_SUPPORT_HINT = "FORMAT_SUPPORT_HINT"
    const val FORMAT_SUPPORT_SUMMARY = "FORMAT_SUPPORT_SUMMARY"
    const val FORMAT_IMAGE_TITLE = "FORMAT_IMAGE_TITLE"
    const val FORMAT_VIDEO_TITLE = "FORMAT_VIDEO_TITLE"

    const val MENU_BAR_ICON = "MENU_BAR_ICON"
    const val MENU_BAR_ICON_HINT = "MENU_BAR_ICON_HINT"
    const val THEME_MODE = "THEME_MODE"
    const val THEME_MODE_HINT = "THEME_MODE_HINT"
    const val VIDEO_SOUND = "VIDEO_SOUND"
    const val VIDEO_SOUND_HINT = "VIDEO_SOUND_HINT"
    const val VOLUME = "VOLUME"
    const val PLAYBACK_SPEED = "PLAYBACK_SPEED"
    const val VIDEO_SPEED_DESCRIPTION = "VIDEO_SPEED_DESCRIPTION"
    const val DESKTOP_VIDEO_ONLY_HINT = "DESKTOP_VIDEO_ONLY_HINT"
    const val LAUNCH_AT_LOGIN = "LAUNCH_AT_LOGIN"
    const val LAUNCH_AT_LOGIN_HINT = "LAUNCH_AT_LOGIN_HINT"
    const val SCREENSAVER = "SCREENSAVER"
    const val SCREENSAVER_HINT = "SCREENSAVER_HINT"
    const val INTERFACE_LANGUAGE = "INTERFACE_LANGUAGE"
    const val INTERFACE_LANGUAGE_HINT = "INTERFACE_LANGUAGE_HINT"
    const val LIBRARY_FILES = "LIBRARY_FILES"
    const val COLOR_RENDERS = "COLOR_RENDERS"
    const val OPEN = "OPEN"
    const val CLEAR_MEMORY = "CLEAR_MEMORY"
    const val CLEAR_MEMORY_HINT = "CLEAR_MEMORY_HINT"
    const val MEMORY_CLEARED = "MEMORY_CLEARED"

    const val FILE_MISSING = "FILE_MISSING"
    const val VIDEO_UNAVAILABLE = "VIDEO_UNAVAILABLE"
    const val PREVIEW_TITLE = "PREVIEW_TITLE"
    const val PREVIEW_DIMENSIONS = "PREVIEW_DIMENSIONS"
    const val PREVIEW_FILE_SIZE = "PREVIEW_FILE_SIZE"

    const val APPLIED_VIDEO = "APPLIED_VIDEO"
    const val APPLIED = "APPLIED"
    const val APPLIED_COLOR = "APPLIED_COLOR"
    const val ADDED_AND_APPLIED = "ADDED_AND_APPLIED"
    const val REMOVED_COLOR = "REMOVED_COLOR"
    const val REMOVED_ITEM = "REMOVED_ITEM"
    const val REMOVED_FROM_LIBRARY = "REMOVED_FROM_LIBRARY"
    const val RESTORE = "RESTORE"
    const val WALLPAPER_DISABLED = "WALLPAPER_DISABLED"
    const val WALLPAPER_ENABLED = "WALLPAPER_ENABLED"
    const val ALL_SPACES_ON = "ALL_SPACES_ON"
    const val ALL_SPACES_OFF = "ALL_SPACES_OFF"
    const val TRAY_STYLE_SWITCHED = "TRAY_STYLE_SWITCHED"
    const val IMPORTING_FILES = "IMPORTING_FILES"
    const val IMPORTING_FILE = "IMPORTING_FILE"
    const val NOTHING_TO_IMPORT = "NOTHING_TO_IMPORT"
    const val IMPORTED = "IMPORTED"

    // ---- 语言列表 / 自定义语言编辑器 ----
    const val ADD_LANGUAGE = "ADD_LANGUAGE"
    const val LANGUAGE_NAME = "LANGUAGE_NAME"
    const val LANGUAGE_NAME_HINT = "LANGUAGE_NAME_HINT"
    const val LANGUAGE_DEFAULT_NAME = "LANGUAGE_DEFAULT_NAME"
    const val LANGUAGE_BUILT_IN = "LANGUAGE_BUILT_IN"
    const val LANGUAGE_DEFAULT = "LANGUAGE_DEFAULT"
    const val LANGUAGE_TRANSLATIONS = "LANGUAGE_TRANSLATIONS"
    const val LANGUAGE_TRANSLATION_HINT = "LANGUAGE_TRANSLATION_HINT"
    const val LANGUAGE_EDIT_TITLE = "LANGUAGE_EDIT_TITLE"
    const val APPLY = "APPLY"
    const val DONE = "DONE"
    const val RESET = "RESET"
    const val IMPORT_JSON = "IMPORT_JSON"
    const val EXPORT_JSON = "EXPORT_JSON"
    const val BACK = "BACK"
    const val EDIT_LANGUAGE = "EDIT_LANGUAGE"
    const val DELETE_LANGUAGE = "DELETE_LANGUAGE"
    const val LANGUAGE_SWITCHED = "LANGUAGE_SWITCHED"
    const val LANGUAGE_DELETED = "LANGUAGE_DELETED"
    const val LANGUAGE_ADDED = "LANGUAGE_ADDED"
    const val LANGUAGE_SAVED = "LANGUAGE_SAVED"
    const val LANGUAGE_NAME_REQUIRED = "LANGUAGE_NAME_REQUIRED"
    const val LANGUAGE_NAME_EXISTS = "LANGUAGE_NAME_EXISTS"
    const val LANGUAGE_IMPORTED = "LANGUAGE_IMPORTED"
    const val LANGUAGE_IMPORT_FAILED = "LANGUAGE_IMPORT_FAILED"
    const val LANGUAGE_NO_KEYS_IMPORTED = "LANGUAGE_NO_KEYS_IMPORTED"
    const val LANGUAGE_EXPORTED = "LANGUAGE_EXPORTED"
    const val LANGUAGE_EXPORT_FAILED = "LANGUAGE_EXPORT_FAILED"
    const val LANGUAGE_RESET_DONE = "LANGUAGE_RESET_DONE"
    const val LANGUAGE_PREVIEW_APPLIED = "LANGUAGE_PREVIEW_APPLIED"

    val ALL: List<String> = listOf(
        PANEL_SUBTITLE,
        TAB_MINE, TAB_COLOR, TAB_IMPORT, TAB_SETTINGS,
        MINE_FILTER_IMAGE, MINE_FILTER_VIDEO, MINE_FILTER_COLOR,
        COLOR_KIND_SOLID, COLOR_KIND_GRADIENT, COLOR_KIND_STEPS,
        TRAY_STYLE_COLOR, TRAY_STYLE_MONO,
        APPEARANCE_DARK, APPEARANCE_LIGHT,
        SPEED_PAUSED,
        IMPORT_FILTER_ALL, IMPORT_FILTER_IMAGE, IMPORT_FILTER_VIDEO,
        ROOT_HOME, ROOT_PICTURES, ROOT_MOVIES, ROOT_DOWNLOADS, ROOT_DESKTOP,
        TYPE_IMAGE, TYPE_VIDEO,
        COLOR_SUMMARY_SOLID, COLOR_SUMMARY_GRADIENT, COLOR_SUMMARY_STEPS,
        COLOR_CARD_META_GRADIENT, COLOR_CARD_META_STEPS,
        EMPTY_LIBRARY_TITLE, EMPTY_LIBRARY_DETAIL,
        EMPTY_IMAGES_TITLE, EMPTY_IMAGES_DETAIL,
        EMPTY_VIDEOS_TITLE, EMPTY_VIDEOS_DETAIL,
        EMPTY_COLORS_TITLE, EMPTY_COLORS_DETAIL,
        PREVIEW, SET_AS_WALLPAPER, OPEN_FILE_LOCATION, REMOVE_FROM_LIBRARY,
        EDIT, REMOVE_FROM_COLORS, IN_USE, COLOR_WALLPAPER, MODIFY, CANCEL,
        ADD_AND_APPLY, COLOR, COLOR_WELL, ANGLE, STEPS, HEX_MODE, DECIMAL_MODE,
        RANDOM_COLORS, COLOR_PREVIEW, INCREASE_STEPS, DECREASE_STEPS,
        STEPS_RANGE_ONE, STEPS_RANGE, COMPONENT_SLIDER,
        FILE_COUNT_ONE, FILE_COUNT_MANY, READING_DIRECTORY, NO_IMPORTABLE_FILES,
        SUPPORTED_FORMATS, CLEAR, IMPORT_COUNT, SELECT_ALL,
        SECTION_APPEARANCE, SECTION_PLAYBACK, SECTION_STARTUP,
        SECTION_LANGUAGE, SECTION_STORAGE,
        FORMAT_SUPPORT, FORMAT_SUPPORT_HINT, FORMAT_SUPPORT_SUMMARY,
        FORMAT_IMAGE_TITLE, FORMAT_VIDEO_TITLE,
        MENU_BAR_ICON, MENU_BAR_ICON_HINT, THEME_MODE, THEME_MODE_HINT,
        VIDEO_SOUND, VIDEO_SOUND_HINT, VOLUME, PLAYBACK_SPEED,
        VIDEO_SPEED_DESCRIPTION, DESKTOP_VIDEO_ONLY_HINT,
        LAUNCH_AT_LOGIN, LAUNCH_AT_LOGIN_HINT, SCREENSAVER, SCREENSAVER_HINT,
        INTERFACE_LANGUAGE, INTERFACE_LANGUAGE_HINT,
        LIBRARY_FILES, COLOR_RENDERS, OPEN,
        CLEAR_MEMORY, CLEAR_MEMORY_HINT, MEMORY_CLEARED,
        FILE_MISSING, VIDEO_UNAVAILABLE, PREVIEW_TITLE, PREVIEW_DIMENSIONS, PREVIEW_FILE_SIZE,
        APPLIED_VIDEO, APPLIED, APPLIED_COLOR, ADDED_AND_APPLIED,
        REMOVED_COLOR, REMOVED_ITEM, REMOVED_FROM_LIBRARY, RESTORE,
        WALLPAPER_DISABLED, WALLPAPER_ENABLED, ALL_SPACES_ON, ALL_SPACES_OFF,
        TRAY_STYLE_SWITCHED, IMPORTING_FILES, IMPORTING_FILE,
        NOTHING_TO_IMPORT, IMPORTED,
        ADD_LANGUAGE, LANGUAGE_NAME, LANGUAGE_NAME_HINT, LANGUAGE_DEFAULT_NAME,
        LANGUAGE_BUILT_IN, LANGUAGE_DEFAULT, LANGUAGE_TRANSLATIONS,
        LANGUAGE_TRANSLATION_HINT, LANGUAGE_EDIT_TITLE,
        APPLY, DONE, RESET, IMPORT_JSON, EXPORT_JSON, BACK,
        EDIT_LANGUAGE, DELETE_LANGUAGE,
        LANGUAGE_SWITCHED, LANGUAGE_DELETED, LANGUAGE_ADDED, LANGUAGE_SAVED,
        LANGUAGE_NAME_REQUIRED, LANGUAGE_NAME_EXISTS, LANGUAGE_IMPORTED,
        LANGUAGE_IMPORT_FAILED, LANGUAGE_NO_KEYS_IMPORTED,
        LANGUAGE_EXPORTED, LANGUAGE_EXPORT_FAILED,
        LANGUAGE_RESET_DONE, LANGUAGE_PREVIEW_APPLIED,
    )
}

private val ZH: Map<String, String> = mapOf(
    TranslationKeys.PANEL_SUBTITLE to "灵萤 · 桌面壁纸 · 内存 {MEMORY_SIZE}",

    TranslationKeys.TAB_MINE to "我的",
    TranslationKeys.TAB_COLOR to "颜色",
    TranslationKeys.TAB_IMPORT to "导入",
    TranslationKeys.TAB_SETTINGS to "设置",

    TranslationKeys.MINE_FILTER_IMAGE to "图片",
    TranslationKeys.MINE_FILTER_VIDEO to "视频",
    TranslationKeys.MINE_FILTER_COLOR to "颜色",

    TranslationKeys.COLOR_KIND_SOLID to "纯色",
    TranslationKeys.COLOR_KIND_GRADIENT to "渐变",
    TranslationKeys.COLOR_KIND_STEPS to "色阶",

    TranslationKeys.TRAY_STYLE_COLOR to "彩色",
    TranslationKeys.TRAY_STYLE_MONO to "单色",

    TranslationKeys.APPEARANCE_DARK to "深色",
    TranslationKeys.APPEARANCE_LIGHT to "浅色",

    TranslationKeys.SPEED_PAUSED to "暂停",

    TranslationKeys.IMPORT_FILTER_ALL to "全部",
    TranslationKeys.IMPORT_FILTER_IMAGE to "图片",
    TranslationKeys.IMPORT_FILTER_VIDEO to "视频",

    TranslationKeys.ROOT_HOME to "主目录",
    TranslationKeys.ROOT_PICTURES to "图片",
    TranslationKeys.ROOT_MOVIES to "影片",
    TranslationKeys.ROOT_DOWNLOADS to "下载",
    TranslationKeys.ROOT_DESKTOP to "桌面",

    TranslationKeys.TYPE_IMAGE to "图片",
    TranslationKeys.TYPE_VIDEO to "视频",

    TranslationKeys.COLOR_SUMMARY_SOLID to "纯色",
    TranslationKeys.COLOR_SUMMARY_GRADIENT to "渐变 · {COUNT} 色",
    TranslationKeys.COLOR_SUMMARY_STEPS to "色阶 · {COUNT} 色 · {STEPS} 阶",
    TranslationKeys.COLOR_CARD_META_GRADIENT to "{COUNT} 色 · {ANGLE}°",
    TranslationKeys.COLOR_CARD_META_STEPS to "{COUNT} 色 · {ANGLE}° · {STEPS} 阶",

    TranslationKeys.EMPTY_LIBRARY_TITLE to "图库还是空的",
    TranslationKeys.EMPTY_LIBRARY_DETAIL to "到「导入」页挑几张图片或视频",
    TranslationKeys.EMPTY_IMAGES_TITLE to "还没有图片",
    TranslationKeys.EMPTY_IMAGES_DETAIL to "到「导入」页挑几张图片",
    TranslationKeys.EMPTY_VIDEOS_TITLE to "还没有视频",
    TranslationKeys.EMPTY_VIDEOS_DETAIL to "到「导入」页导入视频",
    TranslationKeys.EMPTY_COLORS_TITLE to "还没有颜色壁纸",
    TranslationKeys.EMPTY_COLORS_DETAIL to "在「颜色」页保存后出现在这里",
    TranslationKeys.PREVIEW to "预览",
    TranslationKeys.SET_AS_WALLPAPER to "设为壁纸",
    TranslationKeys.OPEN_FILE_LOCATION to "打开文件位置",
    TranslationKeys.REMOVE_FROM_LIBRARY to "从图库移除",
    TranslationKeys.EDIT to "编辑",
    TranslationKeys.REMOVE_FROM_COLORS to "从颜色中移除",
    TranslationKeys.IN_USE to "使用中",
    TranslationKeys.COLOR_WALLPAPER to "颜色壁纸",
    TranslationKeys.MODIFY to "修改",
    TranslationKeys.CANCEL to "取消",

    TranslationKeys.ADD_AND_APPLY to "添加并应用",
    TranslationKeys.COLOR to "颜色",
    TranslationKeys.COLOR_WELL to "颜色 {INDEX}",
    TranslationKeys.ANGLE to "角度",
    TranslationKeys.STEPS to "阶数",
    TranslationKeys.HEX_MODE to "16进制",
    TranslationKeys.DECIMAL_MODE to "10进制",
    TranslationKeys.RANDOM_COLORS to "随机配色",
    TranslationKeys.COLOR_PREVIEW to "颜色预览",
    TranslationKeys.INCREASE_STEPS to "阶数加一",
    TranslationKeys.DECREASE_STEPS to "阶数减一",
    TranslationKeys.STEPS_RANGE_ONE to "{STEPS} 阶",
    TranslationKeys.STEPS_RANGE to "{MIN}–{MAX} 阶",
    TranslationKeys.COMPONENT_SLIDER to "{LABEL} 分量滑杆",

    TranslationKeys.FILE_COUNT_ONE to "{COUNT} 个文件",
    TranslationKeys.FILE_COUNT_MANY to "{COUNT} 个文件",
    TranslationKeys.READING_DIRECTORY to "正在读取目录…",
    TranslationKeys.NO_IMPORTABLE_FILES to "这里没有可导入的图片或视频",
    TranslationKeys.SUPPORTED_FORMATS to "支持 JPG / PNG / WebP / MP4 / MOV / MKV 等常见格式",
    TranslationKeys.CLEAR to "清空",
    TranslationKeys.IMPORT_COUNT to "导入 {COUNT} 项",
    TranslationKeys.SELECT_ALL to "全选",

    TranslationKeys.SECTION_APPEARANCE to "外观",
    TranslationKeys.SECTION_PLAYBACK to "壁纸",
    TranslationKeys.SECTION_STARTUP to "启动与屏保",
    TranslationKeys.SECTION_LANGUAGE to "语言",
    TranslationKeys.SECTION_STORAGE to "存储",

    TranslationKeys.FORMAT_SUPPORT to "格式支持",
    TranslationKeys.FORMAT_SUPPORT_HINT to "图片和视频分别支持哪些格式",
    TranslationKeys.FORMAT_SUPPORT_SUMMARY to "图片 {IMAGES} · 视频 {VIDEOS}",
    TranslationKeys.FORMAT_IMAGE_TITLE to "图片格式",
    TranslationKeys.FORMAT_VIDEO_TITLE to "视频格式",

    TranslationKeys.MENU_BAR_ICON to "菜单栏图标",
    TranslationKeys.MENU_BAR_ICON_HINT to "彩色为萤火虫原色；单色随菜单栏自动切换黑 / 白。",
    TranslationKeys.THEME_MODE to "界面主题",
    TranslationKeys.THEME_MODE_HINT to "深色偏纯黑，浅色偏纯白",
    TranslationKeys.VIDEO_SOUND to "视频声音",
    TranslationKeys.VIDEO_SOUND_HINT to "关闭后视频壁纸保持静音",
    TranslationKeys.VOLUME to "音量",
    TranslationKeys.PLAYBACK_SPEED to "播放速度",
    TranslationKeys.VIDEO_SPEED_DESCRIPTION to "视频播放速度",
    TranslationKeys.DESKTOP_VIDEO_ONLY_HINT to "仅调节桌面视频；锁屏使用系统壁纸",
    TranslationKeys.LAUNCH_AT_LOGIN to "登录时启动",
    TranslationKeys.LAUNCH_AT_LOGIN_HINT to "开机后在状态栏静默运行，不显示 Dock 图标",
    TranslationKeys.SCREENSAVER to "屏幕保护程序",
    TranslationKeys.SCREENSAVER_HINT to "进入屏保时保留当前壁纸",
    TranslationKeys.INTERFACE_LANGUAGE to "语言",
    TranslationKeys.INTERFACE_LANGUAGE_HINT to "切换后立即生效，无需重启",
    TranslationKeys.LIBRARY_FILES to "图库文件",
    TranslationKeys.COLOR_RENDERS to "颜色渲染",
    TranslationKeys.OPEN to "打开",
    TranslationKeys.CLEAR_MEMORY to "清理内存",
    TranslationKeys.CLEAR_MEMORY_HINT to "清掉图片与视频首帧缓存，把不用的内存还给系统",
    TranslationKeys.MEMORY_CLEARED to "已清理内存",

    TranslationKeys.FILE_MISSING to "文件已被移动或删除",
    TranslationKeys.VIDEO_UNAVAILABLE to "视频解码器不可用",
    TranslationKeys.PREVIEW_TITLE to "预览 - {NAME}",
    TranslationKeys.PREVIEW_DIMENSIONS to "尺寸：{WIDTH}×{HEIGHT}",
    TranslationKeys.PREVIEW_FILE_SIZE to "大小：{SIZE}",

    TranslationKeys.APPLIED_VIDEO to "已应用 {NAME}（动态壁纸）",
    TranslationKeys.APPLIED to "已应用 {NAME}",
    TranslationKeys.APPLIED_COLOR to "已应用{SUMMARY}",
    TranslationKeys.ADDED_AND_APPLIED to "已添加并应用{SUMMARY}",
    TranslationKeys.REMOVED_COLOR to "已从颜色列表移除{SUMMARY}",
    TranslationKeys.REMOVED_ITEM to "已从图库移除 {NAME}",
    TranslationKeys.REMOVED_FROM_LIBRARY to "已从图库移除",
    TranslationKeys.RESTORE to "还原",
    TranslationKeys.WALLPAPER_DISABLED to "已禁用壁纸",
    TranslationKeys.WALLPAPER_ENABLED to "已恢复壁纸",
    TranslationKeys.ALL_SPACES_ON to "已开启；请在系统墙纸设置中确认「在所有空间中显示」",
    TranslationKeys.ALL_SPACES_OFF to "已关闭多空间同步",
    TranslationKeys.TRAY_STYLE_SWITCHED to "菜单栏图标已切换为{LABEL}",
    TranslationKeys.IMPORTING_FILES to "正在导入 {COUNT} 个文件…",
    TranslationKeys.IMPORTING_FILE to "正在导入 {NAME}…",
    TranslationKeys.NOTHING_TO_IMPORT to "没有可导入的图片或视频",
    TranslationKeys.IMPORTED to "已导入 {COUNT} 个壁纸",

    TranslationKeys.ADD_LANGUAGE to "添加语言",
    TranslationKeys.LANGUAGE_NAME to "语言名称",
    TranslationKeys.LANGUAGE_NAME_HINT to "显示在语言列表中的名称",
    TranslationKeys.LANGUAGE_DEFAULT_NAME to "自定义语言",
    TranslationKeys.LANGUAGE_BUILT_IN to "内置",
    TranslationKeys.LANGUAGE_DEFAULT to "默认",
    TranslationKeys.LANGUAGE_TRANSLATIONS to "翻译内容",
    TranslationKeys.LANGUAGE_TRANSLATION_HINT to "key 固定为大写加下划线；占位符用 NAME 这样的名字，并用花括号包起来",
    TranslationKeys.LANGUAGE_EDIT_TITLE to "编辑语言",
    TranslationKeys.APPLY to "应用",
    TranslationKeys.DONE to "完成",
    TranslationKeys.RESET to "重置",
    TranslationKeys.IMPORT_JSON to "导入 JSON",
    TranslationKeys.EXPORT_JSON to "导出 JSON",
    TranslationKeys.BACK to "返回",
    TranslationKeys.EDIT_LANGUAGE to "编辑语言",
    TranslationKeys.DELETE_LANGUAGE to "删除语言",
    TranslationKeys.LANGUAGE_SWITCHED to "已切换为 {NAME}",
    TranslationKeys.LANGUAGE_DELETED to "已删除语言 {NAME}",
    TranslationKeys.LANGUAGE_ADDED to "已添加语言 {NAME}",
    TranslationKeys.LANGUAGE_SAVED to "已保存语言 {NAME}",
    TranslationKeys.LANGUAGE_NAME_REQUIRED to "请输入语言名称",
    TranslationKeys.LANGUAGE_NAME_EXISTS to "语言名称已存在",
    TranslationKeys.LANGUAGE_IMPORTED to "已导入 {COUNT} 个 key",
    TranslationKeys.LANGUAGE_IMPORT_FAILED to "导入失败：请选择包含 key-value 的 JSON 文件",
    TranslationKeys.LANGUAGE_NO_KEYS_IMPORTED to "JSON 里没有可导入的 key",
    TranslationKeys.LANGUAGE_EXPORTED to "已导出 JSON",
    TranslationKeys.LANGUAGE_EXPORT_FAILED to "导出失败",
    TranslationKeys.LANGUAGE_RESET_DONE to "已重置",
    TranslationKeys.LANGUAGE_PREVIEW_APPLIED to "已应用预览",
)

private val EN: Map<String, String> = mapOf(
    TranslationKeys.PANEL_SUBTITLE to "Lucerna · Desktop Wallpaper · Mem {MEMORY_SIZE}",

    TranslationKeys.TAB_MINE to "Mine",
    TranslationKeys.TAB_COLOR to "Color",
    TranslationKeys.TAB_IMPORT to "Import",
    TranslationKeys.TAB_SETTINGS to "Settings",

    TranslationKeys.MINE_FILTER_IMAGE to "Images",
    TranslationKeys.MINE_FILTER_VIDEO to "Videos",
    TranslationKeys.MINE_FILTER_COLOR to "Colors",

    TranslationKeys.COLOR_KIND_SOLID to "Solid",
    TranslationKeys.COLOR_KIND_GRADIENT to "Gradient",
    TranslationKeys.COLOR_KIND_STEPS to "Steps",

    TranslationKeys.TRAY_STYLE_COLOR to "Color",
    TranslationKeys.TRAY_STYLE_MONO to "Mono",

    TranslationKeys.APPEARANCE_DARK to "Dark",
    TranslationKeys.APPEARANCE_LIGHT to "Light",

    TranslationKeys.SPEED_PAUSED to "Paused",

    TranslationKeys.IMPORT_FILTER_ALL to "All",
    TranslationKeys.IMPORT_FILTER_IMAGE to "Images",
    TranslationKeys.IMPORT_FILTER_VIDEO to "Videos",

    TranslationKeys.ROOT_HOME to "Home",
    TranslationKeys.ROOT_PICTURES to "Pictures",
    TranslationKeys.ROOT_MOVIES to "Movies",
    TranslationKeys.ROOT_DOWNLOADS to "Downloads",
    TranslationKeys.ROOT_DESKTOP to "Desktop",

    TranslationKeys.TYPE_IMAGE to "Image",
    TranslationKeys.TYPE_VIDEO to "Video",

    TranslationKeys.COLOR_SUMMARY_SOLID to "Solid",
    TranslationKeys.COLOR_SUMMARY_GRADIENT to "Gradient · {COUNT} colors",
    TranslationKeys.COLOR_SUMMARY_STEPS to "Steps · {COUNT} colors · {STEPS} steps",
    TranslationKeys.COLOR_CARD_META_GRADIENT to "{COUNT} colors · {ANGLE}°",
    TranslationKeys.COLOR_CARD_META_STEPS to "{COUNT} colors · {ANGLE}° · {STEPS} steps",

    TranslationKeys.EMPTY_LIBRARY_TITLE to "Your library is empty",
    TranslationKeys.EMPTY_LIBRARY_DETAIL to "Pick some images or videos on the Import tab",
    TranslationKeys.EMPTY_IMAGES_TITLE to "No images yet",
    TranslationKeys.EMPTY_IMAGES_DETAIL to "Pick some images on the Import tab",
    TranslationKeys.EMPTY_VIDEOS_TITLE to "No videos yet",
    TranslationKeys.EMPTY_VIDEOS_DETAIL to "Import videos on the Import tab",
    TranslationKeys.EMPTY_COLORS_TITLE to "No color wallpapers yet",
    TranslationKeys.EMPTY_COLORS_DETAIL to "Colors saved on the Color tab appear here",
    TranslationKeys.PREVIEW to "Preview",
    TranslationKeys.SET_AS_WALLPAPER to "Set as wallpaper",
    TranslationKeys.OPEN_FILE_LOCATION to "Show file location",
    TranslationKeys.REMOVE_FROM_LIBRARY to "Remove from library",
    TranslationKeys.EDIT to "Edit",
    TranslationKeys.REMOVE_FROM_COLORS to "Remove from colors",
    TranslationKeys.IN_USE to "In use",
    TranslationKeys.COLOR_WALLPAPER to "Color wallpaper",
    TranslationKeys.MODIFY to "Modify",
    TranslationKeys.CANCEL to "Cancel",

    TranslationKeys.ADD_AND_APPLY to "Add & Apply",
    TranslationKeys.COLOR to "Color",
    TranslationKeys.COLOR_WELL to "Color {INDEX}",
    TranslationKeys.ANGLE to "Angle",
    TranslationKeys.STEPS to "Steps",
    TranslationKeys.HEX_MODE to "HEX",
    TranslationKeys.DECIMAL_MODE to "DEC",
    TranslationKeys.RANDOM_COLORS to "Random colors",
    TranslationKeys.COLOR_PREVIEW to "Color preview",
    TranslationKeys.INCREASE_STEPS to "Increase steps",
    TranslationKeys.DECREASE_STEPS to "Decrease steps",
    TranslationKeys.STEPS_RANGE_ONE to "{STEPS} steps",
    TranslationKeys.STEPS_RANGE to "{MIN}–{MAX} steps",
    TranslationKeys.COMPONENT_SLIDER to "{LABEL} channel slider",

    TranslationKeys.FILE_COUNT_ONE to "{COUNT} file",
    TranslationKeys.FILE_COUNT_MANY to "{COUNT} files",
    TranslationKeys.READING_DIRECTORY to "Reading folder…",
    TranslationKeys.NO_IMPORTABLE_FILES to "No importable images or videos here",
    TranslationKeys.SUPPORTED_FORMATS to "Supports JPG / PNG / WebP / MP4 / MOV / MKV",
    TranslationKeys.CLEAR to "Clear",
    TranslationKeys.IMPORT_COUNT to "Import {COUNT}",
    TranslationKeys.SELECT_ALL to "Select all",

    TranslationKeys.SECTION_APPEARANCE to "Appearance",
    TranslationKeys.SECTION_PLAYBACK to "Wallpaper",
    TranslationKeys.SECTION_STARTUP to "Startup & Screensaver",
    TranslationKeys.SECTION_LANGUAGE to "Language",
    TranslationKeys.SECTION_STORAGE to "Storage",

    TranslationKeys.FORMAT_SUPPORT to "Supported formats",
    TranslationKeys.FORMAT_SUPPORT_HINT to "Which image and video formats each one takes",
    TranslationKeys.FORMAT_SUPPORT_SUMMARY to "Images {IMAGES} · Videos {VIDEOS}",
    TranslationKeys.FORMAT_IMAGE_TITLE to "Image formats",
    TranslationKeys.FORMAT_VIDEO_TITLE to "Video formats",

    TranslationKeys.MENU_BAR_ICON to "Menu bar icon",
    TranslationKeys.MENU_BAR_ICON_HINT to "Color keeps the firefly's palette; mono follows the menu bar's black / white.",
    TranslationKeys.THEME_MODE to "Theme",
    TranslationKeys.THEME_MODE_HINT to "Dark leans pure black; light leans pure white",
    TranslationKeys.VIDEO_SOUND to "Video sound",
    TranslationKeys.VIDEO_SOUND_HINT to "Video wallpapers stay muted when off",
    TranslationKeys.VOLUME to "Volume",
    TranslationKeys.PLAYBACK_SPEED to "Playback speed",
    TranslationKeys.VIDEO_SPEED_DESCRIPTION to "Video playback speed",
    TranslationKeys.DESKTOP_VIDEO_ONLY_HINT to
            "Applies to desktop video only; the lock screen uses the system wallpaper",
    TranslationKeys.LAUNCH_AT_LOGIN to "Launch at login",
    TranslationKeys.LAUNCH_AT_LOGIN_HINT to
            "Runs quietly in the menu bar after login without a Dock icon",
    TranslationKeys.SCREENSAVER to "Screensaver",
    TranslationKeys.SCREENSAVER_HINT to "Keeps the current wallpaper while the screensaver runs",
    TranslationKeys.INTERFACE_LANGUAGE to "Language",
    TranslationKeys.INTERFACE_LANGUAGE_HINT to "Applies immediately, no restart required",
    TranslationKeys.LIBRARY_FILES to "Library files",
    TranslationKeys.COLOR_RENDERS to "Color renders",
    TranslationKeys.OPEN to "Open",
    TranslationKeys.CLEAR_MEMORY to "Clear memory",
    TranslationKeys.CLEAR_MEMORY_HINT to
            "Drops cached images and video frames, returning unused memory to the system",
    TranslationKeys.MEMORY_CLEARED to "Memory cleared",

    TranslationKeys.FILE_MISSING to "The file has been moved or deleted",
    TranslationKeys.VIDEO_UNAVAILABLE to "Video decoder unavailable",
    TranslationKeys.PREVIEW_TITLE to "Preview - {NAME}",
    TranslationKeys.PREVIEW_DIMENSIONS to "Dimensions: {WIDTH}×{HEIGHT}",
    TranslationKeys.PREVIEW_FILE_SIZE to "Size: {SIZE}",

    TranslationKeys.APPLIED_VIDEO to "Applied {NAME} (video wallpaper)",
    TranslationKeys.APPLIED to "Applied {NAME}",
    TranslationKeys.APPLIED_COLOR to "Applied {SUMMARY}",
    TranslationKeys.ADDED_AND_APPLIED to "Added and applied {SUMMARY}",
    TranslationKeys.REMOVED_COLOR to "Removed {SUMMARY} from colors",
    TranslationKeys.REMOVED_ITEM to "Removed {NAME} from the library",
    TranslationKeys.REMOVED_FROM_LIBRARY to "Removed from library",
    TranslationKeys.RESTORE to "Restore",
    TranslationKeys.WALLPAPER_DISABLED to "Wallpaper disabled",
    TranslationKeys.WALLPAPER_ENABLED to "Wallpaper restored",
    TranslationKeys.ALL_SPACES_ON to
            "Enabled; confirm \"Show on All Spaces\" in the system wallpaper settings",
    TranslationKeys.ALL_SPACES_OFF to "Multi-space sync disabled",
    TranslationKeys.TRAY_STYLE_SWITCHED to "Menu bar icon switched to {LABEL}",
    TranslationKeys.IMPORTING_FILES to "Importing {COUNT} files…",
    TranslationKeys.IMPORTING_FILE to "Importing {NAME}…",
    TranslationKeys.NOTHING_TO_IMPORT to "No importable images or videos",
    TranslationKeys.IMPORTED to "Imported {COUNT} wallpapers",

    TranslationKeys.ADD_LANGUAGE to "Add language",
    TranslationKeys.LANGUAGE_NAME to "Language name",
    TranslationKeys.LANGUAGE_NAME_HINT to "Shown in the language list",
    TranslationKeys.LANGUAGE_DEFAULT_NAME to "Custom language",
    TranslationKeys.LANGUAGE_BUILT_IN to "Built-in",
    TranslationKeys.LANGUAGE_DEFAULT to "Default",
    TranslationKeys.LANGUAGE_TRANSLATIONS to "Translations",
    TranslationKeys.LANGUAGE_TRANSLATION_HINT to
            "Keys stay uppercase with underscores; wrap placeholder names like NAME in braces",
    TranslationKeys.LANGUAGE_EDIT_TITLE to "Edit language",
    TranslationKeys.APPLY to "Apply",
    TranslationKeys.DONE to "Done",
    TranslationKeys.RESET to "Reset",
    TranslationKeys.IMPORT_JSON to "Import JSON",
    TranslationKeys.EXPORT_JSON to "Export JSON",
    TranslationKeys.BACK to "Back",
    TranslationKeys.EDIT_LANGUAGE to "Edit language",
    TranslationKeys.DELETE_LANGUAGE to "Delete language",
    TranslationKeys.LANGUAGE_SWITCHED to "Switched to {NAME}",
    TranslationKeys.LANGUAGE_DELETED to "Deleted language {NAME}",
    TranslationKeys.LANGUAGE_ADDED to "Added language {NAME}",
    TranslationKeys.LANGUAGE_SAVED to "Saved language {NAME}",
    TranslationKeys.LANGUAGE_NAME_REQUIRED to "Enter a language name",
    TranslationKeys.LANGUAGE_NAME_EXISTS to "A language with this name already exists",
    TranslationKeys.LANGUAGE_IMPORTED to "Imported {COUNT} keys",
    TranslationKeys.LANGUAGE_IMPORT_FAILED to "Import failed: choose a JSON object with key-value pairs",
    TranslationKeys.LANGUAGE_NO_KEYS_IMPORTED to "The JSON has no importable keys",
    TranslationKeys.LANGUAGE_EXPORTED to "JSON exported",
    TranslationKeys.LANGUAGE_EXPORT_FAILED to "Export failed",
    TranslationKeys.LANGUAGE_RESET_DONE to "Reset",
    TranslationKeys.LANGUAGE_PREVIEW_APPLIED to "Preview applied",
)

/**
 * 旧版本自定义语言里可能还存着小写占位符（{name}、{count} 等）。
 * 新模板统一用大写 + 下划线；格式化时顺手兼容一下，避免老语言直接显示花括号。
 */
private val LegacyPlaceholders = mapOf(
    "MEMORY_SIZE" to "memoryMb",
    "COUNT" to "count",
    "STEPS" to "steps",
    "ANGLE" to "angle",
    "MIN" to "min",
    "MAX" to "max",
    "LABEL" to "label",
    "NAME" to "name",
    "WIDTH" to "width",
    "HEIGHT" to "height",
    "SIZE" to "size",
    "SUMMARY" to "summary",
)

/**
 * 面板里的全部文案。
 *
 * 内置中文 / 英文来自 [ZH] / [EN]；自定义语言只覆盖它保存过的 key，
 * 没保存的 key 回退到英文，英文也没有时才退回 [CustomLanguage.base]。
 */
class Strings(
    val language: Language,
    val customLanguage: CustomLanguage? = null,
) {
    private fun builtIn(key: String): String? =
        (if (language == Language.EN) EN else ZH)[key]

    private fun raw(key: String): String {
        val custom = customLanguage?.translations?.get(key)?.takeIf { it.isNotBlank() }
        if (custom != null) return custom
        // 自定义语言里找不到的动态文案统一回退到英文；英文也没有时才退回 base
        if (customLanguage != null) {
            EN[key]?.let { return it }
            return (if (customLanguage.base == Language.EN) EN else ZH)[key] ?: key
        }
        return builtIn(key) ?: EN[key] ?: key
    }

    private fun format(key: String, vararg args: Pair<String, Any?>): String {
        var text = raw(key)
        args.forEach { [name, value] ->
            text = text.replace("{$name}", value.toString())
            // 兼容旧自定义语言里的小写占位符
            LegacyPlaceholders[name]?.let { legacy ->
                text = text.replace("{$legacy}", value.toString())
            }
        }
        return text
    }

    /** 当前语言下每个 key 的最终文案，按 [TranslationKeys.ALL] 的顺序。 */
    val values: Map<String, String> by lazy {
        TranslationKeys.ALL.associateWith(::raw)
    }

    // ---- 面板 ----
    /** 品牌名不翻译，和设置页的版本号同源（见 [AppInfo]）。 */
    val appName = AppInfo.NAME

    fun panelSubtitle(memoryMb: Long): String =
        format(TranslationKeys.PANEL_SUBTITLE, "MEMORY_SIZE" to formatMemory(memoryMb))

    /** 内存自适应单位：1024MB 以下保留 MB，以上换成 GB，最多一位小数。 */
    fun formatMemory(memoryMb: Long): String {
        val mb = memoryMb.coerceAtLeast(0)
        if (mb < 1024) return "${mb}MB"
        val gb = mb / 1024.0
        val rounded = (gb * 10).roundToInt() / 10.0
        return if (rounded == rounded.toLong().toDouble()) "${rounded.toLong()}GB" else "${rounded}GB"
    }

    fun tabLabel(tab: PanelTab): String = raw(
        when (tab) {
            PanelTab.MINE -> TranslationKeys.TAB_MINE
            PanelTab.COLOR -> TranslationKeys.TAB_COLOR
            PanelTab.IMPORT -> TranslationKeys.TAB_IMPORT
            PanelTab.SETTINGS -> TranslationKeys.TAB_SETTINGS
        },
    )

    fun mineFilterLabel(filter: MineFilter): String = raw(
        when (filter) {
            MineFilter.IMAGE -> TranslationKeys.MINE_FILTER_IMAGE
            MineFilter.VIDEO -> TranslationKeys.MINE_FILTER_VIDEO
            MineFilter.COLOR -> TranslationKeys.MINE_FILTER_COLOR
        },
    )

    fun colorKindLabel(kind: ColorKind): String = raw(
        when (kind) {
            ColorKind.SOLID -> TranslationKeys.COLOR_KIND_SOLID
            ColorKind.GRADIENT -> TranslationKeys.COLOR_KIND_GRADIENT
            ColorKind.STEPS -> TranslationKeys.COLOR_KIND_STEPS
        },
    )

    fun trayStyleLabel(style: TrayIconStyle): String = raw(
        when (style) {
            TrayIconStyle.COLOR -> TranslationKeys.TRAY_STYLE_COLOR
            TrayIconStyle.MONO -> TranslationKeys.TRAY_STYLE_MONO
        },
    )

    fun appearanceLabel(appearance: Appearance): String = raw(
        when (appearance) {
            Appearance.DARK -> TranslationKeys.APPEARANCE_DARK
            Appearance.LIGHT -> TranslationKeys.APPEARANCE_LIGHT
        },
    )

    fun speedLabel(speed: VideoPlaybackSpeed): String = when (speed) {
        VideoPlaybackSpeed.PAUSED -> raw(TranslationKeys.SPEED_PAUSED)
        VideoPlaybackSpeed.X0_5 -> "x0.5"
        VideoPlaybackSpeed.X1 -> "x1"
        VideoPlaybackSpeed.X1_5 -> "x1.5"
        VideoPlaybackSpeed.X2 -> "x2"
        VideoPlaybackSpeed.X3 -> "x3"
    }

    fun importFilterLabel(filter: ImportFilter): String = raw(
        when (filter) {
            ImportFilter.ALL -> TranslationKeys.IMPORT_FILTER_ALL
            ImportFilter.IMAGE -> TranslationKeys.IMPORT_FILTER_IMAGE
            ImportFilter.VIDEO -> TranslationKeys.IMPORT_FILTER_VIDEO
        },
    )

    fun rootLabel(kind: RootKind): String = raw(
        when (kind) {
            RootKind.HOME -> TranslationKeys.ROOT_HOME
            RootKind.PICTURES -> TranslationKeys.ROOT_PICTURES
            RootKind.MOVIES -> TranslationKeys.ROOT_MOVIES
            RootKind.DOWNLOADS -> TranslationKeys.ROOT_DOWNLOADS
            RootKind.DESKTOP -> TranslationKeys.ROOT_DESKTOP
        },
    )

    fun colorSummary(fill: ColorFill): String = when (fill.kind) {
        ColorKind.SOLID -> raw(TranslationKeys.COLOR_SUMMARY_SOLID)
        ColorKind.GRADIENT -> format(TranslationKeys.COLOR_SUMMARY_GRADIENT, "COUNT" to fill.colors.size)
        ColorKind.STEPS -> format(
            TranslationKeys.COLOR_SUMMARY_STEPS,
            "COUNT" to fill.colors.size,
            "STEPS" to fill.steps,
        )
    }

    /** 色彩卡片底部的一行信息：颜色数量、方向角、色阶数。 */
    fun colorCardMeta(fill: ColorFill): String {
        val angle = fill.angle.roundToInt()
        return when (fill.kind) {
            ColorKind.SOLID -> ""
            ColorKind.GRADIENT -> format(
                TranslationKeys.COLOR_CARD_META_GRADIENT,
                "COUNT" to fill.colors.size,
                "ANGLE" to angle,
            )

            ColorKind.STEPS -> format(
                TranslationKeys.COLOR_CARD_META_STEPS,
                "COUNT" to fill.colors.size,
                "ANGLE" to angle,
                "STEPS" to fill.steps,
            )
        }
    }

    // ---- 我的 ----
    val emptyLibraryTitle = raw(TranslationKeys.EMPTY_LIBRARY_TITLE)
    val emptyLibraryDetail = raw(TranslationKeys.EMPTY_LIBRARY_DETAIL)
    val noImagesTitle = raw(TranslationKeys.EMPTY_IMAGES_TITLE)
    val noImagesDetail = raw(TranslationKeys.EMPTY_IMAGES_DETAIL)
    val noVideosTitle = raw(TranslationKeys.EMPTY_VIDEOS_TITLE)
    val noVideosDetail = raw(TranslationKeys.EMPTY_VIDEOS_DETAIL)
    val noColorsTitle = raw(TranslationKeys.EMPTY_COLORS_TITLE)
    val noColorsDetail = raw(TranslationKeys.EMPTY_COLORS_DETAIL)
    val preview = raw(TranslationKeys.PREVIEW)
    val setAsWallpaper = raw(TranslationKeys.SET_AS_WALLPAPER)
    val openFileLocation = raw(TranslationKeys.OPEN_FILE_LOCATION)
    val removeFromLibrary = raw(TranslationKeys.REMOVE_FROM_LIBRARY)
    val edit = raw(TranslationKeys.EDIT)
    val removeFromColors = raw(TranslationKeys.REMOVE_FROM_COLORS)
    val inUse = raw(TranslationKeys.IN_USE)
    val colorWallpaper = raw(TranslationKeys.COLOR_WALLPAPER)
    val modify = raw(TranslationKeys.MODIFY)
    val cancel = raw(TranslationKeys.CANCEL)

    // ---- 颜色 ----
    val addAndApply = raw(TranslationKeys.ADD_AND_APPLY)
    val color = raw(TranslationKeys.COLOR)

    /** 颜色列表里第 [index] 个色块的无障碍描述（从 1 开始）。 */
    fun colorWell(index: Int): String = format(TranslationKeys.COLOR_WELL, "INDEX" to index)

    val angle = raw(TranslationKeys.ANGLE)
    val stepsLabel = raw(TranslationKeys.STEPS)
    val hexMode = raw(TranslationKeys.HEX_MODE)
    val decimalMode = raw(TranslationKeys.DECIMAL_MODE)
    val randomColors = raw(TranslationKeys.RANDOM_COLORS)
    val colorPreview = raw(TranslationKeys.COLOR_PREVIEW)
    val increaseSteps = raw(TranslationKeys.INCREASE_STEPS)
    val decreaseSteps = raw(TranslationKeys.DECREASE_STEPS)

    fun stepsRange(min: Int, max: Int): String =
        if (min >= max) {
            format(TranslationKeys.STEPS_RANGE_ONE, "STEPS" to max)
        } else {
            format(TranslationKeys.STEPS_RANGE, "MIN" to min, "MAX" to max)
        }

    fun componentSlider(label: String): String =
        format(TranslationKeys.COMPONENT_SLIDER, "LABEL" to label)

    // ---- 导入 ----
    fun fileCount(count: Int): String = format(
        if (count == 1) TranslationKeys.FILE_COUNT_ONE else TranslationKeys.FILE_COUNT_MANY,
        "COUNT" to count,
    )

    val readingDirectory = raw(TranslationKeys.READING_DIRECTORY)
    val noImportableFiles = raw(TranslationKeys.NO_IMPORTABLE_FILES)
    val supportedFormats = raw(TranslationKeys.SUPPORTED_FORMATS)
    val clear = raw(TranslationKeys.CLEAR)
    fun importCount(count: Int): String = format(TranslationKeys.IMPORT_COUNT, "COUNT" to count)
    val selectAll = raw(TranslationKeys.SELECT_ALL)

    // ---- 设置 ----
    val sectionAppearance = raw(TranslationKeys.SECTION_APPEARANCE)
    val sectionPlayback = raw(TranslationKeys.SECTION_PLAYBACK)
    val sectionStartup = raw(TranslationKeys.SECTION_STARTUP)
    val sectionLanguage = raw(TranslationKeys.SECTION_LANGUAGE)
    val sectionStorage = raw(TranslationKeys.SECTION_STORAGE)

    // ---- 格式支持子页面 ----
    val formatSupport = raw(TranslationKeys.FORMAT_SUPPORT)
    val formatSupportHint = raw(TranslationKeys.FORMAT_SUPPORT_HINT)

    /** 设置页入口右侧的数量摘要：图片 7 · 视频 13（数量取自 MediaFormats）。 */
    fun formatSupportSummary(images: Int, videos: Int): String = format(
        TranslationKeys.FORMAT_SUPPORT_SUMMARY,
        "IMAGES" to images,
        "VIDEOS" to videos,
    )

    val formatImageTitle = raw(TranslationKeys.FORMAT_IMAGE_TITLE)
    val formatVideoTitle = raw(TranslationKeys.FORMAT_VIDEO_TITLE)

    val menuBarIcon = raw(TranslationKeys.MENU_BAR_ICON)
    val menuBarIconHint = raw(TranslationKeys.MENU_BAR_ICON_HINT)
    val themeMode = raw(TranslationKeys.THEME_MODE)
    val themeModeHint = raw(TranslationKeys.THEME_MODE_HINT)
    val videoSound = raw(TranslationKeys.VIDEO_SOUND)
    val videoSoundHint = raw(TranslationKeys.VIDEO_SOUND_HINT)
    val volume = raw(TranslationKeys.VOLUME)
    val playbackSpeed = raw(TranslationKeys.PLAYBACK_SPEED)
    val videoSpeedDescription = raw(TranslationKeys.VIDEO_SPEED_DESCRIPTION)
    val desktopVideoOnlyHint = raw(TranslationKeys.DESKTOP_VIDEO_ONLY_HINT)
    val launchAtLogin = raw(TranslationKeys.LAUNCH_AT_LOGIN)
    val launchAtLoginHint = raw(TranslationKeys.LAUNCH_AT_LOGIN_HINT)
    val screensaver = raw(TranslationKeys.SCREENSAVER)
    val screensaverHint = raw(TranslationKeys.SCREENSAVER_HINT)
    val interfaceLanguage = raw(TranslationKeys.INTERFACE_LANGUAGE)
    val interfaceLanguageHint = raw(TranslationKeys.INTERFACE_LANGUAGE_HINT)
    val libraryFiles = raw(TranslationKeys.LIBRARY_FILES)
    val colorRenders = raw(TranslationKeys.COLOR_RENDERS)
    val open = raw(TranslationKeys.OPEN)
    val clearMemory = raw(TranslationKeys.CLEAR_MEMORY)
    val clearMemoryHint = raw(TranslationKeys.CLEAR_MEMORY_HINT)
    val memoryCleared = raw(TranslationKeys.MEMORY_CLEARED)

    // ---- 语言列表 / 自定义语言 ----
    val addLanguage = raw(TranslationKeys.ADD_LANGUAGE)
    val languageName = raw(TranslationKeys.LANGUAGE_NAME)
    val languageNameHint = raw(TranslationKeys.LANGUAGE_NAME_HINT)
    val languageDefaultName = raw(TranslationKeys.LANGUAGE_DEFAULT_NAME)
    val languageBuiltIn = raw(TranslationKeys.LANGUAGE_BUILT_IN)
    val languageDefault = raw(TranslationKeys.LANGUAGE_DEFAULT)
    val languageTranslations = raw(TranslationKeys.LANGUAGE_TRANSLATIONS)
    val languageTranslationHint = raw(TranslationKeys.LANGUAGE_TRANSLATION_HINT)
    val languageEditTitle = raw(TranslationKeys.LANGUAGE_EDIT_TITLE)
    val apply = raw(TranslationKeys.APPLY)
    val done = raw(TranslationKeys.DONE)
    val reset = raw(TranslationKeys.RESET)
    val importJson = raw(TranslationKeys.IMPORT_JSON)
    val exportJson = raw(TranslationKeys.EXPORT_JSON)
    val back = raw(TranslationKeys.BACK)
    val editLanguage = raw(TranslationKeys.EDIT_LANGUAGE)
    val deleteLanguage = raw(TranslationKeys.DELETE_LANGUAGE)
    fun languageSwitched(name: String): String =
        format(TranslationKeys.LANGUAGE_SWITCHED, "NAME" to name)

    fun languageDeleted(name: String): String =
        format(TranslationKeys.LANGUAGE_DELETED, "NAME" to name)

    fun languageAdded(name: String): String =
        format(TranslationKeys.LANGUAGE_ADDED, "NAME" to name)

    fun languageSaved(name: String): String =
        format(TranslationKeys.LANGUAGE_SAVED, "NAME" to name)

    val languageNameRequired = raw(TranslationKeys.LANGUAGE_NAME_REQUIRED)
    val languageNameExists = raw(TranslationKeys.LANGUAGE_NAME_EXISTS)
    fun languageImported(count: Int): String =
        format(TranslationKeys.LANGUAGE_IMPORTED, "COUNT" to count)

    val languageImportFailed = raw(TranslationKeys.LANGUAGE_IMPORT_FAILED)
    val languageNoKeysImported = raw(TranslationKeys.LANGUAGE_NO_KEYS_IMPORTED)
    val languageExported = raw(TranslationKeys.LANGUAGE_EXPORTED)
    val languageExportFailed = raw(TranslationKeys.LANGUAGE_EXPORT_FAILED)
    val languageResetDone = raw(TranslationKeys.LANGUAGE_RESET_DONE)
    val languagePreviewApplied = raw(TranslationKeys.LANGUAGE_PREVIEW_APPLIED)

    // ---- 预览 ----
    val fileMissing = raw(TranslationKeys.FILE_MISSING)
    val videoUnavailable = raw(TranslationKeys.VIDEO_UNAVAILABLE)
    fun previewTitle(name: String): String = format(TranslationKeys.PREVIEW_TITLE, "NAME" to name)
    fun previewDimensions(width: Int, height: Int): String =
        format(TranslationKeys.PREVIEW_DIMENSIONS, "WIDTH" to width, "HEIGHT" to height)

    fun previewFileSize(size: String): String =
        format(TranslationKeys.PREVIEW_FILE_SIZE, "SIZE" to size)

    // ---- 状态提示 ----
    fun applied(name: String): String = format(TranslationKeys.APPLIED, "NAME" to name)

    fun removedColor(summary: String): String =
        format(TranslationKeys.REMOVED_COLOR, "SUMMARY" to summary)

    val removedFromLibrary = raw(TranslationKeys.REMOVED_FROM_LIBRARY)
    val restore = raw(TranslationKeys.RESTORE)
    fun trayStyleSwitched(label: String): String =
        format(TranslationKeys.TRAY_STYLE_SWITCHED, "LABEL" to label)

    fun importingFiles(count: Int): String =
        format(TranslationKeys.IMPORTING_FILES, "COUNT" to count)

    fun importingFile(name: String): String =
        format(TranslationKeys.IMPORTING_FILE, "NAME" to name)

    val nothingToImport = raw(TranslationKeys.NOTHING_TO_IMPORT)
    fun imported(count: Int): String = format(TranslationKeys.IMPORTED, "COUNT" to count)

    companion object {
        const val CHINESE = "中文"
        const val ENGLISH = "English"

        /** 内置语言的完整 key → 文案表；自定义语言的 base 回退也用它。 */
        fun builtIn(language: Language): Map<String, String> =
            if (language == Language.EN) EN else ZH

        private val placeholderPattern = Regex("\\{([A-Z][A-Z0-9_]*)\\}")

        /** 每个 key 可以使用的占位符，按模板里出现的顺序去重。 */
        private val placeholderCache: Map<String, List<String>> by lazy {
            TranslationKeys.ALL.associateWith { key ->
                val names = mutableSetOf<String>()
                listOfNotNull(ZH[key], EN[key]).forEach { template ->
                    placeholderPattern.findAll(template).forEach { match ->
                        names += match.groupValues[1]
                    }
                }
                names.toList()
            }
        }

        fun placeholdersFor(key: String): List<String> = placeholderCache[key].orEmpty()
    }
}

/** 当前组合里的文案；默认中文，由面板按设置提供。 */
val LocalStrings = staticCompositionLocalOf { Strings(Language.ZH) }
