package com.lucerna.core.media

import com.lucerna.core.model.WallpaperItem
import java.io.File

/** 视频列表缩略图：文件本身 + 这张图对应的视频时间点。 */
data class VideoThumbnail(
    val file: File,
    /** 生成缩略图时选中的帧位置（毫秒），会写入数据库，下次直接复用。 */
    val frameMillis: Long,
)

/**
 * 生成视频缩略图。
 *
 * [frameMillis] 非空时表示数据库里已经有上次选中的帧，只需要在这个时间点重新生成文件；
 * 为空时才从头扫描并跳过黑色帧。
 */
interface VideoThumbnailer {
    suspend fun generate(item: WallpaperItem, frameMillis: Long? = null): VideoThumbnail?

    /**
     * 只读取视频显示宽高，不生成缩略图。
     *
     * 老版本导入的视频可能已有缩略图但没有尺寸；启动补数据时用它补一次，避免重新抽帧。
     */
    suspend fun probeSize(item: WallpaperItem): Pair<Int, Int>? = null
}
