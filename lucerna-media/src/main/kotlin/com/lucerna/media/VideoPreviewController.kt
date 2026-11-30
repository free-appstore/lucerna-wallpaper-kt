package com.lucerna.media

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.openani.mediamp.MediaStatus
import org.openani.mediamp.MediampPlayer
import org.openani.mediamp.features.FramePreview
import org.openani.mediamp.features.PlaybackSpeed
import org.openani.mediamp.togglePlayWhenReady
import java.awt.image.BufferedImage
import kotlin.time.Duration.Companion.seconds

/**
 * 预览窗口的视频控制状态。
 *
 * 只暴露 UI 需要的播放状态、进度和操作；播放器本身仍由 [VideoSurface] 管理。
 * 所有方法都应在 Compose/AWT 主线程调用（按钮、拖拽和键盘事件都在主线程）。
 */
class VideoPreviewController internal constructor(
    private val player: MediampPlayer,
    path: String,
) {
    var isPlaying by mutableStateOf(false)
        private set
    var isEnded by mutableStateOf(false)
        private set
    var positionMillis by mutableLongStateOf(0L)
        private set
    var durationMillis by mutableLongStateOf(0L)
        private set
    var speed by mutableFloatStateOf(1f)
        private set

    private val speedFeature = runCatching { player.features.get(PlaybackSpeed.Key) }.getOrNull()
    private val framePreviewFeature = runCatching { player.features.get(FramePreview.Key) }.getOrNull()

    /**
     * macOS 的 AVFoundation 精确抽帧。MediaMP 的 FramePreview 按关键帧 seek，
     * 同一 GOP 内拖到哪里都是同一帧（常见 1 秒一帧），只在它解不了的容器上兜底。
     */
    private val preciseFrames = if (MacVideoFrameExtractor.supports(path)) {
        MacVideoFrameExtractor(path)
    } else {
        null
    }

    internal suspend fun observe(): Unit = coroutineScope {
        launch {
            player.state.collect { state ->
                isPlaying = state.playWhenReady
                isEnded = state.mediaStatus == MediaStatus.Ended
            }
        }
        launch {
            player.currentPositionMillis.collect { positionMillis = it }
        }
        launch {
            player.mediaProperties.collect { properties ->
                durationMillis = properties?.durationMillis?.coerceAtLeast(0L) ?: 0L
            }
        }
        if (speedFeature != null) {
            launch { speedFeature.valueFlow.collect { speed = it } }
        }
    }

    /** 播放/暂停；播放结束后再点会从头开始。 */
    fun toggle() {
        if (player.state.value.mediaStatus == MediaStatus.Ended) {
            player.seekTo(0L)
            player.play()
        } else {
            player.togglePlayWhenReady()
        }
    }

    fun seekTo(millis: Long) {
        val upper = durationMillis.coerceAtLeast(0L)
        player.seekTo(millis.coerceIn(0L, upper))
    }

    fun skip(deltaMillis: Long) {
        seekTo(positionMillis + deltaMillis)
    }

    fun setPlaybackSpeed(value: Float) {
        speedFeature?.set(value)
        speed = value
    }

    /**
     * 抽取拖拽位置附近的一帧，作为进度条上方的临时预览。
     * 不改变播放位置，松手后才由 UI 调 [seekTo]。
     *
     * 优先用 AVFoundation 精确取帧；不支持的容器退回 MediaMP 的关键帧预览。
     */
    suspend fun previewFrame(positionMillis: Long): BufferedImage? {
        val upper = durationMillis.coerceAtLeast(0L)
        val target = positionMillis.coerceIn(0L, upper)
        preciseFrames?.frameAt(target)?.let { return it }

        val feature = framePreviewFeature ?: return null
        val side = 320
        val frame = withTimeoutOrNull(5.seconds) {
            runCatching {
                feature.getPreviewFrame(
                    positionMillis = target,
                    maxWidth = side,
                    maxHeight = side,
                )
            }.getOrNull()
        } ?: return null
        if (frame.width <= 0 || frame.height <= 0) return null
        return withContext(Dispatchers.IO) {
            BufferedImage(frame.width, frame.height, BufferedImage.TYPE_INT_RGB).apply {
                setRGB(0, 0, frame.width, frame.height, frame.pixels, 0, frame.width)
            }
        }
    }

    /** 播放器销毁前释放原生取帧对象。 */
    internal fun close() {
        preciseFrames?.close()
    }
}
