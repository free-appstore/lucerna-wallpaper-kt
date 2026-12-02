package com.lucerna.media

import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.Structure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.awt.image.BufferedImage
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * 用 AVFoundation 的 `AVAssetImageGenerator` 抽帧。
 *
 * MediaMP 的 FramePreview 走 mpv 的关键帧 seek（`absolute+keyframes`），同一个 GOP
 * 内的所有位置都会落到同一张关键帧上：关键帧间隔通常 1–2 秒，拖动进度条时看起来
 * 就像一秒只有一帧。AVAssetImageGenerator 可以把时间容差设成 0，精确定位到任意
 * 时刻（本地文件实测 ~8ms/帧），因此 macOS 上支持 AVFoundation 的容器优先走这里。
 *
 * 只支持 AVFoundation 能解的容器（mp4 / mov / m4v）；MKV / WebM 仍交给 MediaMP。
 */
internal class MacVideoFrameExtractor(
    private val path: String,
    /** 输出帧的最长边（像素）；宽高按原比例缩进这个方框。 */
    private val maxSide: Int = DEFAULT_MAX_SIDE,
) : AutoCloseable {

    private val mutex = Mutex()

    @Volatile
    private var closed = false

    private var session: Session? = null

    suspend fun frameAt(positionMillis: Long): BufferedImage? = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (closed) return@withLock null
            val active = session ?: createSession() ?: return@withLock null
            runCatching { active.grab(positionMillis) }.getOrNull()
        }
    }

    private fun createSession(): Session? = runCatching {
        AvObjects.autorelease {
            val nsString = AvObjects.send(AvObjects.cls("NSString"), "stringWithUTF8String:", path)
            val url = AvObjects.send(AvObjects.cls("NSURL"), "fileURLWithPath:", nsString)
            val asset = AvObjects.send(AvObjects.cls("AVURLAsset"), "URLAssetWithURL:options:", url, null)
            if (AvObjects.isNull(asset)) return@autorelease null
            // 类方法返回 autorelease 对象，池子弹出后就没了，自己持有一份
            AvObjects.sendVoid(asset, "retain")

            val generator = AvObjects.send(
                AvObjects.send(AvObjects.cls("AVAssetImageGenerator"), "alloc"),
                "initWithAsset:",
                asset,
            )
            if (AvObjects.isNull(generator)) {
                AvObjects.sendVoid(asset, "release")
                return@autorelease null
            }
            // 旋转过的视频按显示方向出图
            AvObjects.sendVoid(generator, "setAppliesPreferredTrackTransform:", 1L)
            AvObjects.sendVoid(generator, "setMaximumSize:", AvObjects.CGSize().apply {
                width = maxSide.toDouble()
                height = maxSide.toDouble()
            })
            // 时间容差为 0：不接受关键帧近似，必须精确到请求的时刻
            val zero = AvObjects.time(0L)
            AvObjects.sendVoid(generator, "setRequestedTimeToleranceBefore:", zero)
            AvObjects.sendVoid(generator, "setRequestedTimeToleranceAfter:", zero)
            Session(asset, generator).also { session = it }
        }
    }.getOrNull()

    override fun close() {
        if (closed) return
        // 等正在进行的取帧结束再释放原生对象（generator 不是线程安全的）
        runBlocking {
            mutex.withLock {
                if (closed) return@withLock
                closed = true
                session?.let { active ->
                    runCatching {
                        AvObjects.autorelease {
                            AvObjects.sendVoid(active.generator, "release")
                            AvObjects.sendVoid(active.asset, "release")
                        }
                    }
                }
                session = null
            }
        }
    }

    private class Session(
        val asset: Pointer,
        val generator: Pointer,
    ) {
        fun grab(positionMillis: Long): BufferedImage? = AvObjects.autorelease {
            val image = AvObjects.send(
                generator,
                "copyCGImageAtTime:actualTime:error:",
                AvObjects.time(positionMillis.coerceAtLeast(0L)),
                null,
                null,
            )
            if (AvObjects.isNull(image)) return@autorelease null
            try {
                AvObjects.readImage(image)
            } finally {
                AvObjects.releaseImage(image)
            }
        }
    }

    companion object {
        private const val DEFAULT_MAX_SIDE = 320

        /** AVFoundation 和 MediaMP 的关键帧预览都不适合 MKV / WebM，只接管它能解的容器。 */
        fun supports(path: String): Boolean {
            if (!System.getProperty("os.name").orEmpty().startsWith("Mac")) return false
            return File(path).extension.lowercase() in setOf("mp4", "mov", "m4v")
        }
    }
}

/** AVFoundation / CoreGraphics 的 JNA 绑定。只在 macOS 上创建。 */
private object AvObjects {
    private val libObjc = NativeLibrary.getInstance("/usr/lib/libobjc.A.dylib")
    private val msgSend = libObjc.getFunction("objc_msgSend")
    private val getClassFn = libObjc.getFunction("objc_getClass")
    private val selFn = libObjc.getFunction("sel_registerName")
    private val poolPush = libObjc.getFunction("objc_autoreleasePoolPush")
    private val poolPop = libObjc.getFunction("objc_autoreleasePoolPop")

    init {
        // 先加载框架，AVURLAsset / AVAssetImageGenerator 类才会注册
        NativeLibrary.getInstance("/System/Library/Frameworks/AVFoundation.framework/AVFoundation")
    }

    private val coreGraphics by lazy {
        NativeLibrary.getInstance("/System/Library/Frameworks/CoreGraphics.framework/CoreGraphics")
    }

    private val cgImageGetWidth by lazy { coreGraphics.getFunction("CGImageGetWidth") }
    private val cgImageGetHeight by lazy { coreGraphics.getFunction("CGImageGetHeight") }
    private val cgImageRelease by lazy { coreGraphics.getFunction("CGImageRelease") }
    private val cgColorSpaceCreateDeviceRgb by lazy { coreGraphics.getFunction("CGColorSpaceCreateDeviceRGB") }
    private val cgColorSpaceRelease by lazy { coreGraphics.getFunction("CGColorSpaceRelease") }
    private val cgBitmapContextCreate by lazy { coreGraphics.getFunction("CGBitmapContextCreate") }
    private val cgBitmapContextGetData by lazy { coreGraphics.getFunction("CGBitmapContextGetData") }
    private val cgContextDrawImage by lazy { coreGraphics.getFunction("CGContextDrawImage") }
    private val cgContextRelease by lazy { coreGraphics.getFunction("CGContextRelease") }

    /**
     * 类与 selector 的指针在进程内不会变，缓存下来省掉每次发送消息的字符串转换；
     * 类只在查到时缓存，避免框架还没加载时把空指针记下来。
     */
    private val classPointers = ConcurrentHashMap<String, Pointer>()
    private val selectorPointers = ConcurrentHashMap<String, Pointer>()

    fun cls(name: String): Pointer {
        classPointers[name]?.let { return it }
        val pointer = getClassFn.invokePointer(arrayOf(name))
        if (pointer != null && Pointer.nativeValue(pointer) != 0L) classPointers[name] = pointer
        return pointer
    }

    fun sel(name: String): Pointer {
        selectorPointers[name]?.let { return it }
        val pointer = selFn.invokePointer(arrayOf(name))
        if (pointer != null && Pointer.nativeValue(pointer) != 0L) selectorPointers[name] = pointer
        return pointer
    }

    fun isNull(pointer: Pointer?): Boolean = pointer == null || Pointer.nativeValue(pointer) == 0L

    /** kCMTimeFlags_Valid = 1；毫秒精度足够进度条预览。 */
    fun time(millis: Long): CMTime = CMTime().apply {
        value = millis
        timescale = 1000
        flags = 1
    }

    fun send(receiver: Pointer, selector: String, vararg args: Any?): Pointer {
        val all = arrayOfNulls<Any?>(2 + args.size)
        all[0] = receiver
        all[1] = sel(selector)
        args.forEachIndexed { index, arg -> all[index + 2] = arg }
        return msgSend.invokePointer(all)
    }

    fun sendVoid(receiver: Pointer, selector: String, vararg args: Any?) {
        val all = arrayOfNulls<Any?>(2 + args.size)
        all[0] = receiver
        all[1] = sel(selector)
        args.forEachIndexed { index, arg -> all[index + 2] = arg }
        msgSend.invokeVoid(all)
    }

    /** JVM 线程没有 Cocoa 的 autorelease 池，临时创建出来的对象会一直挂着。 */
    inline fun <T> autorelease(block: () -> T): T {
        val token = poolPush.invokePointer(emptyArray())
        return try {
            block()
        } finally {
            poolPop.invokeVoid(arrayOf(token))
        }
    }

    fun releaseImage(image: Pointer) {
        cgImageRelease.invokeVoid(arrayOf(image))
    }

    fun readImage(image: Pointer): BufferedImage? {
        val width = cgImageGetWidth.invokeLong(arrayOf(image)).toInt()
        val height = cgImageGetHeight.invokeLong(arrayOf(image)).toInt()
        if (width <= 0 || height <= 0) return null
        val colorSpace = cgColorSpaceCreateDeviceRgb.invokePointer(null)
        // kCGBitmapByteOrder32Big | kCGImageAlphaPremultipliedLast → 内存里按 R,G,B,A 排列
        val context = cgBitmapContextCreate.invokePointer(
            arrayOf(null, width.toLong(), height.toLong(), 8L, (width * 4).toLong(), colorSpace, 0x4001L),
        )
        if (isNull(context)) {
            cgColorSpaceRelease.invokeVoid(arrayOf(colorSpace))
            return null
        }
        try {
            val rect = CGRect().apply {
                x = 0.0
                y = 0.0
                this.width = width.toDouble()
                this.height = height.toDouble()
            }
            cgContextDrawImage.invokeVoid(arrayOf(context, rect, image))
            val data = cgBitmapContextGetData.invokePointer(arrayOf(context))
            if (isNull(data)) return null
            val bytes = data.getByteArray(0, width * height * 4)
            val pixels = IntArray(width * height)
            for (i in pixels.indices) {
                val r = bytes[i * 4].toInt() and 0xFF
                val g = bytes[i * 4 + 1].toInt() and 0xFF
                val b = bytes[i * 4 + 2].toInt() and 0xFF
                pixels[i] = (r shl 16) or (g shl 8) or b
            }
            return BufferedImage(width, height, BufferedImage.TYPE_INT_RGB).apply {
                setRGB(0, 0, width, height, pixels, 0, width)
            }
        } finally {
            cgContextRelease.invokeVoid(arrayOf(context))
            cgColorSpaceRelease.invokeVoid(arrayOf(colorSpace))
        }
    }

    @Structure.FieldOrder("value", "timescale", "flags", "epoch")
    class CMTime : Structure(), Structure.ByValue {
        @JvmField
        var value: Long = 0

        @JvmField
        var timescale: Int = 0

        @JvmField
        var flags: Int = 0

        @JvmField
        var epoch: Long = 0
    }

    @Structure.FieldOrder("width", "height")
    class CGSize : Structure(), Structure.ByValue {
        @JvmField
        var width: Double = 0.0

        @JvmField
        var height: Double = 0.0
    }

    @Structure.FieldOrder("x", "y", "width", "height")
    class CGRect : Structure(), Structure.ByValue {
        @JvmField
        var x: Double = 0.0

        @JvmField
        var y: Double = 0.0

        @JvmField
        var width: Double = 0.0

        @JvmField
        var height: Double = 0.0
    }
}
