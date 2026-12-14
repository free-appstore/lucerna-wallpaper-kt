package com.lucerna.media

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import java.awt.GraphicsEnvironment
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import javax.imageio.ImageIO
import javax.swing.SwingUtilities
import org.jetbrains.skiko.SkiaLayer
import org.openani.mediamp.mpv.utils.findSkiaLayer
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.assertions.withClue

/**
 * 端到端冒烟：真开一个窗口用 [VideoSurface] 播一段本地视频，并截图确认画面真的画出来了。
 *
 * 覆盖的是「点开视频预览就闪退」那个 bug 的完整链路：ServiceLoader → mpv 播放器 →
 * MediaMP 的 Compose surface → 反射 SkiaLayer → Metal 零拷贝出帧。
 *
 * 需要图形会话、ffmpeg（用来现造测试视频）和 mpv 原生库，所以默认跳过：
 *
 * ```
 * ./gradlew :lucerna-media:test --tests "com.lucerna.media.VideoSurfaceSmokeTest" -Dlucerna.video.smoke=true
 * ```
 */
class VideoSurfaceSmokeTest : FunSpec({
    fun findFfmpeg(): File? = listOf("/opt/homebrew/bin/ffmpeg", "/usr/local/bin/ffmpeg")
        .map(::File)
        .firstOrNull { it.canExecute() }

    /** 用 ffmpeg 现造一段 2 秒的彩色测试视频；没有 ffmpeg 时测试会被禁用。 */
    fun makeTestVideo(): File {
        val ffmpeg = findFfmpeg() ?: error("没找到 ffmpeg")

        val file = File.createTempFile("lucerna-smoke", ".mp4").apply { delete() }
        val process = ProcessBuilder(
            ffmpeg.absolutePath,
            "-y",
            "-f", "lavfi",
            "-i", "testsrc=size=160x120:rate=10:duration=2",
            "-pix_fmt", "yuv420p",
            "-c:v", "libx264",
            file.absolutePath,
        ).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        check(process.waitFor() == 0 && file.length() > 0) { "生成测试视频失败：$output" }
        return file
    }

    fun captureBrightPixels(layer: SkiaLayer): Int {
        val bitmap = layer.screenshot() ?: return 0
        val image = try {
            val skiaImage = org.jetbrains.skia.Image.makeFromBitmap(bitmap)
            val data = try {
                skiaImage.encodeToData()?.bytes
            } finally {
                skiaImage.close()
            }
            data?.let { ImageIO.read(ByteArrayInputStream(it)) }
        } finally {
            bitmap.close()
        } ?: return 0

        var bright = 0
        for (y in 0 until image.height) {
            for (x in 0 until image.width) {
                val rgb = image.getRGB(x, y)
                val r = (rgb shr 16) and 0xFF
                val g = (rgb shr 8) and 0xFF
                val b = rgb and 0xFF
                if (r + g + b > 200) bright++
            }
        }
        return bright
    }

    /** 截图并数一下有几成亮像素（测试图是彩色条纹 + 走动的方块，全黑窗口不会有亮像素）。 */
    fun brightPixelCount(layer: SkiaLayer): Int {
        var bright = 0
        // SkiaLayer.screenshot() 走 Skia 的 picture 锁，只在事件线程上截
        SwingUtilities.invokeAndWait { bright = captureBrightPixels(layer) }
        return bright
    }

    fun <T : Any> awaitValue(what: String, timeoutMillis: Long = 20_000, block: () -> T?): T? {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline) {
            // 把 AWT 事件队列推完：Skiko 在事件线程上才真正建渲染器、上传第一帧
            SwingUtilities.invokeAndWait { }
            block()?.let { return it }
            Thread.sleep(100)
        }
        throw AssertionError("等了 ${timeoutMillis}ms 也没拿到$what")
    }

    test("video surface draws frames without crashing").config(
        enabled = System.getProperty("lucerna.video.smoke") == "true" &&
            !GraphicsEnvironment.isHeadless() &&
            findFfmpeg() != null,
    ) {
        val video = makeTestVideo()
        val windowRef = AtomicReference<ComposeWindow?>(null)
        try {
            SwingUtilities.invokeAndWait {
                val window = ComposeWindow()
                window.setContent {
                    VideoSurface(
                        path = video.absolutePath,
                        unavailableText = "unavailable",
                        modifier = Modifier.fillMaxSize(),
                        loop = true,
                    )
                }
                window.setSize(320, 240)
                window.isVisible = true
                windowRef.set(window)
            }

            val layer = withClue("窗口里没有 SkiaLayer") {
                awaitValue("SkiaLayer") { windowRef.get()?.findSkiaLayer() }.shouldNotBeNull()
            }

            val bitmap = awaitValue("视频画面", timeoutMillis = 30_000) {
                brightPixelCount(layer)
                    .takeIf { it > 0 }
            }
            (bitmap!! > 0).shouldBe(true, "窗口里全是黑的，说明视频帧没画出来（bitmap=$bitmap）")
        } finally {
            SwingUtilities.invokeAndWait {
                windowRef.get()?.let {
                    it.isVisible = false
                    it.dispose()
                }
            }
            video.delete()
        }
    }
})
