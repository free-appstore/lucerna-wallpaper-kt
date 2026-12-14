package com.lucerna.app.platform

import com.lucerna.core.platform.DesktopOs
import com.sun.jna.Pointer
import java.awt.*
import java.awt.image.BufferedImage
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import javax.imageio.ImageReader
import javax.imageio.stream.ImageInputStream
import javax.swing.JComponent
import kotlin.math.max
import kotlin.math.roundToInt

/** 窗口首帧画出来之前的透明度：完全透明，桌面上只会看到原来的系统壁纸。 */
private const val HIDDEN_ALPHA = 0.0

/**
 * 首帧画好后，等 WindowServer 把它合成为可见像素再抬 alpha 的时间。
 *
 * 太短会先看到一帧空白表面（黑屏）；太长换壁纸会显得慢。0.8 秒一次的巡检不会用到它。
 */
private const val REVEAL_DELAY_MS = 90L

/** 视频壁纸的运行时参数。 */
internal data class VideoWallpaperPlayback(
    val volume: Float = 0f,
    val muted: Boolean = true,
    val speed: Float = 1f,
    val enabled: Boolean = true,
)

/**
 * 桌面壁纸层：不用系统壁纸服务，直接把壁纸画在每一块屏幕的「桌面层级」窗口里。
 *
 * 每个窗口：层级在系统壁纸之上、桌面图标之下；鼠标事件全部穿透给系统；
 * 出现在所有 Space（切桌面不闪、不重建）；没有阴影、不抢焦点。
 * 图片是窗口里的 AWT canvas；视频是原生 AVPlayerLayer，所有屏幕共享同一个 AVPlayer。
 */
internal class MacWallpaperLayer {

    /** 一块屏幕上的壁纸窗口；图片用 [canvas]，视频用 [video]，两者只会有其一。 */
    private class LayerWindow(
        val screen: Rectangle,
        val window: Window,
        val canvas: WallpaperCanvas?,
        val video: Boolean,
    ) {
        /** 层级是否已经调好；没调好的窗口是隐藏的，巡检时再补一次。 */
        var tuned = false

        /** 视频窗口上的 AVPlayerLayer；切换 3 倍速时间轴时把它的 player 换掉。 */
        var videoLayer: Pointer? = null

        fun dispose() {
            runCatching { window.dispose() }
        }
    }

    private val windows = ArrayList<LayerWindow>()

    @Volatile
    private var currentImagePath: String? = null

    @Volatile
    private var currentImage: BufferedImage? = null

    /**
     * 上一张图片（路径 + 已解码位图）。
     *
     * 颜色页预览 / 还原会来回切两张图；保留一份上一张，切回去时不用重新读盘解码。
     */
    @Volatile
    private var previousImagePath: String? = null

    @Volatile
    private var previousImage: BufferedImage? = null

    /** 当前视频路径；非空时窗口里是视频。 */
    @Volatile
    private var currentVideoPath: String? = null

    /** 视频的静态封面，用来给窗口垫底。 */
    @Volatile
    private var currentPoster: BufferedImage? = null

    @Volatile
    private var playback = VideoWallpaperPlayback()

    /** 所有屏幕共享的 AVFoundation 播放器；只在视频壁纸期间存在。 */
    @Volatile
    private var videoSession: MacAvVideo.Session? = null

    @Volatile
    private var lastError: String? = null

    /** 在全屏 Space 里换过壁纸后，切回桌面时检查窗口是否真的还在屏上。 */
    @Volatile
    private var checkOnReveal = false

    /** 上一次巡检时是否有屏幕被全屏 app 覆盖。 */
    @Volatile
    private var wasCovered = false

    /** 每 0.8 秒检查一次屏幕布局：插上/拔掉显示器、改分辨率都会重建窗口，保证每块屏都有壁纸。 */
    private val screenWatcher = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "lucerna-wallpaper-screens").apply { isDaemon = true }
    }

    /**
     * 3 倍速需要换时间轴（见 [MacAvVideo]），新播放器要在后台先 seek 到原位置并解出帧，
     * 再整体换到 AVPlayerLayer 上；这段时间旧播放器继续播，桌面不会黑一下。
     */
    private val speedSwapExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "lucerna-video-speed").apply { isDaemon = true }
    }

    /**
     * 新建的壁纸窗口先以透明上屏，过一小会儿再把 alpha 抬起来。
     *
     * WindowServer 合成窗口和 AWT 把首帧提交到窗口表面不是同一个时刻：立刻抬 alpha
     * 会先显示一帧空白表面（黑屏）。窗口透明期间用户可以看见原来的壁纸（启动时是系统壁纸），
     * 等首帧落盘后再显示，启动 / 换壁纸都不会闪。
     */
    private val revealExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "lucerna-wallpaper-reveal").apply { isDaemon = true }
    }

    @Volatile
    private var speedSwapInFlight = false

    /** 时间轴重建失败过的倍速：保留原播放器按该 rate 播放，避免反复重建。 */
    private var failedSwapSpeed: Float = Float.NaN

    @Volatile
    private var watching = false

    /** 当前显示的图片路径，冒烟测试用来回读。 */
    val imagePath: String?
        get() = currentImagePath

    /** 已经建好几块屏幕的窗口。 */
    val windowCount: Int
        get() = windows.size

    val error: String?
        get() = lastError

    /**
     * 当前视频壁纸的播放位置（原视频秒数）。
     *
     * 屏保插件启动后要接着桌面继续播，所以定时把位置写给插件。
     * [path] 非空时只在正在播的确实是这个文件时返回，避免把上一段
     * 视频的进度写给刚点的新视频。
     */
    fun videoPositionSeconds(path: String? = null): Double? {
        val session = videoSession ?: return null
        if (path != null && session.path != path) return null
        return MacAvVideo.positionSeconds(session)
    }

    fun isActive(): Boolean = windows.isNotEmpty() && windows.all { it.window.isVisible }

    /**
     * 把 [imagePath] 显示在每块屏幕上。第一次会创建窗口，之后只是换图。
     *
     * 返回 false 表示建窗口失败（例如系统不认桌面层级），调用方可以退回系统壁纸。
     *
     * @param isStale 新的一次换壁纸已经开始排队时返回 true：这张就不上屏了，交给新请求。
     * @param beforeShow 图片已经解码好、即将画到窗口上之前调用。
     *   后端在这里把系统壁纸也换成同一张：菜单栏是在窗口内容变化时重新采样的，
     *   采样的是系统壁纸；先换系统壁纸再画窗口，菜单栏才能和桌面同一帧跟上，不会慢一拍。
     */
    fun apply(
        imagePath: String,
        isStale: () -> Boolean,
        resampleMenuBar: Boolean = true,
        beforeShow: () -> Unit = {},
    ): Boolean {
        if (DesktopOs.current != DesktopOs.MACOS) return false
        val cached = currentImage?.takeIf { imagePath == currentImagePath }
            ?: previousImage?.takeIf { imagePath == previousImagePath }
        if (cached != null) {
            // 同一张图（例如重复点同一张壁纸）或刚切走的那张：不解码，直接确保窗口在显示
            if (isStale()) return true
            val oldPath = currentImagePath
            val oldImage = currentImage
            beforeShow()
            if (!showOnScreen(imagePath, cached, resampleMenuBar)) return false
            rememberPreviousImage(oldPath, oldImage, imagePath)
        } else {
            if (isStale()) return true
            val image = load(imagePath) ?: return false
            // 解码期间又点了别的壁纸：这张就不换了，解码时间让给新请求
            if (isStale()) return true
            val oldPath = currentImagePath
            val oldImage = currentImage
            beforeShow()
            if (isStale()) return true
            if (!showOnScreen(imagePath, image, resampleMenuBar)) return false
            rememberPreviousImage(oldPath, oldImage, imagePath)
        }
        disposeVideoSession()

        startWatching()
        // CGWindowList 解析要几十毫秒，放在换图之后做：此时 EDT 已经在画新壁纸了。
        // 已经被新请求取代时直接跳过，把时间留给下一张。
        if (!isStale()) refreshCoverage(markRevealCheck = true)
        return true
    }

    /**
     * 在桌面层里播放视频壁纸。
     *
     * 一块屏幕一个 AVPlayerLayer，但三块屏共享一个 AVPlayer：只解码一次、同一帧、同一进度。
     * [posterPath] 用作窗口首帧垫底，也由后端写进系统 Desktop 壁纸，供 Space/调度中心过渡动画使用；
     * 系统 Idle（锁屏）配置不动。
     */
    fun applyVideo(
        videoPath: String,
        posterPath: String,
        playback: VideoWallpaperPlayback,
        isStale: () -> Boolean = { false },
    ): Boolean {
        if (DesktopOs.current != DesktopOs.MACOS) return false
        if (!MacAvVideo.supports(videoPath)) {
            println("[Lucerna] native AVPlayer does not support ${File(videoPath).extension}; fallback to poster")
            return false
        }
        this.playback = playback
        failedSwapSpeed = Float.NaN

        if (currentVideoPath == videoPath && windows.isNotEmpty() && videoSession != null) {
            runOnEdt { updateVideoPlayback() }
            startWatching()
            refreshCoverage(markRevealCheck = true)
            return true
        }

        if (isStale()) return true
        val poster = load(posterPath)
        if (isStale()) return true

        val initialRate = if (playback.enabled && playback.speed > 0f) playback.speed else 0f
        val session = MacAvVideo.open(videoPath, initialRate, playback.volume, playback.muted) ?: run {
            println("[Lucerna] native AVPlayer failed to open $videoPath")
            return false
        }
        if (isStale()) {
            MacAvVideo.dispose(session)
            return true
        }
        val oldSession = videoSession
        videoSession = session
        val oldImagePath = currentImagePath
        val oldImage = currentImage

        var failure: String? = null
        runOnEdt {
            currentVideoPath = videoPath
            currentPoster = poster
            currentImagePath = null
            currentImage = null
            val screens = screenBounds()
            if (screens.isEmpty()) {
                failure = "no screens"
                return@runOnEdt
            }
            rebuild(screens)
            updateVideoPlayback()
            val unsupported = windows.count { it.window.isVisible && !tune(it) }
            if (unsupported > 0) failure = "desktop layer unsupported on $unsupported window(s)"
        }
        rememberPreviousImage(oldImagePath, oldImage, null)
        // 视频窗口也要先显示出来再回上层：系统壁纸（封面）重设时不会露出黑屏
        awaitReveal()
        oldSession?.let(MacAvVideo::dispose)
        lastError = failure
        startWatching()
        if (!isStale()) refreshCoverage(markRevealCheck = true)
        return failure == null
    }

    /** 倍速 / 音量 / 暂停等参数变化时调用，不影响当前视频的播放位置。 */
    fun updatePlayback(playback: VideoWallpaperPlayback) {
        this.playback = playback
        runOnEdt { updateVideoPlayback() }
    }

    private fun updateVideoPlayback() {
        val session = videoSession ?: return
        // 换了别的倍速就允许重新尝试时间轴重建（上次失败的可能只是一次临时错误）
        if (!failedSwapSpeed.isNaN() && playback.speed != failedSwapSpeed) failedSwapSpeed = Float.NaN
        // 暂停 / 禁用期间不换时间轴：等真正要播时再按当前倍速重建，少一次无谓的 seek
        if (playback.enabled && playback.speed != failedSwapSpeed) {
            if (MacAvVideo.needsRecreate(session, playback.speed)) {
                startSpeedSwap(session)
                return
            }
        }
        val active = videoSession ?: return
        // 全屏 app / 调度中心覆盖时也继续保持播放：
        // 一是不让过渡动画里的视频落后或停住，二是避免全屏检测在动画期间反复改 rate 造成卡顿。
        val anyVisible = windows.any { it.video && it.window.isVisible }
        val rate = if (playback.enabled && anyVisible && playback.speed > 0f) playback.speed else 0f
        MacAvVideo.update(active, rate, playback.volume, playback.muted)
    }

    /**
     * 3 倍速要换一条压缩过的时间轴（见 [MacAvVideo]），其余档位用原始时间轴。
     *
     * 新播放器在后台创建、seek 到当前位置并解出帧，然后一次性把所有屏幕的
     * AVPlayerLayer 指过去；在换完之前旧播放器继续播，所以桌面上不会闪一下。
     * 换完再按最新的参数调用 [updateVideoPlayback]，中途又改倍速 / 音量也能跟上。
     */
    private fun startSpeedSwap(session: MacAvVideo.Session) {
        if (speedSwapInFlight) return
        speedSwapInFlight = true
        val target = playback
        speedSwapExecutor.execute {
            val fresh = runCatching { MacAvVideo.rebuild(session, target.speed, target.volume, target.muted) }
                .onFailure { println("[Lucerna] video speed swap failed: $it") }
                .getOrNull()
            runOnEdt {
                speedSwapInFlight = false
                if (fresh == null) {
                    // 应用已经换了视频 / 图片时忽略这次结果；仍是同一个会话才记录兜底
                    if (videoSession === session) {
                        println("[Lucerna] cannot rebuild video session for ${target.speed}x; keep current timeline")
                        failedSwapSpeed = target.speed
                    }
                    updateVideoPlayback()
                } else if (videoSession !== session || target.speed != playback.speed) {
                    // 期间已经换了视频或又改了倍速：这份结果作废，按最新状态重来
                    MacAvVideo.dispose(fresh)
                    updateVideoPlayback()
                } else {
                    videoSession = fresh
                    windows.forEach { layer -> layer.videoLayer?.let { MacAvVideo.setPlayer(it, fresh.player) } }
                    MacAvVideo.dispose(session)
                    updateVideoPlayback()
                }
            }
        }
    }

    private fun disposeVideoSession() {
        val session = videoSession ?: return
        videoSession = null
        MacAvVideo.dispose(session)
    }

    /** 记住刚切走的图片，下次切回来时直接复用已解码的位图。 */
    private fun rememberPreviousImage(oldPath: String?, oldImage: BufferedImage?, newPath: String?) {
        if (oldPath != null && oldImage != null && oldPath != newPath) {
            previousImagePath = oldPath
            previousImage = oldImage
        }
    }

    /** 把一张已经解好的图换到所有窗口上；第一次还会补建/调层级。 */
    private fun showOnScreen(imagePath: String, image: BufferedImage, resampleMenuBar: Boolean): Boolean {
        var failure: String? = null
        runOnEdt {
            val wasVideo = currentVideoPath != null
            currentVideoPath = null
            currentPoster = null
            currentImagePath = imagePath
            currentImage = image
            val screens = screenBounds()
            if (screens.isEmpty()) {
                failure = "no screens"
                return@runOnEdt
            }
            if (wasVideo || !matchesScreens(screens)) rebuild(screens)
            windows.forEach { it.canvas?.setWallpaper(image) }
            // 立刻把新图直接画进窗口表面，不等 EDT 的下一次重绘：
            // 面板关闭动画、系统壁纸切换都会占用 EDT，晚一两个周期才画的话，
            // 菜单栏窗口形状变化/系统壁纸过渡的一瞬间会先露出窗口底色（灰一下）。
            windows.forEach { layer -> if (layer.canvas != null) paintNow(layer.window) }
            // 再补一次轻量重绘：系统第一次看到窗口内容变化时可能还没拿到新的系统壁纸，
            // 第二次重绘会让它再采样一次，菜单栏就不会停在上一张。
            // 临时预览不改系统壁纸，不需要这次重绘（避免延时一点卡一下）。
            if (resampleMenuBar) {
                val _ = runCatching {
                    screenWatcher.schedule({
                        runOnEdt { windows.forEach { layer -> if (layer.canvas != null) paintNow(layer.window) } }
                    }, 140, TimeUnit.MILLISECONDS)
                }
            }
            val unsupported = windows.count { it.window.isVisible && !tune(it) }
            if (unsupported > 0) failure = "desktop layer unsupported on $unsupported window(s)"
        }
        // 新建的窗口要先真正显示出来，调用方再去改系统壁纸：
        // 否则系统壁纸重新加载时那一瞬间的黑屏会从还没显示的壁纸层里露出来。
        awaitReveal()
        lastError = failure
        return failure == null
    }

    /**
     * 把有菜单栏的屏幕的壁纸窗口顶部裁掉一条菜单栏的高度（窗口本身不动、不缩放），
     * 让「菜单栏后面」那一条系统壁纸露出来 [holdMs] 毫秒后再盖回去。
     *
     * macOS 只在系统壁纸真正露到屏幕上时才给菜单栏重新采样；壁纸层一直盖着桌面的话，
     * 菜单栏背景和图标黑/白会停在上一张。**必须在系统壁纸已经换成新图之后再调用**：
     * 如果先让开再设置壁纸，系统按旧壁纸采样，菜单栏就会慢一整拍。
     *
     * 裁出来的这一条被菜单栏窗口挡着，用户看不到；只是改窗口形状，不重建绘制表面，
     * 也不动画面和窗口位置，桌面一个像素都不会跳。
     *
     * @param isStale 连续换壁纸时提前收起，把时间让给下一张。
     */
    fun exposeMenuBarStrip(holdMs: Long, isStale: () -> Boolean = { false }) {
        if (DesktopOs.current != DesktopOs.MACOS) return
        val screens = screenBounds()
        if (screens.isEmpty()) return
        val insets = runCatching { MacFullscreenDetector.menuBarInsets(screens) }.getOrElse { emptyMap() }
        if (insets.isEmpty()) return
        val opened = ArrayList<LayerWindow>()
        runOnEdt {
            windows.forEach { layer ->
                val inset = insets[layer.screen] ?: return@forEach
                if (!layer.window.isVisible || inset >= layer.screen.height) return@forEach
                runCatching {
                    layer.window.shape = Rectangle(
                        0,
                        inset,
                        layer.screen.width,
                        layer.screen.height - inset,
                    )
                    opened.add(layer)
                }
            }
        }
        if (opened.isEmpty()) return

        try {
            // 露出的壁纸被菜单栏挡着；留一点时间给系统重新采样，
            // 期间又点了别的壁纸就提前收起。
            val deadline = System.currentTimeMillis() + holdMs
            while (System.currentTimeMillis() < deadline && !isStale()) {
                runCatching { Thread.sleep(25) }
            }
        } finally {
            runOnEdt {
                opened.forEach { layer -> runCatching { layer.window.shape = null } }
            }
        }
    }

    /** 刷新全屏状态：全屏 app 占着屏幕时只暂停视频，不隐藏壁纸窗。 */
    private fun refreshCoverage(markRevealCheck: Boolean = false) {
        val covered = runCatching { MacFullscreenDetector.fullscreenScreens() }.getOrElse { emptyList() }
        if (markRevealCheck && covered.isNotEmpty()) checkOnReveal = true
        runOnEdt { applyVisibility(covered) }
    }

    /** 开始盯屏幕变化（只启动一次）。 */
    private fun startWatching() {
        if (watching) return
        watching = true
        runCatching {
            screenWatcher.scheduleWithFixedDelay(
                {
                    // 屏幕枚举与全屏检测都在巡检线程上做，EDT 只负责改窗口
                    runCatching {
                        val screens = screenBounds()
                        if (screens.isEmpty()) return@runCatching
                        val covered = MacFullscreenDetector.fullscreenScreens(screens)
                        runOnEdt { refreshLayout(screens, covered) }
                    }
                },
                800L,
                800L,
                TimeUnit.MILLISECONDS,
            )
        }
    }

    fun shutdown() {
        watching = false
        runCatching { screenWatcher.shutdownNow() }
        runCatching { speedSwapExecutor.shutdownNow() }
        runCatching { revealExecutor.shutdownNow() }
        runOnEdt {
            windows.forEach { it.dispose() }
            windows.clear()
            currentImagePath = null
            currentImage = null
            currentVideoPath = null
            currentPoster = null
        }
        disposeVideoSession()
    }

    /** 屏幕巡检：布局变了就重建，否则只补调层级；最后刷新全屏状态。必须在 EDT 上调用。 */
    private fun refreshLayout(screens: List<Rectangle>, covered: List<Rectangle>) {
        if (DesktopOs.current != DesktopOs.MACOS) return
        if (!matchesScreens(screens)) {
            println("[Lucerna] screens changed -> rebuild wallpaper layer for ${screens.size} screen(s)")
            rebuild(screens)
            val image = currentImage
            if (image != null) windows.forEach { it.canvas?.setWallpaper(image) }
        } else {
            // 已经调好的窗口不必每秒重新反射 + 切 AppKit 线程
            windows.forEach { if (!it.tuned) tune(it) }
        }
        applyVisibility(covered)
    }

    /**
     * 全屏 app / 调度中心覆盖时既**不隐藏窗口，也不暂停共享播放器**。
     *
     * 隐藏再显示会让 AppKit 把桌面层窗口移出当前 Space；暂停播放又会让过渡动画里的
     * 视频停在旧帧，或在全屏检测抖动时反复 rate 0/1 造成一卡一卡。
     * 桌面层用 stationary + fullScreenAuxiliary：保持壁纸背景身份，避免在
     * Mission Control / 桌面缩放里被当成一个普通视频窗口；播放器持续运行。
     *
     * 必须在 EDT 上调用。
     */
    private fun applyVisibility(covered: List<Rectangle>) {
        val nowCovered = covered.isNotEmpty()
        if (wasCovered && !nowCovered) checkOnReveal = true
        wasCovered = nowCovered

        // 切出全屏后，AppKit 有时会把桌面层窗口移出当前 Space：
        // isVisible 仍是 true，WindowServer 里却已经不在屏上。这里做一次实际校验，
        // 只在真的缺窗口时重建，避免每次全屏退出都闪一下。
        if (checkOnReveal && !nowCovered) {
            checkOnReveal = false
            val screens = screenBounds()
            val level = MacNative.desktopLayerLevel()
            val onScreen = MacFullscreenDetector.ownWindows().count { it.level == level && it.onScreen }
            if (windows.size != screens.size || onScreen < screens.size) {
                println(
                    "[Lucerna] wallpaper layer missing after fullscreen " +
                            "(windows=${windows.size}, onscreen=$onScreen, screens=${screens.size}) -> rebuild",
                )
                rebuild(screens)
            }
        }
        windows.forEach { layer ->
            if (!layer.window.isVisible) {
                // 只有调层级失败的窗口会处于隐藏状态；层级恢复后再显示，失败则继续隐藏。
                // 和新建时一样先透明上屏、内容补画完再抬 alpha，恢复时也不闪底色。
                MacNative.setDesktopLayerAlpha(layer.window, HIDDEN_ALPHA)
                if (tune(layer, alpha = HIDDEN_ALPHA)) {
                    layer.window.isVisible = true
                    layer.tuned = false
                    if (!tune(layer, alpha = HIDDEN_ALPHA)) {
                        layer.window.isVisible = false
                    } else {
                        if (layer.canvas != null) paintNow(layer.window)
                        revealLater(listOf(layer), emptyList())
                    }
                }
            } else if (!layer.tuned) {
                tune(layer)
            }
        }
        updateVideoPlayback()
    }

    // --- 内部实现 ---

    private fun matchesScreens(screens: List<Rectangle>): Boolean =
        windows.size == screens.size && windows.indices.all { windows[it].screen == screens[it] }

    private fun rebuild(screens: List<Rectangle>) {
        // 视频 ↔ 图片 / 色彩切换必须重建窗口（画布和 AVPlayerLayer 不能共用一个窗口）。
        // 旧窗口先留着，新窗口全部就位后再销毁：中间不留空档，桌面不会露出系统壁纸的
        // 切换动画（看起来像壁纸缩放一下）。
        val previous = windows.toList()
        windows.clear()
        val videoPath = currentVideoPath
        val image = currentImage
        screens.forEach { screen ->
            // 用 Window 而不是 JWindow：JWindow 会把 transparent 背景退化成不透明黑色。
            // 窗口底色透明后，首帧还没画出来时露出的是系统壁纸，而不是一整块平均色，
            // 启动 / 首次铺壁纸时不会闪一下。
            val window = Window(null).apply {
                setFocusableWindowState(false)
                isAutoRequestFocus = false
                background = Color(0, 0, 0, 0)
                layout = BorderLayout()
                bounds = screen
            }
            val canvas: WallpaperCanvas?
            val video: Boolean
            if (videoPath != null) {
                canvas = null
                video = true
            } else {
                canvas = WallpaperCanvas().apply { setWallpaper(image) }
                video = false
                window.add(canvas, BorderLayout.CENTER)
            }
            // 先把 NSWindow 建出来但不显示（addNotify），把层级和「加入所有 Space」设好再显示。
            // 否则窗口会先被绑到「当前 Space」：在全屏 app 占着这块屏幕时建窗口，
            // 回到桌面 Space 后这个窗口就看不到，那块屏就会漏出系统壁纸。
            runCatching { window.addNotify() }

            val layer = LayerWindow(screen, window, canvas, video)
            windows.add(layer)
            // 首帧画出来之前先保持完全透明：直接上屏会先显示一帧空白表面
            val tunedBeforeShow = tune(layer, alpha = HIDDEN_ALPHA)
            window.isVisible = true
            if (video) {
                // 一块屏幕一个 AVPlayerLayer，但共用同一个 AVPlayer；视频只解码一次
                val session = videoSession
                val attached = session?.let { MacAvVideo.attach(it, window) }
                if (attached == null) {
                    println("[Lucerna] native video layer attach failed on ${screen.width}x${screen.height}")
                    window.isVisible = false
                } else {
                    layer.videoLayer = attached
                }
            }
            // 窗口已经上屏（alpha 还是 0），直接把首帧画进窗口表面再抬 alpha。
            // 只调 canvas.paintImmediately 会先经过 Swing 的双缓冲，抬 alpha 时表面还是空的，
            // 会先露出窗口底色 / 系统壁纸刷新时的黑屏。
            if (canvas != null) paintNow(window)
            // 显示后再设一次：AWT 在显示时会把层级重置成普通窗口（alpha 也仍然保持 0）
            layer.tuned = false
            val tunedAfterShow = tune(layer, alpha = HIDDEN_ALPHA)
            if (!tunedAfterShow) {
                // 调不成桌面层就是一张普通全屏窗口，会把所有 App（包括全屏的）盖住 ——
                // 宁可不显示，也不能遮挡别人；调用方会退回系统壁纸
                println("[Lucerna] wallpaper layer window not tuned (before=$tunedBeforeShow) -> hidden")
                window.isVisible = false
            }
        }
        // 等首帧真正提交到窗口表面后再显示新窗口，然后才销毁旧窗口：
        // 中间用户看到的一直是旧壁纸（启动时是系统壁纸），不会黑一下、也不会先闪底色。
        revealLater(windows.toList(), previous)
    }

    /**
     * 延迟一小会儿再让新窗口可见。
     *
     * 窗口现在 alpha 为 0，首帧已经画好；WindowServer 还需要一个提交周期才会把内容
     * 合成为可见像素。这里等 [REVEAL_DELAY_MS] 后抬 alpha，再销毁被替换的旧窗口。
     */
    private fun revealLater(fresh: List<LayerWindow>, previous: List<LayerWindow>) {
        revealExecutor.execute {
            runCatching { Thread.sleep(REVEAL_DELAY_MS) }
            fresh.forEach { layer ->
                if (layer.tuned && runCatching { layer.window.isVisible }.getOrDefault(false)) {
                    MacNative.setDesktopLayerAlpha(layer.window)
                }
            }
            // 旧窗口已经露出 90ms，新窗口现在接替它们；销毁放到 EDT，不阻塞这边的等待
            EventQueue.invokeLater { previous.forEach { it.dispose() } }
        }
    }

    /** 等已经排队的 [revealLater] 跑完（最多 [timeoutMs]）；之后再去改系统壁纸就不会漏出黑屏。 */
    private fun awaitReveal(timeoutMs: Long = 3000) {
        runCatching { revealExecutor.submit {}.get(timeoutMs, TimeUnit.MILLISECONDS) }
    }

    /**
     * 把 NSWindow 调成桌面层；失败返回 false（调用方会把窗口藏起来，绝不遮挡别人）。
     *
     * [alpha] 传 0 时窗口虽然已经上屏但完全透明：新建 / 重新显示的窗口都先用它，
     * 等首帧画好再抬到 [MacNative.DESKTOP_LAYER_ALPHA]，避免整屏闪一下窗口底色。
     */
    private fun tune(layer: LayerWindow, alpha: Double = MacNative.DESKTOP_LAYER_ALPHA): Boolean {
        if (layer.tuned) return true
        if (MacNative.tuneAsDesktopLayer(layer.window, alpha = alpha) == null) return false
        layer.tuned = true
        return true
    }

    private fun screenBounds(): List<Rectangle> = runCatching {
        GraphicsEnvironment.getLocalGraphicsEnvironment()
            .screenDevices
            .map { it.defaultConfiguration.bounds }
    }.getOrElse { emptyList() }

    /** 所有屏幕里最大的设备像素尺寸（retina 按 2 倍算），解码只需要到这个大小。 */
    private fun maxScreenPixels(): Dimension = runCatching {
        var width = 0
        var height = 0
        GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.forEach { device ->
            val config = device.defaultConfiguration
            val bounds = config.bounds
            val transform = config.defaultTransform
            width = max(width, (bounds.width * transform.scaleX).roundToInt())
            height = max(height, (bounds.height * transform.scaleY).roundToInt())
        }
        Dimension(width, height)
    }.getOrElse { Dimension(0, 0) }

    private fun load(path: String): BufferedImage? = runCatching {
        val file = File(path)
        if (!file.isFile) return null
        val screen = maxScreenPixels()
        if (screen.width <= 0 || screen.height <= 0) ImageIO.read(file)
        else readForScreen(file, screen.width, screen.height)
    }.getOrNull()

    /**
     * 只解到「刚好覆盖最大屏幕」的分辨率：按整数倍抽样解码，内存占用降到几分之一
     * （一张 8K 图整张展开要 130MB 左右），像素少一些绘制也稍快。
     */
    private fun readForScreen(file: File, screenWidth: Int, screenHeight: Int): BufferedImage? {
        var input: ImageInputStream? = null
        var reader: ImageReader? = null
        return try {
            input = ImageIO.createImageInputStream(file) ?: return null
            reader = ImageIO.getImageReaders(input).asSequence().firstOrNull() ?: return null
            reader.input = input
            val width = reader.getWidth(0)
            val height = reader.getHeight(0)
            if (width <= 0 || height <= 0) return null
            // 抽样后的图仍要盖满屏幕，取两个方向缩比里较小的那个（整数倍）
            val subsample = max(1, minOf(width / screenWidth, height / screenHeight))
            if (subsample <= 1) reader.read(0) else readSubsampled(reader, subsample)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { reader?.dispose() }
            runCatching { input?.close() }
        }
    }

    /** 按整数倍抽样解码；少数插件不支持抽样，退回整张读取。 */
    private fun readSubsampled(reader: ImageReader, subsample: Int): BufferedImage? {
        val param = reader.defaultReadParam
        param.setSourceSubsampling(subsample, subsample, 0, 0)
        return runCatching { reader.read(0, param) }.getOrElse { reader.read(0) }
    }

    /**
     * 把窗口内容直接画进它的原生表面。
     *
     * 窗口显示时 AppKit alpha 还是 0，用户看不到；画好后再抬 alpha，
     * 第一个可见的帧就是壁纸本身，不会先闪一下底色。
     * 不走 Swing 的 RepaintManager / 双缓冲：那样会晚一两个显示周期才落到窗口表面。
     */
    private fun paintNow(window: Window) {
        runCatching {
            window.validate()
            val g = window.graphics ?: return
            try {
                window.paint(g)
            } finally {
                g.dispose()
            }
        }
    }

    private fun runOnEdt(block: () -> Unit) {
        if (EventQueue.isDispatchThread()) block() else EventQueue.invokeAndWait(block)
    }

    /** 画壁纸：等比铺满（cover），居中裁掉多余部分。 */
    private class WallpaperCanvas : JComponent() {
        private var image: BufferedImage? = null

        fun setWallpaper(next: BufferedImage?) {
            image = next
            repaint()
        }

        override fun paintComponent(g: Graphics) {
            val source = image ?: return
            if (width <= 0 || height <= 0) return
            val g2 = g as Graphics2D

            // 源图已经解到屏幕分辨率附近，双线性插值就够了；不要求 QUALITY，避免某些
            // 渲染管线在首帧挑更慢的缩放路径
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            val scale = max(width.toDouble() / source.width, height.toDouble() / source.height)
            val drawWidth = (source.width * scale).roundToInt().coerceAtLeast(1)
            val drawHeight = (source.height * scale).roundToInt().coerceAtLeast(1)
            g2.drawImage(source, (width - drawWidth) / 2, (height - drawHeight) / 2, drawWidth, drawHeight, null)
        }
    }
}
