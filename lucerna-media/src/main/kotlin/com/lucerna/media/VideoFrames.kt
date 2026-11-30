package com.lucerna.media

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.openani.mediamp.MediampPlayerFactoryLoader
import org.openani.mediamp.features.FramePreview
import org.openani.mediamp.playUri
import java.awt.image.BufferedImage
import java.io.File
import kotlin.time.Duration.Companion.seconds

/**
 * 取视频首帧，供图库缩略图与预览窗口左侧的视频列表使用。
 *
 * - macOS 上 AVFoundation 能解的容器（mp4 / mov / m4v）直接走 [MacVideoFrameExtractor]，
 *   不用创建播放器，本地文件一帧只要几毫秒；
 * - 其它容器 / 平台退回 MediaMP 的 FramePreview（定位到 0 秒，即首帧）。
 *
 * 小尺寸的帧会做少量缓存：预览列表来回滚动时不会重复抽帧。
 * 返回的图片只读，调用方不要修改。
 */
object VideoFrames {

    /** 默认最长边（像素）；宽高按原比例缩进这个方框。 */
    const val DEFAULT_MAX_SIDE = 320

    /** 只有缩略图尺寸的帧才进缓存，避免把大图留在内存里。 */
    private const val CACHE_MAX_SIDE = 256
    private const val CACHE_LIMIT = 24

    private val MEDIA_LOAD_TIMEOUT = 5.seconds
    private val FRAME_TIMEOUT = 5.seconds

    /** 按访问顺序淘汰的缩略图缓存；键里带上文件修改时间，文件换了就重新抽帧。 */
    private val cache = object : LinkedHashMap<String, BufferedImage>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, BufferedImage>): Boolean =
            size > CACHE_LIMIT
    }

    /** 取视频首帧；文件不存在、格式不支持或解码失败时返回 null。 */
    suspend fun firstFrame(path: String, maxSide: Int = DEFAULT_MAX_SIDE): BufferedImage? {
        val file = File(path)
        if (!file.isFile) return null

        val cacheable = maxSide <= CACHE_MAX_SIDE
        val key = if (cacheable) "${file.path}|$maxSide|${file.lastModified()}" else null
        if (key != null) synchronized(cache) { cache[key] }?.let { return it }

        val frame = extract(file, maxSide) ?: return null
        if (key != null) synchronized(cache) { cache[key] = frame }
        return frame
    }

    /** 清空首帧缓存；面板 / 预览关掉后调用，把内存还给系统。 */
    fun clearCache() {
        synchronized(cache) { cache.clear() }
    }

    private suspend fun extract(file: File, maxSide: Int): BufferedImage? = try {
        if (MacVideoFrameExtractor.supports(file.path)) {
            extractWithAVFoundation(file.path, maxSide)
        } else {
            extractWithMediaMp(file.path, maxSide)
        }
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: Throwable) {
        // 解不了就当没有首帧，调用方显示占位图
        null
    }

    /** macOS：AVFoundation 精确取 0 秒的一帧，不需要播放器。 */
    private suspend fun extractWithAVFoundation(path: String, maxSide: Int): BufferedImage? =
        withContext(Dispatchers.IO) {
            val extractor = MacVideoFrameExtractor(path, maxSide)
            extractor.use { it.frameAt(0L) }
        }

    /** 其它容器 / 平台：起一个暂停的播放器，用 FramePreview 取第一帧。 */
    private suspend fun extractWithMediaMp(path: String, maxSide: Int): BufferedImage? {
        val creation = withContext(Dispatchers.Main) {
            runCatching { MediampPlayerFactoryLoader.first().create(Any(), Dispatchers.Main) }
        }
        val player = creation.getOrNull() ?: return null
        return try {
            withContext(Dispatchers.Main) {
                runCatching { player.playUri(path, playWhenReady = false) }
            }
            withTimeoutOrNull(MEDIA_LOAD_TIMEOUT) {
                player.mediaProperties.first { it != null }
            } ?: return null
            val preview = withContext(Dispatchers.Main) {
                runCatching { player.features[FramePreview.Key] }.getOrNull()
            } ?: return null
            val frame = withTimeoutOrNull(FRAME_TIMEOUT) {
                runCatching { preview.getPreviewFrame(0L, maxSide, maxSide) }
                    .onFailure {
                        if (it is CancellationException) {
                            ensureActive()
                        }
                    }.getOrNull()
            } ?: return null
            if (frame.width <= 0 || frame.height <= 0) return null
            withContext(Dispatchers.IO) {
                BufferedImage(frame.width, frame.height, BufferedImage.TYPE_INT_RGB).apply {
                    setRGB(0, 0, frame.width, frame.height, frame.pixels, 0, frame.width)
                }
            }
        } finally {
            runCatching { withContext(Dispatchers.Main + NonCancellable) { player.close() } }
                .onFailure {
                    if (it is CancellationException) {
                        currentCoroutineContext().ensureActive()
                    }
                }
        }
    }
}
