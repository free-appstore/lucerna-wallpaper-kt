package com.lucerna.media

import com.lucerna.media.mediampcompat.SkikoDirectContextAccess
import com.lucerna.media.mediampcompat.skikoFieldOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.openani.mediamp.mpv.utils.SkiaLayerRedrawer
import org.openani.mediamp.mpv.utils.isSkikoMetalRedrawer

/**
 * 校验 `org.openani.mediamp.mpv.utils` 下的兼容垫片真的生效。
 *
 * 垫片是「同名类覆盖」：它和 MediaMP 0.5.3 jar 里的类全限定名一样，靠 classpath
 * 顺序取胜（本项目模块输出排在依赖 jar 之前）。如果哪天打包顺序变了、或者 mediamp
 * 升级到 0.6.0+ 自带了 CMP 1.13 适配，这里会失败，提醒去看那两个文件是否还该存在。
 */
class SkiaCompatShimTest {

    private val loader: ClassLoader get() = javaClass.classLoader

    private fun loadedLocation(className: String): String {
        val clazz = Class.forName(className, false, loader)
        return clazz.protectionDomain.codeSource.location.toString()
    }

    @Test
    fun `shim classes shadow mediamp jar`() {
        val shimClasses = listOf(
            "org.openani.mediamp.mpv.utils.SkiaLayerRedrawer",
            "org.openani.mediamp.mpv.utils.SkiaMetalInterop",
            "org.openani.mediamp.mpv.utils.SkiaMetalInteropKt",
        )
        for (className in shimClasses) {
            val location = loadedLocation(className)
            assertFalse(
                "$className 来自 ${location}，说明 mediamp jar 里的实现抢先被加载了，" +
                    "兼容垫片没生效（检查 classpath 顺序）",
                location.endsWith(".jar"),
            )
            assertTrue(
                "$className 来自本项目的兼容垫片吗？实际来源：$location",
                location.contains("lucerna-media") || location.contains("lucerna_app"),
            )
        }
    }

    @Test
    fun `shim class initializes without touching fragile skiko internals`() {
        // 原实现在 <clinit> 里 getMethod("getRedrawer$skiko")，skiko 0.156 下直接抛
        // ExceptionInInitializerError 把进程带崩。垫片必须能安全初始化。
        Class.forName("org.openani.mediamp.mpv.utils.SkiaLayerRedrawer", true, loader)
    }

    @Test
    fun `current skiko metal renderer is recognized`() {
        val rendererClass = runCatching {
            Class.forName("org.jetbrains.skiko.renderer.MetalRenderer", false, loader)
        }.getOrNull()
        assumeTrue("当前 skiko 没有 renderer.MetalRenderer（不是 CMP 1.13+）", rendererClass != null)

        assertTrue("MetalRenderer 必须被识别为 Metal 渲染器", isSkikoMetalRedrawer(rendererClass!!))
        assertNotNull(
            "MetalRenderer 应当有 adapter 字段（SkiaMetalInterop 靠它拿 MTLDevice）",
            rendererClass.skikoFieldOrNull("adapter"),
        )
        assertTrue(
            "adapter 应当提供 getPtr()",
            rendererClass.skikoFieldOrNull("adapter")!!.type.getMethod("getPtr") != null,
        )
        assertTrue(
            "MetalRenderer 应当能取到 DirectContext（SkiaMetalInterop 靠它建 Skia surface）",
            SkikoDirectContextAccess(rendererClass).isSupported,
        )
    }

    @Test
    fun `legacy skiko metal redrawer names are still recognized`() {
        val legacyClass = runCatching {
            Class.forName("org.jetbrains.skiko.redrawer.MetalRedrawer", false, loader)
        }.getOrNull()
        assumeTrue("当前 skiko 是 0.156+，没有旧版 MetalRedrawer", legacyClass != null)
        assertTrue(isSkikoMetalRedrawer(legacyClass!!))
    }

    @Test
    fun `keeps the redrawer getter other platform interops link against`() {
        // mediamp 0.5.3 的 SkiaDirectXInterop / SkiaOpenGLInterop / SkiaWindowsOpenGLInterop
        // 都引用 SkiaLayerRedrawer.getRedrawer()。垫片少了它，release 包的 ProGuard 会报
        // unresolved reference，packageReleaseDmg 直接失败（macOS 上这几个类根本不会加载）。
        assertNotNull(SkiaLayerRedrawer::class.java.getMethod("getRedrawer"))
    }

    @Test
    fun `software renderer falls back to readback`() {
        val softwareClass = runCatching {
            Class.forName("org.jetbrains.skiko.renderer.SoftwareRenderer", false, loader)
        }.getOrNull() ?: runCatching {
            Class.forName("org.jetbrains.skiko.redrawer.SoftwareRedrawer", false, loader)
        }.getOrNull()
        assumeTrue("找不到 Skiko 的软件渲染器", softwareClass != null)
        assertEquals(false, isSkikoMetalRedrawer(softwareClass!!))
    }
}
