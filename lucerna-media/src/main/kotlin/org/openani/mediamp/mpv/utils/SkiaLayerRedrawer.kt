/*
 * 兼容垫片：本文件在 JVM 上覆盖 MediaMP 0.5.3 自带的同名类
 * org.openani.mediamp.mpv.utils.SkiaLayerRedrawer（源码在 mediamp-mpv 的 desktopMain）。
 *
 * 为什么需要它：
 * MediaMP 0.5.3 只支持到 Compose Multiplatform 1.12.x。CMP 1.13 / skiko 0.156 把
 * SkiaLayer 的 Redrawer 重构成了 FrameDriver + Renderer，内部 getter 从
 * `getRedrawer$skiko` 变成 `getFrameDriver$org_jetbrains_skiko_skiko`。原实现在静态
 * 初始化里直接 `getMethod("getRedrawer$skiko")`，于是进程一预览视频就抛
 * NoSuchMethodException / ExceptionInInitializerError 整崩。
 * 上游 mediamp main 已修（PR #100，#103），但还没有发布到 0.6.0。
 *
 * 这里按上游修法重写：两条路径都支持，取不到时返回 null（视频黑屏）而不是崩溃。
 *
 * 什么时候可以删掉：把 mediamp 升到 0.6.0+（自带 CMP 1.13 适配）之后，连同
 * SkiaMetalInterop.kt 一起删除本目录即可。升级 mediamp 后务必先看这两个类是否还在。
 *
 * 范围：只垫了 macOS 走的 Metal 那条路。MediaMP 里 Windows 的 SkiaDirectXInterop、
 * Linux/Windows 的 SkiaOpenGLInterop / SkiaWindowsOpenGLInterop 还是旧实现（同样反射
 * skiko 0.156 里已经不存在的名字），本项目只在 macOS 上发布，所以没有一并处理；
 * 以后要支持那两个平台，需要照着这里的做法补同样的垫片。
 *
 * 但 [redrawer] 这个 getter 必须留着：上面那几个「不归我们管」的旧 interop 类是按
 * mediamp 0.5.3 的原 API 编译的，全都引用 `SkiaLayerRedrawer.getRedrawer()`。少了它
 * release 包的 ProGuard 会在初始化阶段报 unresolved reference，直接让打包失败。
 *
 * 注意：这是「同名类覆盖」，依赖 classpath 顺序（本项目模块输出排在依赖 jar 之前）。
 * lucerna-media 的 SkiaCompatShimTest 会在测试里校验当前加载的确实是这份垫片。
 */
package org.openani.mediamp.mpv.utils

import com.lucerna.media.mediampcompat.SkikoRendererAccess
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.skiko.SkiaLayer
import java.util.WeakHashMap

/**
 * A Skia layer and reflective access to its live renderer. Only the reflection metadata
 * is cached: Skiko can replace the renderer after a fallback or display change.
 */
internal class SkiaLayerRedrawer(val layer: SkiaLayer) {
    /** Skiko 当前的渲染器（`MetalRenderer` 等），还没初始化时为 null。 */
    val redrawerOrNull: Any?
        get() = rendererAccess.currentRenderer(layer)

    /**
     * 兼容 mediamp 0.5.3 里按 `SkiaLayerRedrawer.getRedrawer()` 编译的类
     * （SkiaDirectXInterop / SkiaOpenGLInterop / SkiaWindowsOpenGLInterop）。
     * 它们只在 Windows / Linux 上加载，但 ProGuard 初始化时会校验引用，
     * 少了这个 getter 会让 `proguardReleaseJars` 直接失败。
     */
    val redrawer: Any
        get() = redrawerOrNull ?: error(
            "SkiaLayer has no redrawer yet. Attach the player after the Compose window is visible.",
        )

    /**
     * 渲染器变化计数：skiko 每次换渲染器（启动回退、屏幕变化）自增，
     * MpvMediampPlayerSurface 收集它来重建 surface。同样是 mediamp 0.5.3 的 API，
     * 不实现会让 release 包的 ProGuard 报 unresolved reference。
     */
    val rendererChanges: StateFlow<Long>
        get() = synchronized(rendererChangeCounters) {
            rendererChangeCounters.getOrPut(layer) {
                MutableStateFlow(0L).also { counter ->
                    layer.onStateChanged(SkiaLayer.PropertyKind.Renderer) {
                        counter.value += 1
                    }
                }
            }
        }

    companion object {
        private val rendererAccess = SkikoRendererAccess(SkiaLayer::class.java)

        // 与 mediamp 原实现一致：按 layer 缓存，layer 被回收后条目自动释放。
        private val rendererChangeCounters = WeakHashMap<SkiaLayer, MutableStateFlow<Long>>()
    }
}
