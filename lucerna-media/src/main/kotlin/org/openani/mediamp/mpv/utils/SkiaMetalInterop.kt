/*
 * 兼容垫片：本文件在 JVM 上覆盖 MediaMP 0.5.3 自带的 SkiaMetalInterop / SkiaMetalInteropKt
 * （源码在 mediamp-mpv 的 desktopMain/utils/SkiaMetalInterop.kt）。原因详见
 * SkiaLayerRedrawer.kt 顶部的说明；mediamp 升到 0.6.0+ 后可整目录删除。
 *
 * 与原实现的差别：
 * - 认得 skiko 0.156 的新渲染器类名（`org.jetbrains.skiko.renderer.MetalRenderer`、
 *   `org.jetbrains.skiko.swing.MetalSwingRenderer`），原实现只认 `redrawer.MetalRedrawer`；
 * - DirectContext 的取法走 SkikoDirectContextAccess，新旧 Skiko 都适用；
 * - 反射失败时返回 0 / null（MediaMP 会自动退回 CPU 回读，视频照样能放），
 *   而不是在 Compose 绘制里抛异常把整个窗口的画都打断。
 *
 * 文件头的 @Suppress 是访问 MediaMP 的 internal 接口 SkiaRenderDeviceInterop 的唯一办法。
 * 编译器会提示它的行为「不保证」，但真不支持了会在编译期报错（而不是运行时才炸），
 * 那时删掉整目录或换成 Java 实现即可。
 */
@file:Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")

package org.openani.mediamp.mpv.utils

import com.lucerna.media.mediampcompat.SkikoDirectContextAccess
import com.lucerna.media.mediampcompat.skikoFieldOrNull
import org.jetbrains.skia.DirectContext
import java.lang.reflect.Field
import java.lang.reflect.Method

/**
 * Reflective access to the MTLDevice and Skia DirectContext that Skiko uses to render
 * this window. The MTLTexture handed to Skia must be created on the same MTLDevice,
 * and the Skia surface must be created against the *current* DirectContext.
 *
 * Nothing is cached across calls: Skiko can replace the renderer (and its DirectContext)
 * at runtime after a fallback or a display change.
 */
internal class SkiaMetalInterop(private val layerRedrawer: SkiaLayerRedrawer) : SkiaRenderDeviceInterop {

    private class RendererAccess(rendererClass: Class<*>) {
        val adapterField: Field? = rendererClass.skikoFieldOrNull("adapter")
        val adapterPtrMethod: Method? = adapterField?.type?.let {
            runCatching { it.getMethod("getPtr") }.getOrNull()
        }
        val directContext = SkikoDirectContextAccess(rendererClass)
    }

    @Volatile
    private var cachedAccess: RendererAccess? = null

    @Volatile
    private var cachedAccessClass: Class<*>? = null

    private fun accessFor(renderer: Any): RendererAccess {
        val clazz = renderer.javaClass
        cachedAccess?.let { if (cachedAccessClass == clazz) return it }
        return RendererAccess(clazz).also {
            cachedAccess = it
            cachedAccessClass = clazz
        }
    }

    /** The MTLDevice pointer Skia renders with, or 0 when Skiko is not rendering with Metal. */
    override val renderDevicePtr: Long
        get() {
            val renderer = layerRedrawer.redrawerOrNull ?: return 0L
            if (!isSkikoMetalRedrawer(renderer.javaClass)) return 0L
            val access = accessFor(renderer)
            val field = access.adapterField ?: return 0L
            val method = access.adapterPtrMethod ?: return 0L
            // 读不到设备就当没有：MediaMP 会退回 CPU 回读，不会让绘制崩掉。
            return runCatching { method.invoke(field.get(renderer)) as Long }.getOrDefault(0L)
        }

    /**
     * Skia's *current* GrDirectContext; null until the first frame has been rendered, and
     * while Skiko is not rendering with Metal.
     */
    override val directContext: DirectContext?
        get() {
            val renderer = layerRedrawer.redrawerOrNull ?: return null
            if (!isSkikoMetalRedrawer(renderer.javaClass)) return null
            return accessFor(renderer).directContext.get(renderer)
        }
}

/** Whether [redrawerClass] is one of Skiko's Metal renderers, whose MTLDevice the ring can share. */
internal fun isSkikoMetalRedrawer(redrawerClass: Class<*>): Boolean = when (redrawerClass.name) {
    // skiko < 0.156
    "org.jetbrains.skiko.redrawer.MetalRedrawer",
    "org.jetbrains.skiko.swing.MetalSwingRedrawer",
        // skiko >= 0.156（Compose Multiplatform 1.13 起）
    "org.jetbrains.skiko.renderer.MetalRenderer",
    "org.jetbrains.skiko.swing.MetalSwingRenderer",
        -> true

    else -> false
}
