package com.lucerna.media

import com.lucerna.core.media.VideoThumbnail
import com.lucerna.core.media.VideoThumbnailer
import com.lucerna.core.model.WallpaperItem
import com.lucerna.core.paths.AppPaths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.openani.mediamp.MediampPlayerFactoryLoader
import org.openani.mediamp.features.FramePreview
import org.openani.mediamp.features.PreviewFrame
import org.openani.mediamp.playUri
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.max
import kotlin.time.Duration.Companion.seconds

/**
 * 用 MediaMP 的 FramePreview 从视频里挑一张不是大面积黑色的帧做列表缩略图。
 *
 * 选中的时间点会由调用方写进数据库；下次直接按这个时间抽帧，不再扫描。
 */
class MediaMpVideoThumbnailer(
    private val paths: AppPaths,
) : VideoThumbnailer {

    override suspend fun generate(item: WallpaperItem, frameMillis: Long?): VideoThumbnail? {
        val source = File(item.path)
        if (!source.isFile) return null

        val creation = withContext(Dispatchers.Main) {
            runCatching { MediampPlayerFactoryLoader.first().create(Any(), Dispatchers.Main) }
        }
        val player = creation.getOrNull() ?: return null
        return try {
            withContext(Dispatchers.Main) { player.playUri(item.path, playWhenReady = false) }
            val properties = withTimeoutOrNull(10.seconds) {
                player.mediaProperties.first { it?.durationMillis != null }
            } ?: return null
            val preview = withContext(Dispatchers.Main) {
                runCatching { player.features.get(FramePreview.Key) }.getOrNull()
            } ?: return null

            val duration = properties.durationMillis?.coerceAtLeast(0L) ?: 30_000L
            val preferred = frameMillis?.coerceIn(0L, max(0L, duration))
            val scanPositions = scanPositions(duration)
            val positions = if (preferred != null) {
                listOf(preferred) + scanPositions.filter { it != preferred }
            } else {
                scanPositions
            }
            var best: Pair<PreviewFrame, Long>? = null
            var bestRatio = Float.MAX_VALUE
            var chosen: Pair<PreviewFrame, Long>? = null

            for (position in positions) {
                val frame = withTimeoutOrNull(5.seconds) {
                    runCatching { preview.getPreviewFrame(position, THUMB_WIDTH, THUMB_HEIGHT) }.getOrNull()
                } ?: continue
                // 数据库里已经有选中的帧：优先原样复用；这一帧读取失败时继续扫描其它位置兜底
                if (position == preferred) {
                    chosen = frame to position
                    break
                }
                val ratio = blackRatio(frame)
                if (ratio < bestRatio) {
                    bestRatio = ratio
                    best = frame to position
                }
                // 已经有明确的非黑帧：停在第一张可用的，避免长视频扫太多帧
                if (ratio <= MAX_BLACK_RATIO) {
                    chosen = frame to position
                    break
                }
            }

            val selected = chosen ?: best ?: return null
            val (frame, position) = selected
            val output = writeThumbnail(item, frame) ?: return null
            VideoThumbnail(output, position)
        } finally {
            runCatching { withContext(Dispatchers.Main + NonCancellable) { player.close() } }
        }
    }

    override suspend fun probeSize(item: WallpaperItem): Pair<Int, Int>? {
        if (!File(item.path).isFile) return null
        return probeVideoSize(item.path, timeout = 10.seconds)
    }

    private fun scanPositions(durationMillis: Long): List<Long> {
        val limit = minOf(max(0L, durationMillis), MAX_SCAN_MS)
        val positions = ArrayList<Long>()
        var position = 0L
        while (position <= limit) {
            positions += position
            position += FRAME_STEP_MS
        }
        if (positions.isEmpty()) positions += 0L
        return positions
    }

    private fun blackRatio(frame: PreviewFrame): Float {
        val pixels = frame.pixels
        if (pixels.isEmpty()) return 1f
        var black = 0
        var total = 0
        // 抽样统计即可，640x400 的帧不需要每个像素都数
        var index = 0
        while (index < pixels.size) {
            val pixel = pixels[index]
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            if (r < BLACK_CHANNEL && g < BLACK_CHANNEL && b < BLACK_CHANNEL) black++
            total++
            index += 3
        }
        return if (total == 0) 1f else black.toFloat() / total
    }

    private suspend fun writeThumbnail(item: WallpaperItem, frame: PreviewFrame): File? =
        withContext(Dispatchers.IO) {
            runCatching {
                paths.ensure()
                val image = BufferedImage(frame.width, frame.height, BufferedImage.TYPE_INT_RGB)
                image.setRGB(0, 0, frame.width, frame.height, frame.pixels, 0, frame.width)
                val output = paths.thumbnailDir.resolve("${item.id}.png").toFile()
                ImageIO.write(image, "png", output)
                output
            }.getOrNull()
        }

    private companion object {
        const val THUMB_WIDTH = 640
        const val THUMB_HEIGHT = 400
        const val BLACK_CHANNEL = 24
        const val MAX_BLACK_RATIO = 0.35f
        const val FRAME_STEP_MS = 1_000L
        const val MAX_SCAN_MS = 30_000L
    }
}
