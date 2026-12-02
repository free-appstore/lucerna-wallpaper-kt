package com.lucerna.media.mediampcompat

import org.jetbrains.skia.DirectContext
import java.lang.reflect.Field
import java.lang.reflect.Method

/**
 * Skiko 内部渲染器的反射访问。
 *
 * 只服务于 [org.openani.mediamp.mpv.utils.SkiaLayerRedrawer] 的兼容垫片：skiko 0.156
 * （Compose Multiplatform 1.13 起）把 `SkiaLayer` 的 `Redrawer` 换成了 `FrameDriver`，
 * 渲染器类也从 `org.jetbrains.skiko.redrawer.MetalRedrawer` 变成
 * `org.jetbrains.skiko.renderer.MetalRenderer`，取法和字段都变了。
 *
 * 两条路径都支持，方便以后把 Compose 退回 1.12.x 时不用改这里：
 * - 旧版（skiko < 0.156）：`SkiaLayer.getRedrawer$skiko()` 直接给出渲染器；
 * - 新版（skiko >= 0.156）：`SkiaLayer.getFrameDriver$<module>()` 给出 `FrameDriver`，
 *   再由它的 `getRenderer()` 拿到真正的渲染器。
 *
 * 反射元数据只缓存 Method / Field，不缓存渲染器实例：skiko 在启动回退、失败回退和
 * 屏幕变化时都会换渲染器。
 */
internal class SkikoRendererAccess(layerClass: Class<*>) {

    private val legacyGetter: Method? = layerClass.methods.firstOrNull {
        it.name == LEGACY_GETTER && it.parameterCount == 0
    }

    /**
     * skiko 0.156 把模块名改成 `org_jetbrains_skiko_skiko` 后，内部 getter 的 JVM 名字
     * 变成了 `getFrameDriver$org_jetbrains_skiko_skiko`，以后还可能再变，所以按前缀找。
     */
    private val frameDriverGetter: Method? = if (legacyGetter != null) {
        null
    } else {
        layerClass.methods.firstOrNull {
            it.name.startsWith(FRAME_DRIVER_GETTER_PREFIX) && it.parameterCount == 0
        }
    }

    /** 两种取法都不存在时说明 skiko 又改了内部 API：返回 null，让视频黑屏而不是崩溃。 */
    fun currentRenderer(layer: Any): Any? {
        if (legacyGetter == null && frameDriverGetter == null) {
            logOnce("SkiaLayer has neither $LEGACY_GETTER nor $FRAME_DRIVER_GETTER_PREFIX*", null)
            return null
        }
        legacyGetter?.let { getter ->
            return runCatching { getter.invoke(layer) }
                .onFailure { logOnce("cannot read SkiaLayer.$LEGACY_GETTER", it) }
                .getOrNull()
        }
        val driver = runCatching { frameDriverGetter?.invoke(layer) }
            .onFailure { logOnce("cannot read SkiaLayer frame driver", it) }
            .getOrNull() ?: return null
        return runCatching { rendererGetter(driver.javaClass).invoke(driver) }
            .onFailure { logOnce("cannot read FrameDriver renderer", it) }
            .getOrNull()
    }

    @Volatile
    private var rendererGetter: Method? = null

    @Volatile
    private var rendererGetterOwner: Class<*>? = null

    private fun rendererGetter(driverClass: Class<*>): Method {
        if (rendererGetterOwner == driverClass) rendererGetter?.let { return it }
        val getter = driverClass.getDeclaredMethod("getRenderer").apply { isAccessible = true }
        rendererGetter = getter
        rendererGetterOwner = driverClass
        return getter
    }

    private fun logOnce(message: String, error: Throwable?) {
        if (warned) return
        warned = true
        System.err.println("[lucerna] $message" + (error?.message?.let { ": $it" } ?: ""))
    }

    @Volatile
    private var warned = false

    private companion object {
        const val LEGACY_GETTER = $$"getRedrawer$skiko"
        const val FRAME_DRIVER_GETTER_PREFIX = "getFrameDriver$"
    }
}

/** 沿父类查找字段：skiko 把字段放在 `SwingRendererBase` 之类基类上时也能找到。 */
internal fun Class<*>.skikoFieldOrNull(name: String): Field? {
    var clazz: Class<*>? = this
    while (clazz != null) {
        try {
            return clazz.getDeclaredField(name).apply { isAccessible = true }
        } catch (_: NoSuchFieldException) {
            clazz = clazz.superclass
        }
    }
    return null
}

/**
 * 取渲染器当前使用的 Skia `DirectContext`。
 *
 * - 旧版：渲染器有 `contextHandler` 字段，`DirectContext` 在它里面（Metal / OpenGL 各不相同）；
 * - 新版（skiko >= 0.156）：渲染器自己持有 `context`（Metal 系列）或 `glContext`。
 */
internal class SkikoDirectContextAccess(rendererClass: Class<*>) {

    private val handlerField: Field? = rendererClass.skikoFieldOrNull("contextHandler")

    private val contextField: Field? = if (handlerField != null) {
        handlerField.type.skikoFieldOrNull("context")
    } else {
        sequenceOf("glContext", "context")
            .mapNotNull { rendererClass.skikoFieldOrNull(it) }
            .firstOrNull { DirectContext::class.java.isAssignableFrom(it.type) }
    }

    /** 不是已知的 Skiko 渲染器结构：调用方应当退回 CPU 回读，而不是让绘制抛异常。 */
    val isSupported: Boolean
        get() = contextField != null && DirectContext::class.java.isAssignableFrom(contextField.type)

    fun get(renderer: Any): DirectContext? {
        val field = contextField ?: return null
        val owner = if (handlerField != null) handlerField.get(renderer) ?: return null else renderer
        return runCatching { field.get(owner) as DirectContext? }.getOrNull()
    }
}
