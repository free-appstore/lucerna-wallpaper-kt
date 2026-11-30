package com.lucerna.core.media

import com.lucerna.core.model.WallpaperItem
import java.io.File

/**
 * 视频列表缩略图：文件本身 + 这张图对应的视频时间点。
 *
 * 缩略图固定取视频首帧，所以 [frameMillis] 是 0；它同时用来标记
 * 「缩略图已经生成过」，写进数据库后下次启动直接复用。
 */
data class VideoThumbnail(
    val file: File,
    /** 生成缩略图时取帧的位置（毫秒）；首帧为 0。 */
    val frameMillis: Long,
)

/**
 * 生成视频缩略图。
 *
 * 固定取首帧，不做黑帧检测：一次取帧就能完成，导入后马上就能看到预览。
 */
interface VideoThumbnailer {
    suspend fun generate(item: WallpaperItem): VideoThumbnail?

    /**
     * 只读取视频显示宽高，不生成缩略图。
     *
     * 老版本导入的视频可能已有缩略图但没有尺寸；启动补数据时用它补一次，避免重新抽帧。
     */
    suspend fun probeSize(item: WallpaperItem): Pair<Int, Int>? = null
}
