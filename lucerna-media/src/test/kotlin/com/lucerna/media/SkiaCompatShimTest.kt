package com.lucerna.media

import com.lucerna.media.mediampcompat.SkikoDirectContextAccess
import com.lucerna.media.mediampcompat.skikoFieldOrNull
import org.openani.mediamp.mpv.utils.SkiaLayerRedrawer
import org.openani.mediamp.mpv.utils.isSkikoMetalRedrawer
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.assertions.withClue

/**
 * 校验 `org.openani.mediamp.mpv.utils` 下的兼容垫片真的生效。
 *
 * 垫片是「同名类覆盖」：它和 MediaMP 0.5.3 jar 里的类全限定名一样，靠 classpath
 * 顺序取胜（本项目模块输出排在依赖 jar 之前）。如果哪天打包顺序变了、或者 mediamp
 * 升级到 0.6.0+ 自带了 CMP 1.13 适配，这里会失败，提醒去看那两个文件是否还该存在。
 */
class SkiaCompatShimTest : FunSpec({
    val loader: ClassLoader = SkiaCompatShimTest::class.java.classLoader

    fun loadedLocation(className: String): String {
        val clazz = Class.forName(className, false, loader)
        return clazz.protectionDomain.codeSource.location.toString()
    }

    test("shim classes shadow mediamp jar") {
        val shimClasses = listOf(
            "org.openani.mediamp.mpv.utils.SkiaLayerRedrawer",
            "org.openani.mediamp.mpv.utils.SkiaMetalInterop",
            "org.openani.mediamp.mpv.utils.SkiaMetalInteropKt",
        )
        for (className in shimClasses) {
            val location = loadedLocation(className)
            (location.endsWith(".jar")).shouldBe(
                false,
                "$className 来自 ${location}，说明 mediamp jar 里的实现抢先被加载了，" +
                    "兼容垫片没生效（检查 classpath 顺序）",
            )
            (location.contains("lucerna-media") || location.contains("lucerna_app")).shouldBe(
                true,
                "$className 来自本项目的兼容垫片吗？实际来源：$location",
            )
        }
    }

    test("shim class initializes without touching fragile skiko internals") {
        // 原实现在 <clinit> 里 getMethod("getRedrawer$skiko")，skiko 0.156 下直接抛
        // ExceptionInInitializerError 把进程带崩。垫片必须能安全初始化。
        Class.forName("org.openani.mediamp.mpv.utils.SkiaLayerRedrawer", true, loader)
    }

    test("current skiko metal renderer is recognized").config(
        enabled = runCatching {
            Class.forName("org.jetbrains.skiko.renderer.MetalRenderer", false, loader)
        }.isSuccess,
    ) {
        val rendererClass = Class.forName("org.jetbrains.skiko.renderer.MetalRenderer", false, loader)

        (isSkikoMetalRedrawer(rendererClass)).shouldBe(true, "MetalRenderer 必须被识别为 Metal 渲染器")
        withClue("MetalRenderer 应当有 adapter 字段（SkiaMetalInterop 靠它拿 MTLDevice）") {
            (rendererClass.skikoFieldOrNull("adapter")).shouldNotBeNull()
        }
        (rendererClass.skikoFieldOrNull("adapter")!!.type.getMethod("getPtr") != null)
            .shouldBe(true, "adapter 应当提供 getPtr()")
        (SkikoDirectContextAccess(rendererClass).isSupported).shouldBe(
            true,
            "MetalRenderer 应当能取到 DirectContext（SkiaMetalInterop 靠它建 Skia surface）",
        )
    }

    test("legacy skiko metal redrawer names are still recognized").config(
        enabled = runCatching {
            Class.forName("org.jetbrains.skiko.redrawer.MetalRedrawer", false, loader)
        }.isSuccess,
    ) {
        val legacyClass = Class.forName("org.jetbrains.skiko.redrawer.MetalRedrawer", false, loader)
        (isSkikoMetalRedrawer(legacyClass)).shouldBe(true)
    }

    test("keeps the redrawer getter other platform interops link against") {
        // mediamp 0.5.3 的 SkiaDirectXInterop / SkiaOpenGLInterop / SkiaWindowsOpenGLInterop
        // 都引用 SkiaLayerRedrawer.getRedrawer()。垫片少了它，release 包的 ProGuard 会报
        // unresolved reference，packageReleaseDmg 直接失败（macOS 上这几个类根本不会加载）。
        (SkiaLayerRedrawer::class.java.getMethod("getRedrawer")).shouldNotBeNull()
    }

    test("software renderer falls back to readback").config(
        enabled = runCatching {
            Class.forName("org.jetbrains.skiko.renderer.SoftwareRenderer", false, loader)
        }.isSuccess || runCatching {
            Class.forName("org.jetbrains.skiko.redrawer.SoftwareRedrawer", false, loader)
        }.isSuccess,
    ) {
        val softwareClass = runCatching {
            Class.forName("org.jetbrains.skiko.renderer.SoftwareRenderer", false, loader)
        }.getOrNull() ?: Class.forName("org.jetbrains.skiko.redrawer.SoftwareRedrawer", false, loader)
        (isSkikoMetalRedrawer(softwareClass)) shouldBe (false)
    }
})
