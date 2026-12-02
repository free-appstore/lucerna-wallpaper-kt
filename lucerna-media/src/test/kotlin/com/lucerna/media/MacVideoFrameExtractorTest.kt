package com.lucerna.media

import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * 保住 AVFoundation 抽帧链路：CMTime 必须保持 4 个字段、24 字节。
 *
 * 之前有人把 `epoch` 当「没人用的字段」删掉，但 `@Structure.FieldOrder` 里还留着它，
 * JNA 在构造 Structure 时会直接抛错：AVFoundation 抽帧永远返回 null，视频卡片只剩
 * 黑色占位图（这次就是这么踩的，删字段时务必一起看结构体布局）。
 */
class MacVideoFrameExtractorTest {

    @Test
    fun `av foundation CMTime keeps the native four field layout`() {
        assumeTrue(
            "AVFoundation 只在 macOS 上加载",
            System.getProperty("os.name").orEmpty().startsWith("Mac"),
        )
        // AvObjects 是私有实现细节，用反射调 time()：FieldOrder 和字段对不上时，
        // JNA 会在构造 Structure 的那一行抛异常，这里就会失败。
        val avObjects = Class.forName("com.lucerna.media.AvObjects")
        val instance = avObjects.getDeclaredField("INSTANCE").apply { isAccessible = true }.get(null)
        val time = avObjects.getDeclaredMethod("time", java.lang.Long.TYPE)
            .apply { isAccessible = true }
            .invoke(instance, 1000L)
        val size = time.javaClass.getMethod("size").invoke(time) as Int
        assertEquals(
            "CMTime = value(8) + timescale(4) + flags(4) + epoch(8)",
            24,
            size,
        )
    }
}
