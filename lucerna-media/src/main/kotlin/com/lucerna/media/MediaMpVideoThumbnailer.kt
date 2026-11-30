package com.lucerna.media

import com.lucerna.core.media.VideoPoster
import com.lucerna.core.media.VideoThumbnail
import com.lucerna.core.media.VideoThumbnailer
import com.lucerna.core.model.WallpaperItem
import com.lucerna.core.paths.AppPaths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.time.Duration.Companion.seconds

/**
 * 取视频首帧做图库缩略图。
 *
 * 不做黑帧检测：只抽 0 秒这一帧就结束，导入后马上能在图库 / 预览列表里看到画面。
 * macOS 上由 [VideoFrames] 优先走 AVFoundation，其它容器 / 平台退回 MediaMP。
 */
class MediaMpVideoThumbnailer(
    private val paths: AppPaths,
) : VideoThumbnailer {

    override suspend fun generate(item: WallpaperItem): VideoThumbnail? {
        if (!File(item.path).isFile) return null
        val frame = VideoFrames.firstFrame(item.path, THUMB_SIDE)
        val output = if (frame != null) writeThumbnail(item, frame) else posterFallback(item)
        return output?.let { VideoThumbnail(file = it, frameMillis = 0L) }
    }

    override suspend fun probeSize(item: WallpaperItem): Pair<Int, Int>? {
        if (!File(item.path).isFile) return null
        return probeVideoSize(item.path, timeout = 10.seconds)
    }

    private suspend fun writeThumbnail(item: WallpaperItem, frame: BufferedImage): File? =
        withContext(Dispatchers.IO) {
            runCatching {
                paths.ensure()
                val output = paths.thumbnailDir.resolve("${item.id}.png").toFile()
                ImageIO.write(frame, "png", output)
                output
            }.getOrNull()
        }

    /**
     * 抽帧失败时用导入阶段已经做好的封面兜底（Quick Look / ffmpeg）。
     *
     * 至少让图库卡片能显示一张画面，而不是一直停在占位图。
     */
    private suspend fun posterFallback(item: WallpaperItem): File? =
        withContext(Dispatchers.IO) { runCatching { VideoPoster.ensure(paths, item) }.getOrNull() }

    private companion object {
        /** 缩略图最长边：卡片按 2x 显示也足够清晰。 */
        const val THUMB_SIDE = 640
    }
}
