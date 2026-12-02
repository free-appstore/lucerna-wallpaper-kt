package com.lucerna.app.platform

import com.lucerna.app.SingleInstance
import com.lucerna.core.media.VideoPoster
import com.lucerna.core.model.ColorFill
import com.lucerna.core.model.ColorKind
import com.lucerna.core.model.Rgb
import com.lucerna.core.model.WallpaperType
import com.lucerna.core.paths.AppPaths
import com.lucerna.core.platform.DesktopOs
import com.lucerna.core.render.ColorRenderer
import com.lucerna.db.LucernaDb
import java.io.File

/**
 * 全屏 Space 回归冒烟测试。
 *
 * 复现路径：进入全屏 Space -> 应用一张测试壁纸 -> 切回桌面 Space -> 开关调度中心。
 * 每一步都要求桌面壁纸层的窗口真的在屏幕上（而不是 `isVisible=true` 却已被移出 Space）。
 *
 * 会切换用户的 Space 并短暂换壁纸，结束后恢复壁纸、系统壁纸和原始 Space。
 * 需要辅助功能权限（用 osascript 发送 Ctrl+方向键 / 调度中心快捷键）。
 */
object WallpaperSpaceSmoke {

    private const val SPACE_WAIT_MS = 1500L
    private const val LAYER_WAIT_MS = 2200L

    fun run(): Boolean {
        if (DesktopOs.current != DesktopOs.MACOS) {
            println("[Lucerna] smoke spaces: only macOS")
            return false
        }
        if (!SingleInstance.acquire(AppPaths.system())) {
            println("[Lucerna] smoke spaces: Lucerna is running; quit it first")
            return false
        }

        val paths = AppPaths.system().also { it.ensure() }
        val backend = PlatformWallpapers.create() as? MacWallpaperBackend
        if (backend == null) {
            println("[Lucerna] smoke spaces: macOS wallpaper backend unavailable")
            SingleInstance.release()
            return false
        }

        val screens = MacNative.screenCount()
        val level = MacNative.desktopLayerLevel()
        val originalLayer = backend.layerImagePath
        val originalScreens = (0 until screens).map { MacNative.desktopImagePath(it) }
        val storeBackup = MacWallpaperStore.snapshot()
        val test = render(paths)
        if (test == null) {
            println("[Lucerna] smoke spaces: test image render failed")
            SingleInstance.release()
            return false
        }
        val video = runCatching {
            LucernaDb.open(paths).use { db ->
                db.libraryStore.load().items.firstOrNull { it.type == WallpaperType.VIDEO }
                    ?.let { item -> item to VideoPoster.ensure(paths, item) }
            }
        }.getOrNull()

        var stepsRight = 0
        var returned = false
        var missionControlOpen = false
        var success = false
        try {
            if (MacFullscreenDetector.fullscreenScreens().isNotEmpty()) {
                println("[Lucerna] smoke spaces: start from a normal desktop Space")
                return false
            }

            // 向右找第一个全屏 Space；记录走了几步，结束时向左原路返回
            while (stepsRight < 4) {
                if (!pressKey(124, control = true)) {
                    println("[Lucerna] smoke spaces: cannot send Ctrl+Right (accessibility permission?)")
                    return false
                }
                stepsRight++
                Thread.sleep(SPACE_WAIT_MS)
                if (MacFullscreenDetector.fullscreenScreens().isNotEmpty()) break
            }

            val fullscreen = MacFullscreenDetector.fullscreenScreens()
            if (fullscreen.isEmpty()) {
                println("[Lucerna] smoke spaces: no fullscreen Space found")
                return false
            }
            println("[Lucerna] smoke spaces: found fullscreen after $stepsRight right step(s)")

            // 关键：在全屏 Space 里应用壁纸
            val applied = backend.applyImage(test.absolutePath)
            Thread.sleep(LAYER_WAIT_MS)
            val onFullscreen = layerOnScreen(level)
            val activeFullscreen = backend.layerActive
            val windowsFullscreen = backend.layerWindowCount
            println(
                "[Lucerna] smoke spaces fullscreen: applied=$applied active=$activeFullscreen " +
                    "windows=$windowsFullscreen onscreen=$onFullscreen/$screens",
            )

            // 回到原桌面 Space
            repeat(stepsRight) {
                if (pressKey(123, control = true)) Thread.sleep(SPACE_WAIT_MS)
            }
            returned = true
            Thread.sleep(LAYER_WAIT_MS)
            val onDesktop = layerOnScreen(level)
            val activeDesktop = backend.layerActive
            val imageDesktop = backend.layerImagePath
            println(
                "[Lucerna] smoke spaces desktop: active=$activeDesktop onscreen=$onDesktop/$screens " +
                    "image=${imageDesktop?.let { File(it).name }}",
            )

            // 开关一次调度中心
            if (pressKey(126, control = true)) {
                missionControlOpen = true
                Thread.sleep(1500)
                if (pressKey(53)) {
                    missionControlOpen = false
                    Thread.sleep(LAYER_WAIT_MS)
                }
            }
            Thread.sleep(600)
            val onMissionControl = layerOnScreen(level)
            val imageMissionControl = backend.layerImagePath
            println(
                "[Lucerna] smoke spaces mission-control: onscreen=$onMissionControl/$screens " +
                    "image=${imageMissionControl?.let { File(it).name }}",
            )

            val imageOk = applied &&
                activeFullscreen &&
                windowsFullscreen == screens &&
                onFullscreen == screens &&
                activeDesktop &&
                onDesktop == screens &&
                imageDesktop != null &&
                samePath(imageDesktop, test.absolutePath) &&
                onMissionControl == screens &&
                imageMissionControl != null &&
                samePath(imageMissionControl, test.absolutePath)

            var videoOk = true
            if (video != null) {
                val [item, poster] = video
                if (poster == null) {
                    println("[Lucerna] smoke spaces: video poster unavailable, skip video round")
                } else {
                    returned = false
                    repeat(stepsRight) {
                        if (pressKey(124, control = true)) Thread.sleep(SPACE_WAIT_MS)
                    }
                    val videoApplied = backend.applyVideo(
                        videoPath = item.path,
                        posterPath = poster.absolutePath,
                        volume = 0f,
                        muted = true,
                        speed = 1f,
                        paused = false,
                    )
                    Thread.sleep(LAYER_WAIT_MS)
                    val videoFull = layerOnScreen(level)
                    val videoActiveFull = backend.layerActive
                    repeat(stepsRight) {
                        if (pressKey(123, control = true)) Thread.sleep(SPACE_WAIT_MS)
                    }
                    returned = true
                    Thread.sleep(LAYER_WAIT_MS)
                    val videoDesktop = layerOnScreen(level)
                    val videoActiveDesktop = backend.layerActive
                    if (pressKey(126, control = true)) {
                        missionControlOpen = true
                        Thread.sleep(1500)
                        if (pressKey(53)) {
                            missionControlOpen = false
                            Thread.sleep(LAYER_WAIT_MS)
                        }
                    }
                    Thread.sleep(600)
                    val videoMission = layerOnScreen(level)
                    println(
                        "[Lucerna] smoke spaces video: applied=$videoApplied " +
                            "fullscreen=$videoFull/$screens active=$videoActiveFull " +
                            "desktop=$videoDesktop/$screens active=$videoActiveDesktop " +
                            "mission-control=$videoMission/$screens",
                    )
                    videoOk = videoApplied &&
                        videoActiveFull &&
                        videoFull == screens &&
                        videoActiveDesktop &&
                        videoDesktop == screens &&
                        videoMission == screens
                }
            } else {
                println("[Lucerna] smoke spaces: no library video, skip video round")
            }
            success = imageOk && videoOk
        } catch (error: Exception) {
            println("[Lucerna] smoke spaces failed: ${error.message}")
        } finally {
            if (missionControlOpen) runCatching { pressKey(53) }
            if (!returned && stepsRight > 0) {
                repeat(stepsRight) {
                    runCatching { pressKey(123, control = true) }
                    Thread.sleep(300)
                }
            }
            runCatching { backend.awaitStoreSync() }
            originalLayer?.let { runCatching { backend.applyImage(it) } }
            runCatching { backend.awaitStoreSync() }
            originalScreens.forEachIndexed { index, image ->
                if (image != null) runCatching { MacNative.applyDesktopImageToScreen(index, image) }
            }
            storeBackup?.let { runCatching { MacWallpaperStore.restore(it) } }
            SingleInstance.release()
        }

        println("[Lucerna] SMOKE_SPACES ${if (success) "PASS" else "FAIL"}")
        return success
    }

    private fun layerOnScreen(level: Int): Int =
        MacFullscreenDetector.ownWindows().count { it.level == level && it.onScreen }

    private fun render(paths: AppPaths): File? {
        val target = paths.renderDir.resolve("smoke-spaces.png").toFile()
        val fill = ColorFill(
            kind = ColorKind.STEPS,
            colors = listOf(Rgb(0.10f, 0.55f, 0.95f), Rgb(0.95f, 0.45f, 0.10f)),
            angle = 45f,
            steps = 6,
        )
        return ColorRenderer.writePng(fill, 1600, 900, target)
    }

    private fun pressKey(code: Int, control: Boolean = false): Boolean = runCatching {
        val script = buildString {
            append("tell application \"System Events\" to key code ")
            append(code)
            if (control) append(" using control down")
        }
        ProcessBuilder("/usr/bin/osascript", "-e", script)
            .redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .start()
            .waitFor() == 0
    }.getOrElse { false }

    private fun samePath(a: String, b: String): Boolean =
        runCatching { File(a).canonicalPath == File(b).canonicalPath }.getOrElse { a == b }
}
