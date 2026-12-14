package com.lucerna.media

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.graphics.Color
import com.lucerna.media.mediampcompat.SkikoDirectContextAccess
import java.awt.GraphicsEnvironment
import java.util.concurrent.atomic.AtomicReference
import javax.swing.SwingUtilities
import org.jetbrains.skiko.SkiaLayer
import org.openani.mediamp.mpv.utils.SkiaLayerRedrawer
import org.openani.mediamp.mpv.utils.SkiaMetalInterop
import org.openani.mediamp.mpv.utils.findSkiaLayer
import org.openani.mediamp.mpv.utils.isSkikoMetalRedrawer
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.assertions.withClue

/**
 * 在真实 Skiko 窗口上验证兼容垫片能抓到渲染器 / MTLDevice / DirectContext——也就是
 * MediaMP 预览视频时走的那条反射链路。
 *
 * 需要图形会话，而且会短暂弹出一个窗口，所以默认跳过；手动验证视频渲染链路时用：
 *
 * ```
 * ./gradlew :lucerna-media:test --tests "com.lucerna.media.SkiaRendererSmokeTest" -Dlucerna.skia.smoke=true
 * ```
 */
class SkiaRendererSmokeTest : FunSpec({
    fun <T : Any> awaitValue(what: String, timeoutMillis: Long = 15_000, block: () -> T?): T? {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline) {
            // 把 AWT 事件队列推完：Skiko 在事件线程上才真正建渲染器、上传第一帧
            SwingUtilities.invokeAndWait { }
            block()?.let { return it }
            Thread.sleep(50)
        }
        throw AssertionError("等了 ${timeoutMillis}ms 也没拿到$what")
    }

    test("shim resolves the live skiko metal renderer").config(
        enabled = System.getProperty("lucerna.skia.smoke") == "true" && !GraphicsEnvironment.isHeadless(),
    ) {
        val windowRef = AtomicReference<ComposeWindow?>(null)
        val failure = AtomicReference<Throwable?>(null)

        try {
            // AWT 要求窗口在事件线程上创建和显示
            SwingUtilities.invokeAndWait {
                try {
                    val window = ComposeWindow()
                    window.setContent {
                        Box(Modifier.fillMaxSize().background(Color(0xFF102030)))
                    }
                    window.setSize(320, 200)
                    window.isVisible = true
                    windowRef.set(window)
                } catch (t: Throwable) {
                    failure.set(t)
                }
            }
            failure.get()?.let { throw AssertionError("创建冒烟窗口失败", it) }

            val layer = awaitValue("SkiaLayer") { windowRef.get()?.findSkiaLayer() }.shouldNotBeNull()

            val layerRedrawer = SkiaLayerRedrawer(layer)
            val renderer = withClue("SkiaLayer 迟迟没有渲染器（skiko 内部 API 又变了？）") {
                awaitValue("Skia 渲染器") { layerRedrawer.redrawerOrNull }.shouldNotBeNull()
            }
            (isSkikoMetalRedrawer(renderer.javaClass)).shouldBe(
                true,
                "渲染器 ${renderer.javaClass.name} 没被识别成 Metal，会退回 CPU 回读",
            )

            val interop = SkiaMetalInterop(layerRedrawer)
            val devicePtr = awaitValue("MTLDevice 指针") { interop.renderDevicePtr }
            (devicePtr!! > 0L).shouldBe(true, "SkiaMetalInterop 拿不到 MTLDevice，零拷贝路径不可用")

            (SkikoDirectContextAccess(renderer.javaClass).isSupported).shouldBe(
                true,
                "拿不到 Skia 的 DirectContext（Metal 环纹理需要它）",
            )
            val directContext = awaitValue("Skia DirectContext") { interop.directContext }
            directContext.shouldNotBeNull()
        } finally {
            SwingUtilities.invokeAndWait {
                windowRef.get()?.let {
                    it.isVisible = false
                    it.dispose()
                }
            }
        }
    }
})
