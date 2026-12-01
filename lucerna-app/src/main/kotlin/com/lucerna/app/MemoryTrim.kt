package com.lucerna.app

import coil3.PlatformContext
import coil3.SingletonImageLoader
import com.lucerna.media.VideoFrames

/**
 * 空闲时的内存回收。
 *
 * 常驻菜单栏的 App 会反复打开面板看图，解码后的图片一直挂在 Coil 的强引用缓存里，
 * 光靠 GC 收不掉。面板 / 预览都关着的时候定期调用这里，设置页的「清理内存」也会主动调用：
 * 1. 清掉 Coil 图片内存缓存和预览列表的首帧缓存（磁盘缓存保留，重新解码很快）；
 * 2. 堆占用仍然偏高时请求一次 GC（配合 jvmArgs 里的 `-XX:+ExplicitGCInvokesConcurrent`
 *    与 G1 的周期回收，把空闲堆还给操作系统）。
 */
internal object MemoryTrim {

    /** 只有堆占用超过这个值才主动请求 GC，平时交给 G1 自己的周期回收。 */
    private const val GC_THRESHOLD_BYTES = 128L * 1024 * 1024

    fun trim(forceGc: Boolean = false) {
        // 1) 清图片缓存：这些对象被 Coil 强引用，不主动清掉 GC 不会回收
        runCatching { SingletonImageLoader.get(PlatformContext.INSTANCE).memoryCache?.clear() }
        // 2) 预览窗口左侧列表的首帧缓存
        VideoFrames.clearCache()
        if (forceGc) {
            // 用户主动点「清理内存」时不等阈值，直接请求一次并发 GC（见 jvmArgs 的
            // ExplicitGCInvokesConcurrent），尽量把释放掉的内存立刻还给系统
            System.gc()
            return
        }
        // 3) 堆占用还高时请求一次并发 GC，尽快把内存还给系统
        val runtime = Runtime.getRuntime()
        val used = runtime.totalMemory() - runtime.freeMemory()
        if (used > GC_THRESHOLD_BYTES) {
            System.gc()
        }
    }
}
