package com.lucerna.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** 当前壁纸来自图库还是色彩填充。 */
@Serializable
enum class WallpaperSource {
    @SerialName("library")
    LIBRARY,

    @SerialName("color")
    COLOR,
}

/** 菜单栏图标的配色：彩色萤火虫，或跟随菜单栏前景色的单色剪影。 */
@Serializable
enum class TrayIconStyle {
    @SerialName("color")
    COLOR,

    @SerialName("mono")
    MONO,
}

/** 界面语言；切换后立即生效。 */
@Serializable
enum class Language {
    @SerialName("zh")
    ZH,

    @SerialName("en")
    EN,
}

/** 界面主题：深色偏纯黑，浅色偏纯白。 */
@Serializable
enum class Appearance {
    @SerialName("dark")
    DARK,

    @SerialName("light")
    LIGHT,
}

/**
 * 持久化的用户偏好。
 *
 * 所有字段都带默认值，老版本配置缺少字段时按默认值补齐。
 */
@Serializable
data class Settings(
    val version: Int = 1,
    val currentWallpaperId: String? = null,
    val currentSource: WallpaperSource = WallpaperSource.LIBRARY,
    val colorFill: ColorFill = ColorFill.default(),
    /** 「我的 - 色彩」列表，最近添加的在前；[colorFill] 可能不在其中。 */
    val savedColors: List<ColorFill> = emptyList(),
    /** 壁纸音量，0..1。 */
    val volume: Float = 0.8f,
    /** 是否播放视频壁纸的声音。 */
    val audioEnabled: Boolean = false,
    /** 视频壁纸播放速度；0 表示暂停，取值见 [VideoPlaybackSpeed]。 */
    val videoSpeed: Float = 1f,
    /** 禁用后暂停视频壁纸播放，启动时也不自动恢复。 */
    val disabled: Boolean = false,
    val launchAtLogin: Boolean = false,
    /** 进入屏保时是否保留当前壁纸。 */
    val screensaverWallpaper: Boolean = true,
    /** 用户已在系统设置中打开「在所有空间中显示」。 */
    val allSpacesShared: Boolean = false,
    /** 菜单栏图标配色。 */
    val trayIconStyle: TrayIconStyle = TrayIconStyle.COLOR,
    /** 界面语言。 */
    val language: Language = Language.ZH,
    /**
     * 当前激活的语言 ID：内置语言是 `ZH` / `EN`，自定义语言是 [CustomLanguage.id]。
     * 为空时跟随 [language]（兼容老版本设置）。
     */
    val activeLanguageId: String? = null,
    /** 用户添加的自定义语言；内置中文 / 英文不在其中，不能删除。 */
    val customLanguages: List<CustomLanguage> = emptyList(),
    /** 界面主题；默认深色。 */
    val appearance: Appearance = Appearance.DARK,
    /** 导入页上次浏览的目录。 */
    val importDir: String? = null,
) {
    /** 实际生效的语言 ID。 */
    val resolvedLanguageId: String
        get() = activeLanguageId?.takeIf { it.isNotBlank() } ?: language.name

    /** 当前选中的自定义语言；内置语言或目标已被删除时返回 null。 */
    fun activeCustomLanguage(): CustomLanguage? =
        customLanguages.firstOrNull { it.id == resolvedLanguageId }

    fun normalized(): Settings {
        val safeCustomLanguages = customLanguages
            .map { it.normalized() }
            .filter { language ->
                language.id.isNotBlank() &&
                    language.name.isNotBlank() &&
                    language.id != Language.ZH.name &&
                    language.id != Language.EN.name
            }
            .distinctBy { it.id }
        val activeCustom = safeCustomLanguages.firstOrNull { it.id == activeLanguageId }
        val safeActiveId = activeLanguageId?.takeIf { id ->
            id == Language.ZH.name || id == Language.EN.name || activeCustom != null
        }
        val safeLanguage = when (safeActiveId) {
            Language.ZH.name -> Language.ZH
            Language.EN.name -> Language.EN
            else -> activeCustom?.base ?: language
        }
        return copy(
            volume = volume.coerceIn(0f, 1f),
            videoSpeed = VideoPlaybackSpeed.normalize(videoSpeed),
            colorFill = colorFill.normalized(),
            // 去重后每份色彩只留一条，避免同一份色彩在「我的」里重复出现
            savedColors = savedColors.map { it.normalized() }.distinct(),
            language = safeLanguage,
            activeLanguageId = safeActiveId,
            customLanguages = safeCustomLanguages,
        )
    }
}
