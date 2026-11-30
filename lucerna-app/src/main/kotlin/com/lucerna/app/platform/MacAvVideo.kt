package com.lucerna.app.platform

import com.sun.jna.Memory
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.Structure
import java.awt.Window
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * 桌面视频壁纸的原生播放器。
 *
 * 用 AVFoundation 的 AVPlayerLooper + AVQueuePlayer 播放，一块屏幕一个 AVPlayerLayer，
 * 但三块屏共享**同一个 AVPlayer**：视频只硬件解码一次，三块屏显示同一帧。
 * MediaMP 每个屏幕一个播放器时会解码三次、渲染三次，这是多屏 GPU 占用高的主因。
 *
 * 3 倍速不能直接交给 `AVPlayer.rate`：Apple 的 QA1772 说明 rate > 2 时会降级成
 * 「只解码并显示 I 帧」，看起来就是一卡一卡。这里把视频时间轴压缩成 1/3
 * （AVMutableComposition + scaleTimeRange）后用 1.0 倍速播放，AVFoundation
 * 就会按正常路径逐帧解码。
 */
internal object MacAvVideo {

    private val libObjc by lazy { NativeLibrary.getInstance("/usr/lib/libobjc.A.dylib") }
    private val avFoundation by lazy {
        NativeLibrary.getInstance("/System/Library/Frameworks/AVFoundation.framework/AVFoundation")
    }

    private val msgSend by lazy { libObjc.getFunction("objc_msgSend") }
    private val getClassFn by lazy { libObjc.getFunction("objc_getClass") }
    private val selFn by lazy { libObjc.getFunction("sel_registerName") }
    private val poolPush by lazy { libObjc.getFunction("objc_autoreleasePoolPush") }
    private val poolPop by lazy { libObjc.getFunction("objc_autoreleasePoolPop") }

    /** AVPlayer 逐帧播放的上限；超过它就会降级成只显示 I 帧。 */
    private const val MAX_SMOOTH_RATE = 2f

    /**
     * 类与 selector 的指针在进程内不会变，缓存下来省掉每次发送消息的字符串转换；
     * 类只在查到时缓存，避免框架还没加载时把空指针记下来。
     */
    private val classPointers = ConcurrentHashMap<String, Pointer>()
    private val selectorPointers = ConcurrentHashMap<String, Pointer>()

    private fun cls(name: String): Pointer {
        classPointers[name]?.let { return it }
        val pointer = getClassFn.invokePointer(arrayOf(name))
        if (pointer != null && Pointer.nativeValue(pointer) != 0L) classPointers[name] = pointer
        return pointer
    }

    private fun sel(name: String): Pointer {
        selectorPointers[name]?.let { return it }
        val pointer = selFn.invokePointer(arrayOf(name))
        if (pointer != null && Pointer.nativeValue(pointer) != 0L) selectorPointers[name] = pointer
        return pointer
    }

    private fun send(receiver: Pointer, selector: String, vararg args: Any?): Pointer {
        val all = arrayOfNulls<Any?>(2 + args.size)
        all[0] = receiver
        all[1] = sel(selector)
        args.forEachIndexed { index, arg -> all[index + 2] = arg }
        return msgSend.invokePointer(all)
    }

    private fun sendVoid(receiver: Pointer, selector: String, vararg args: Any?) {
        val all = arrayOfNulls<Any?>(2 + args.size)
        all[0] = receiver
        all[1] = sel(selector)
        args.forEachIndexed { index, arg -> all[index + 2] = arg }
        msgSend.invokeVoid(all)
    }

    private fun nsString(value: String): Pointer = send(cls("NSString"), "stringWithUTF8String:", value)

    private fun nsUrl(path: String): Pointer =
        send(cls("NSURL"), "fileURLWithPath:", nsString(path))

    private inline fun <T> autorelease(block: () -> T): T {
        val token = poolPush.invokePointer(emptyArray())
        return try {
            block()
        } finally {
            poolPop.invokeVoid(arrayOf(token))
        }
    }

    private fun release(pointer: Pointer) {
        if (Pointer.nativeValue(pointer) != 0L) sendVoid(pointer, "release")
    }

    private fun zero(pointer: Pointer?): Boolean = pointer == null || Pointer.nativeValue(pointer) == 0L

    /** AVFoundation 能吃下的常见本地容器；MKV/WebM 走静态封面兜底。 */
    fun supports(path: String): Boolean {
        val ext = File(path).extension.lowercase()
        return ext == "mp4" || ext == "m4v" || ext == "mov"
    }

    /** 一个视频只创建一个播放器；所有屏幕的 layer 共用它。 */
    class Session internal constructor(
        val player: Pointer,
        val looper: Pointer,
        val path: String,
        /** 这个会话要的倍速；composition 失败时会退回普通播放器，值仍然保留。 */
        val requestedSpeed: Float,
        /** 1 = 原始时间轴；大于 1 表示时间轴已压缩到 1/timeScale，播放器固定用 1.0 倍速。 */
        val timeScale: Float,
    ) {
        @Volatile
        var lastRate: Float = Float.NaN

        @Volatile
        var lastVolume: Float = Float.NaN

        @Volatile
        var lastMuted: Boolean? = null
    }

    /**
     * 创建/打开视频播放器（必须在 AppKit 主线程之外调用；内部会切过去）。
     * [speed] 为 0 表示暂停，0.5..3 为倍速；大于 2 时用压缩时间轴播放。
     * [autoplay] 为 false 时创建后停在 0 秒，交给调用方 seek 到位再开始，
     * 用于切换倍速时先把新播放器准备好、避免图层先看到黑帧。
     */
    fun open(
        path: String,
        speed: Float,
        volume: Float,
        muted: Boolean,
        autoplay: Boolean = true,
    ): Session? {
        avFoundation // 先加载框架，让 AVQueuePlayer / AVPlayerLooper 类可用
        val composite = speed > MAX_SMOOTH_RATE
        val session = MacNative.onAppKitThread {
            autorelease { openItem(path, speed, volume, muted, composite, autoplay) }
        }
        if (session != null) {
            println(
                "[Lucerna] native AVPlayer ${File(path).name} speed=${speed} timeline=${session.timeScale}x" +
                        if (session.timeScale > 1f) " (composited)" else "",
            )
        }
        if (session != null || !composite) return session

        // 极少数视频无法插入 composition（受保护内容等）：退回普通播放器，
        // 3x 会按 I 帧降级，但至少不会只剩静态封面。
        println("[Lucerna] composite timeline failed, fallback to plain AVPlayer rate")
        return MacNative.onAppKitThread {
            autorelease { openItem(path, speed, volume, muted, composite = false, autoplay = autoplay) }
        }
    }

    private fun openItem(
        path: String,
        speed: Float,
        volume: Float,
        muted: Boolean,
        composite: Boolean,
        autoplay: Boolean = true,
    ): Session? {
        val item = if (composite) {
            compositeItem(path, speed)
        } else {
            send(cls("AVPlayerItem"), "playerItemWithURL:", nsUrl(path))
        }
        if (zero(item)) return null

        val emptyArray = send(cls("NSArray"), "array")
        val player = send(cls("AVQueuePlayer"), "queuePlayerWithItems:", emptyArray)
        if (zero(player)) return null
        // queuePlayerWithItems: 返回 autorelease 对象，自己持有一份
        sendVoid(player, "retain")

        val looperClass = cls("AVPlayerLooper")
        val looper = if (zero(looperClass)) {
            null
        } else {
            // 无 timeRange 的类方法内部就是 kCMTimeRangeInvalid（整段循环）
            send(looperClass, "playerLooperWithPlayer:templateItem:", player, item)
        }
        if (zero(looper)) {
            release(player)
            return null
        }
        val looperPtr = looper!!
        sendVoid(looperPtr, "retain")

        val safeVolume = volume.coerceIn(0f, 1f)
        // 压缩时间轴后声音会变成 3 倍快放变调；和 AVPlayer 自己处理 >2x 时一样直接静音。
        val safeMuted = muted || speed > MAX_SMOOTH_RATE
        sendVoid(player, "setVolume:", safeVolume)
        sendVoid(player, "setMuted:", if (safeMuted) 1.toByte() else 0.toByte())
        sendVoid(player, "setPreventsDisplaySleepDuringVideoPlayback:", 0.toByte())
        // 本地文件不需要「等缓冲」：关掉之后高倍速解码跟不上时只丢帧，
        // 不会反复进入 waiting-to-play 再恢复，看起来一卡一卡。
        sendVoid(player, "setAutomaticallyWaitsToMinimizeStalling:", 0.toByte())
        val safeRate = if (autoplay) effectiveRate(speed, composite) else 0f
        sendVoid(player, "setRate:", safeRate)
        return Session(player, looperPtr, path, speed, if (composite) speed else 1f).apply {
            lastRate = safeRate
            lastVolume = safeVolume
            lastMuted = safeMuted
        }
    }

    /**
     * 把整段视频压进 1/speed 的时间轴，返回可以直接给 AVPlayerItem 的 asset。
     *
     * 只用 `insertTimeRange` + `scaleTimeRange`，不重新编码：
     * 播放器仍然按原始帧解码，只是时间戳被压缩，所以 3 倍速是逐帧播放而不是只跳 I 帧。
     */
    private fun compositeItem(path: String, speed: Float): Pointer? {
        val asset = send(cls("AVURLAsset"), "URLAssetWithURL:options:", nsUrl(path), Pointer.NULL)
        if (zero(asset)) return null
        val duration = invokeReturn(asset, "duration")?.let(::cmTimeSeconds) ?: return null
        if (duration <= 0.01) return null

        val composition = send(cls("AVMutableComposition"), "composition")
        if (zero(composition)) return null

        val start = cmTime(0.0)
        val whole = cmTime(duration)
        val range = cmTimeRange(start, whole)
        val atStart = cmTime(0.0)
        val errorSlot = Memory(8).also { it.setPointer(0, Pointer.NULL) }
        // CMTimeRange / CMTime 用 Structure.ByValue 传：JNA 会按 arm64 的
        // 「大于 16 字节的结构体按引用传」规则处理，和 objc_msgSend 的 ABI 一致。
        sendVoid(composition, "insertTimeRange:ofAsset:atTime:error:", range, asset, atStart, errorSlot)
        // 插入失败时 composition 还是空的时间轴，不能拿来播放
        val inserted = invokeReturn(composition, "duration")?.let(::cmTimeSeconds)
        if (inserted == null || inserted <= 0.01) {
            println("[Lucerna] composition insert failed: ${errorText(errorSlot.getPointer(0))}")
            return null
        }

        val scaledDuration = cmTime(duration / speed)
        sendVoid(composition, "scaleTimeRange:toDuration:", range, scaledDuration)
        val item = send(cls("AVPlayerItem"), "playerItemWithAsset:", composition)
        return if (zero(item)) null else item
    }

    /** 把一个 AVPlayerLayer 挂到 AWT 窗口的 contentView 上；返回 layer 指针（由 view 持有）。 */
    fun attach(session: Session, window: Window): Pointer? {
        return MacNative.onAppKitThread {
            autorelease {
                val view = MacNative.contentViewPointer(window) ?: return@autorelease null
                if (zero(view)) return@autorelease null
                val layer = send(cls("AVPlayerLayer"), "playerLayerWithPlayer:", session.player)
                if (zero(layer)) return@autorelease null
                sendVoid(layer, "setVideoGravity:", nsString("AVLayerVideoGravityResizeAspectFill"))
                val scale = runCatching { window.graphicsConfiguration.defaultTransform.scaleX }.getOrDefault(1.0)
                sendVoid(layer, "setContentsScale:", scale)
                sendVoid(view, "setWantsLayer:", 1.toByte())
                sendVoid(view, "setLayer:", layer)
                layer
            }
        }
    }

    /** 换播放器（3 倍速切换时间轴）时，让已有的 AVPlayerLayer 指向新播放器。 */
    fun setPlayer(layer: Pointer, player: Pointer) {
        MacNative.onAppKitThread {
            autorelease {
                sendVoid(layer, "setPlayer:", player)
            }
        }
    }

    /** 只改共享播放器的参数，所有屏幕同时生效。 */
    fun update(session: Session, rate: Float, volume: Float, muted: Boolean) {
        val composite = session.timeScale > 1f
        val safeRate = effectiveRate(rate, composite)
        val safeVolume = volume.coerceIn(0f, 1f)
        val safeMuted = muted || rate > MAX_SMOOTH_RATE
        // 每次都读一次实际 rate：调度中心 / 全屏遮挡期间系统可能把播放器停掉，
        // 不能只比较缓存值，否则会一直停在旧状态。
        MacNative.onAppKitThread {
            autorelease {
                val actualRate = msgSend.invokeFloat(arrayOf(session.player, sel("rate")))
                if (abs(actualRate - safeRate) > 0.01f) {
                    sendVoid(session.player, "setRate:", safeRate)
                }
                if (session.lastVolume != safeVolume) sendVoid(session.player, "setVolume:", safeVolume)
                if (session.lastMuted != safeMuted) {
                    sendVoid(session.player, "setMuted:", if (safeMuted) 1.toByte() else 0.toByte())
                }
                Unit
            }
        }
        session.lastRate = safeRate
        session.lastVolume = safeVolume
        session.lastMuted = safeMuted
    }

    /** 从 ≤2x 切到 3x（或反向）时必须重建播放器：时间轴要重新压缩。 */
    fun needsRecreate(session: Session, speed: Float): Boolean =
        abs(session.requestedSpeed - speed) > 0.01f &&
                (speed > MAX_SMOOTH_RATE) != (session.timeScale > 1f)

    /**
     * 重建播放器并停在原来的位置。
     *
     * 旧的和新的播放器时间轴比例可能不同（1x ↔ 1/3x），位置要换算回原视频时间再 seek。
     * 新播放器以暂停状态创建，并在目标位置真正解出帧之后才返回：调用方这时再把
     * AVPlayerLayer 指过去，桌面上直接是新位置的一帧，不会先黑一下或跳到 0 秒。
     */
    fun rebuild(session: Session, speed: Float, volume: Float, muted: Boolean): Session? {
        val position = currentSeconds(session)
        val fresh = open(session.path, speed, volume, muted, autoplay = false) ?: return null
        val target = if (position != null && position > 0.02) {
            position * session.timeScale / fresh.timeScale
        } else {
            0.0
        }
        seekExact(fresh, target)
        awaitFrame(fresh, target)
        return fresh
    }

    /**
     * 等新播放器把 [targetSeconds] 处的帧准备好。
     *
     * 只等 seek 落到目标时间、item 进入 ready：本地文件通常几十毫秒内完成；
     * 超时也返回，宁可让调用方照常切换，也不能让倍速一直卡在旧时间轴上。
     */
    private fun awaitFrame(session: Session, targetSeconds: Double, timeoutMillis: Long = 1500) {
        val deadline = System.currentTimeMillis() + timeoutMillis
        while (System.currentTimeMillis() < deadline) {
            val ready = MacNative.onAppKitThread {
                autorelease {
                    val item = send(session.player, "currentItem")
                    if (zero(item)) return@autorelease false
                    val status = msgSend.invokeLong(arrayOf(item, sel("status")))
                    val time = invokeReturn(session.player, "currentTime")?.let(::cmTimeSeconds)
                    status == 1L && time != null && abs(time - targetSeconds) <= 0.15
                }
            }
            if (ready == true) return
            Thread.sleep(10L)
        }
    }

    fun dispose(session: Session) {
        MacNative.onAppKitThread {
            autorelease {
                sendVoid(session.player, "setRate:", 0f)
                sendVoid(session.player, "pause")
                sendVoid(session.looper, "disableLooping")
                release(session.looper)
                release(session.player)
            }
        }
    }

    // --- 原生结构体 / 返回值 ---

    private fun effectiveRate(speed: Float, composite: Boolean): Float = when {
        speed <= 0f -> 0f
        composite -> 1f
        // composition 失败退回普通播放器时仍然按用户选的倍速播（>2x 会降级成 I 帧）
        else -> speed.coerceIn(0.25f, 4f)
    }

    /**
     * CMTime（24 字节）：value:int64 / timescale:int32 / flags:uint32 / epoch:int64。
     *
     * 用 [Structure.ByValue] 交给 JNA，让它按平台 ABI 传结构体，自己不用算寄存器规则。
     * flags 的 bit0 是 kCMTimeFlags_Valid；600 的分母足够逐帧定位。
     */
    @Structure.FieldOrder("value", "timescale", "flags", "epoch")
    class CMTimeValue : Structure(), Structure.ByValue {
        @JvmField
        var value: Long = 0

        @JvmField
        var timescale: Int = 0

        @JvmField
        var flags: Int = 0

        @JvmField
        var epoch: Long = 0
    }

    /** CMTimeRange（48 字节）：start + duration。 */
    @Structure.FieldOrder("start", "duration")
    class CMTimeRangeValue : Structure(), Structure.ByValue {
        @JvmField
        var start: CMTimeValue = CMTimeValue()

        @JvmField
        var duration: CMTimeValue = CMTimeValue()
    }

    private fun cmTime(seconds: Double, timescale: Int = 600): CMTimeValue = CMTimeValue().apply {
        value = (seconds.coerceAtLeast(0.0) * timescale).roundToLong()
        this.timescale = timescale
        flags = 1
        epoch = 0
    }

    private fun cmTimeRange(start: CMTimeValue, duration: CMTimeValue): CMTimeRangeValue =
        CMTimeRangeValue().apply {
            this.start = start
            this.duration = duration
        }

    private fun cmTimeSeconds(memory: Memory): Double? {
        if ((memory.getInt(12) and 1) == 0) return null // 无效 / 无限 CMTime
        val timescale = memory.getInt(8)
        if (timescale <= 0) return null
        return memory.getLong(0).toDouble() / timescale
    }

    /**
     * 用 NSInvocation 读一个返回 CMTime 的 selector。
     *
     * 结构体返回值（arm64 走 x8 间接返回）没法让 JNA 直接解析，NSInvocation 的
     * `getReturnValue:` 会按方法签名把返回值拷进我们给的缓冲区。这里只用于无参调用。
     */
    private fun invokeReturn(receiver: Pointer, selector: String): Memory? {
        val signature = send(receiver, "methodSignatureForSelector:", sel(selector))
        if (zero(signature)) return null
        val invocation = send(cls("NSInvocation"), "invocationWithMethodSignature:", signature)
        if (zero(invocation)) return null
        sendVoid(invocation, "setTarget:", receiver)
        sendVoid(invocation, "setSelector:", sel(selector))
        sendVoid(invocation, "invoke")
        val length = msgSend.invokeLong(arrayOf(signature, sel("methodReturnLength")))
        if (length <= 0L) return null
        val out = Memory(length)
        sendVoid(invocation, "getReturnValue:", out)
        return out
    }

    private fun errorText(error: Pointer?): String {
        if (zero(error)) return ""
        val description = send(error!!, "localizedDescription")
        if (zero(description)) return ""
        val utf8 = send(description, "UTF8String")
        val text = if (zero(utf8)) "" else utf8.getString(0)
        val domain = send(error, "domain")
        val domainText = if (zero(domain)) "" else {
            val bytes = send(domain, "UTF8String")
            if (zero(bytes)) "" else bytes.getString(0)
        }
        val code = msgSend.invokeLong(arrayOf(error, sel("code")))
        return "$text domain=$domainText code=$code"
    }

    /**
     * 当前播放位置，换算成**原视频**的秒数。
     *
     * 3 倍速会话的时间轴被压到 1/3，写屏保配置时必须乘回 [Session.timeScale]，
     * 否则从屏保恢复时会跳到视频的 1/3 处。
     */
    fun positionSeconds(session: Session): Double? =
        currentSeconds(session)?.times(session.timeScale.toDouble())

    /** 当前播放位置（会话时间轴里的秒数）。 */
    private fun currentSeconds(session: Session): Double? = MacNative.onAppKitThread {
        autorelease {
            invokeReturn(session.player, "currentTime")?.let(::cmTimeSeconds)
        }
    }

    /** 精确 seek 到 [seconds]（零容差）：切时间轴后要停在原来的位置，不能落在附近关键帧。 */
    private fun seekExact(session: Session, seconds: Double) {
        val time = cmTime(seconds)
        val zero = cmTime(0.0)
        MacNative.onAppKitThread {
            autorelease {
                sendVoid(session.player, "seekToTime:toleranceBefore:toleranceAfter:", time, zero, zero)
            }
        }
    }
}
