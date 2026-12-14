package com.lucerna.app

import com.lucerna.app.platform.*
import com.lucerna.core.actions.WallpaperActions
import com.lucerna.core.media.VideoPoster
import com.lucerna.core.model.*
import com.lucerna.core.paths.AppPaths
import com.lucerna.core.platform.WallpaperBackend
import com.lucerna.core.render.ColorRenderer
import com.lucerna.core.store.LibraryStore
import com.lucerna.core.store.SettingsStore
import java.awt.GraphicsEnvironment
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * 把界面动作落到系统上。
 *
 * 所有壁纸都通过桌面壁纸层 / 系统壁纸接口设置，不创建普通窗口：
 * - 图片：直接设置原图
 * - 色彩：渲染成 PNG 后设置
 * - 视频：桌面层共享 AVPlayer 播放；系统 Desktop 用视频封面垫底，Idle（锁屏）保持不动
 *
 * 设置项由 [com.lucerna.ui.state.LucernaState] 先写进数据库再调用这里的动作，
 * 所以这里不再重复保存。只需要落盘的动作（登录启动、屏保、多空间）也由界面负责保存。
 */
class AppController(
    private val paths: AppPaths,
    private val settingsStore: SettingsStore,
    private val libraryStore: LibraryStore,
    private val backend: WallpaperBackend,
    private val onQuit: () -> Unit,
    private val onTrayIconStyle: (TrayIconStyle) -> Unit = {},
) : WallpaperActions {

    /** 设置壁纸要改壁纸库并重启 WallpaperAgent，放到后台线程，避免面板卡住。 */
    private val applyExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "lucerna-apply-wallpaper").apply { isDaemon = true }
    }

    /**
     * 连续点选壁纸时只让最后一次跑完：前面那些还没开始或正在解码的请求会被丢弃，
     * 解码时间留给最新点的那张。
     */
    private val applySeq = AtomicLong()

    /**
     * 屏保配置写入串行化：换壁纸、开关设置和定时同步可能同时发生，
     * 不能让晚到的旧配置覆盖新配置。
     */
    private val saverLock = Any()

    /**
     * 视频壁纸播放时定时把进度写给屏保插件：系统进入屏保后，插件从同一位置
     * 接着播，而不是每次都从 0 秒开始。
     */
    private val saverExecutor = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "lucerna-saver").apply { isDaemon = true }
    }

    /**
     * 当前桌面正在播放的视频路径；为空时定时器什么都不做，不会每 3 秒去读一次数据库。
     * 只有 AVFoundation 能播放的格式才会写进屏保配置（其它格式已经在用静态封面）。
     */
    @Volatile
    private var saverVideoPath: String? = null

    init {
        saverExecutor.scheduleWithFixedDelay(
            {
                runCatching { syncSaverVideoPosition() }
                    .onFailure { log("saver position sync failed: ${it.message}") }
            },
            SAVER_POSITION_SYNC_MS,
            SAVER_POSITION_SYNC_MS,
            TimeUnit.MILLISECONDS,
        )
    }

    fun restoreOnLaunch() {
        val settings = settingsStore.load()
        if (settings.disabled) {
            clearSaverConfig()
            return
        }
        when (settings.currentSource) {
            WallpaperSource.COLOR -> applyColorInternal(settings.colorFill)
            WallpaperSource.LIBRARY -> {
                val item = currentLibraryItem(settings.currentWallpaperId)
                if (item != null) applyLibraryInternal(item) else clearSaverConfig()
            }
        }
    }

    override fun applyLibrary(item: WallpaperItem, preview: Boolean) {
        applyLibraryInternal(item, preview)
    }

    override fun applyColor(fill: ColorFill, preview: Boolean) {
        applyColorInternal(fill, preview)
    }

    override fun setVolume(volume: Float) = refreshVideoPlayback()

    override fun setAudioEnabled(enabled: Boolean) {
        refreshVideoPlayback()
        // 屏保插件的声音开关跟着设置走，不必等下一次定时同步
        syncSaverVideoPosition()
    }

    override fun setVideoPlaybackSpeed(speed: Float) = refreshVideoPlayback()

    override fun setDisabled(disabled: Boolean) {
        // 从禁用切回可用时，把当前壁纸重新铺起来（包括重新开始视频）
        if (disabled) {
            refreshVideoPlayback()
            // 壁纸已经禁用，屏保也不应该继续显示它
            clearSaverConfig()
        } else {
            restoreOnLaunch()
        }
    }

    /** 设置已经由界面持久化，这里只把新参数推给正在播放的视频层。 */
    private fun refreshVideoPlayback() {
        val settings = settingsStore.load()
        val normalizedSpeed = VideoPlaybackSpeed.normalize(settings.videoSpeed)
        backend.updateVideoPlayback(
            volume = settings.volume,
            muted = !settings.audioEnabled,
            speed = if (normalizedSpeed <= 0f) 1f else normalizedSpeed,
            paused = settings.disabled || normalizedSpeed <= 0f,
        )
    }

    override fun setLaunchAtLogin(enabled: Boolean) {
        val ok = SystemIntegration.setLaunchAtLogin(enabled)
        log("launch at login = $enabled, ok=$ok")
    }

    /**
     * 把当前壁纸写给屏保插件：图片记路径、色彩记填充参数、视频记路径与进度。
     *
     * 关闭开关时删掉配置；插件下次启动会退回黑屏，而不是继续显示上一张壁纸。
     */
    override fun setScreensaverWallpaper(enabled: Boolean) {
        if (!enabled) {
            clearSaverConfig()
            log("screensaver wallpaper = false")
            return
        }
        syncSaverConfig()
        // 插件已经在机器上时顺手选中它，否则系统屏保不会加载这份配置
        val selected = MacScreenSaver.selectIfInstalled()
        log("screensaver wallpaper = true, selected=$selected")
    }

    override fun setAllSpacesShared(enabled: Boolean) {
        if (enabled) MacSharedWallpaper.ensure()
    }

    override fun setTrayIconStyle(style: TrayIconStyle) {
        onTrayIconStyle(style)
    }

    override fun openWallpaperSettings() {
        SystemIntegration.openWallpaperSettings()
    }

    override fun openFileLocation(path: String) {
        SystemIntegration.reveal(path)
    }

    override fun openDirectory(path: String) {
        SystemIntegration.openDirectory(path)
    }

    override fun trimMemory() {
        // 清缓存本身很快；System.gc() 走 ExplicitGCInvokesConcurrent，只是发起一次并发回收，
        // 不会把界面卡住。和面板关闭时的定时回收执行的是同一套逻辑，只是这里不设堆阈值。
        runCatching { MemoryTrim.trim(forceGc = true) }
            .onFailure { log("trim memory failed: ${it.message}") }
    }

    override fun openJsonFile(title: String): String? = SystemIntegration.openJsonFile(title)

    override fun saveJsonFile(title: String, suggestedName: String, content: String): Boolean =
        SystemIntegration.saveJsonFile(title, suggestedName, content)

    override fun quit() {
        onQuit()
    }

    fun shutdown() {
        applyExecutor.shutdownNow()
        saverExecutor.shutdownNow()
        (backend as? MacWallpaperBackend)?.shutdown()
    }

    private fun applyLibraryInternal(item: WallpaperItem, preview: Boolean = false) {
        val seq = applySeq.incrementAndGet()
        applyExecutor.execute {
            // 已经点了下一张：这张连任务都不用跑
            if (seq != applySeq.get()) return@execute
            runCatching {
                when (item.type) {
                    WallpaperType.IMAGE -> {
                        val native = backend as? MacWallpaperBackend
                        val ok = if (native != null) {
                            native.applyImage(item.path, preview) { seq != applySeq.get() }
                        } else {
                            backend.applyImage(item.path)
                        }
                        log("apply image ${item.name} -> $ok (${backend.name})")
                    }

                    WallpaperType.VIDEO -> {
                        val poster = ensureVideoPoster(item)
                        if (poster == null) {
                            log("video poster unavailable: ${item.name}")
                        } else if (seq == applySeq.get()) {
                            val settings = settingsStore.load()
                            val speed = VideoPlaybackSpeed.normalize(settings.videoSpeed)
                            val native = backend as? MacWallpaperBackend
                            val ok = if (native != null) {
                                native.applyVideo(
                                    videoPath = item.path,
                                    posterPath = poster.absolutePath,
                                    volume = settings.volume,
                                    muted = !settings.audioEnabled,
                                    speed = if (speed <= 0f) 1f else speed,
                                    paused = settings.disabled || speed <= 0f,
                                    preview = preview,
                                    isStale = { seq != applySeq.get() },
                                )
                            } else {
                                backend.applyVideo(
                                    videoPath = item.path,
                                    posterPath = poster.absolutePath,
                                    volume = settings.volume,
                                    muted = !settings.audioEnabled,
                                    speed = if (speed <= 0f) 1f else speed,
                                    paused = settings.disabled || speed <= 0f,
                                    isStale = { seq != applySeq.get() },
                                )
                            }
                            log("apply video ${item.name} -> $ok (${backend.name})")
                        }
                    }
                }
            }.onFailure { log("apply ${item.name} failed: ${it.message}") }
            // 桌面已经换成这张：屏保插件也要拿到同一张，进屏保不会停在上一次。
            // 临时预览不改屏保配置，避免预览期间屏保也被切走。
            if (seq == applySeq.get() && !preview) syncSaverConfig()
        }
    }

    private fun applyColorInternal(fill: ColorFill, preview: Boolean = false) {
        val seq = applySeq.incrementAndGet()
        applyExecutor.execute {
            if (seq != applySeq.get()) return@execute
            runCatching {
                val size = primarySize()
                val name = "color-${fill.hashCode()}-${size.width}x${size.height}.png"
                val target = paths.renderDir.resolve(name).toFile()
                // 同一份色彩已经渲染过就直接复用，拖动后重复「应用」不再重画整张 PNG
                val rendered = if (target.isFile && target.length() > 0) {
                    target
                } else {
                    ColorRenderer.writePng(fill, size.width, size.height, target)
                }
                if (rendered == null) {
                    log("render color failed")
                    return@runCatching
                }
                if (seq != applySeq.get()) return@runCatching
                val native = backend as? MacWallpaperBackend
                val ok = if (native != null) {
                    native.applyImage(rendered.absolutePath, preview) { seq != applySeq.get() }
                } else {
                    backend.applyImage(rendered.absolutePath)
                }
                log("apply color ${fill.summary()} -> $ok (${backend.name})")
            }.onFailure { log("apply color failed: ${it.message}") }
            if (seq == applySeq.get() && !preview) syncSaverConfig()
        }
    }

    /**
     * 让 `saver.json` 跟当前壁纸一致。
     *
     * 屏保插件在独立进程里启动，读不到设置数据库，只能靠这份文件知道该显示什么。
     * 开关关闭或壁纸禁用时删掉文件，插件会退回黑屏而不是继续显示旧壁纸。
     */
    private fun syncSaverConfig() {
        val settings = settingsStore.load()
        if (!settings.screensaverWallpaper || settings.disabled) {
            clearSaverConfig()
            return
        }
        when (settings.currentSource) {
            WallpaperSource.COLOR -> {
                saverVideoPath = null
                writeSaverConfig(SaverConfig.forColor(settings.colorFill))
            }

            WallpaperSource.LIBRARY -> {
                val item = currentLibraryItem(settings.currentWallpaperId)
                if (item == null) {
                    clearSaverConfig()
                } else {
                    // 定时同步视频进度用：图片 / 不支持的视频格式都不需要
                    saverVideoPath = item
                        .takeIf { it.type == WallpaperType.VIDEO && MacAvVideo.supports(it.path) }
                        ?.path
                    syncSaverConfig(settings, item)
                }
            }
        }
    }

    private fun syncSaverConfig(settings: Settings, item: WallpaperItem) {
        val config = when (item.type) {
            WallpaperType.IMAGE -> SaverConfig.forImage(item.path)
            WallpaperType.VIDEO -> videoSaverConfig(settings, item) ?: return
        }
        writeSaverConfig(config)
    }

    /**
     * 视频壁纸的屏保配置。
     *
     * 桌面层只对 AVFoundation 支持的容器播放视频；MKV / WebM / AVI 会退回静态封面，
     * 屏保插件同样打不开这些文件，所以这里也把封面交给它，避免黑屏。
     */
    private fun videoSaverConfig(settings: Settings, item: WallpaperItem): SaverConfig? {
        if (!MacAvVideo.supports(item.path)) {
            val poster = saverPoster(item) ?: return null
            return SaverConfig.forImage(poster)
        }
        // 正在播的就是这个文件时，带上桌面当前进度；还没开始播时从 0 开始
        val position = (backend as? MacWallpaperBackend)?.videoPositionSeconds(item.path) ?: 0.0
        return SaverConfig.forVideo(item.path, position, settings.audioEnabled)
    }

    /** 屏保只需要视频封面时，优先用导入阶段已经缓存的 PNG。 */
    private fun saverPoster(item: WallpaperItem): String? {
        val cached = paths.renderDir.resolve("posters/${item.id}.png").toFile()
        if (cached.isFile && cached.length() > 0) return cached.absolutePath
        return ensureVideoPoster(item)?.absolutePath
    }

    /** 定时同步视频进度；图片 / 色彩不需要每次重写。 */
    private fun syncSaverVideoPosition() {
        val path = saverVideoPath ?: return
        val settings = settingsStore.load()
        if (!settings.screensaverWallpaper || settings.disabled) {
            saverVideoPath = null
            return
        }
        if (settings.currentSource != WallpaperSource.LIBRARY) {
            saverVideoPath = null
            return
        }
        val item = currentLibraryItem(settings.currentWallpaperId)
        if (item == null || item.type != WallpaperType.VIDEO || item.path != path) {
            saverVideoPath = null
            return
        }
        videoSaverConfig(settings, item)?.let(::writeSaverConfig)
    }

    private fun writeSaverConfig(config: SaverConfig) {
        synchronized(saverLock) {
            // 落盘前再看一次设置：关闭开关 / 禁用壁纸的同时，定时同步可能刚好
            // 算好了一份旧配置，不能让它把刚删掉的文件又写回来
            val settings = settingsStore.load()
            if (!settings.screensaverWallpaper || settings.disabled) return
            MacScreenSaver.writeConfig(paths, config)
        }
    }

    private fun clearSaverConfig() {
        saverVideoPath = null
        synchronized(saverLock) { MacScreenSaver.clearConfig(paths) }
    }

    /** 视频壁纸的静态封面；导入时已经预生成，这里通常直接命中缓存。 */
    private fun ensureVideoPoster(item: WallpaperItem): File? = VideoPoster.ensure(paths, item)

    private fun currentLibraryItem(id: String?): WallpaperItem? {
        if (id == null) return null
        return libraryStore.load().items.firstOrNull { it.id == id }
    }

    private fun primarySize(): java.awt.Dimension {
        val bounds = runCatching {
            GraphicsEnvironment.getLocalGraphicsEnvironment()
                .screenDevices
                .map { it.defaultConfiguration.bounds }
        }.getOrElse { emptyList() }
        if (bounds.isEmpty()) return java.awt.Dimension(2560, 1440)
        val width = bounds.maxOf { it.width }
        val height = bounds.maxOf { it.height }
        return java.awt.Dimension(width, height)
    }

    private fun log(message: String) {
        println("[Lucerna] $message")
    }

    private companion object {
        /** 视频壁纸每隔这么久把播放位置写给屏保插件，进入屏保后从接近的位置继续。 */
        const val SAVER_POSITION_SYNC_MS = 3_000L
    }
}
