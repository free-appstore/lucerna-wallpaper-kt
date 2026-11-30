package com.lucerna.app

import com.lucerna.core.model.LibraryData
import com.lucerna.core.model.SaverConfig
import com.lucerna.core.model.Settings
import com.lucerna.core.model.WallpaperItem
import com.lucerna.core.model.WallpaperSource
import com.lucerna.core.model.WallpaperType
import com.lucerna.core.paths.AppPaths
import com.lucerna.core.platform.DesktopOs
import com.lucerna.core.platform.WallpaperBackend
import com.lucerna.core.store.LibraryStore
import com.lucerna.core.store.SettingsStore
import org.junit.Assume.assumeTrue
import java.nio.file.Files
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 设置里的「进入屏保时保留当前壁纸」最终要落到屏保插件读取的 `saver.json`。
 * 这里用假后端走一遍启动恢复流程，确认图片壁纸会被写给插件。
 */
class AppControllerSaverTest {

    @Test
    fun `启动恢复图片壁纸时写入屏保配置`() {
        // 屏保插件只在 macOS 上存在
        assumeTrue(DesktopOs.current == DesktopOs.MACOS)
        val root = Files.createTempDirectory("lucerna-saver-app-test")
        val item = WallpaperItem(
            id = "wall-1",
            name = "wall",
            type = WallpaperType.IMAGE,
            path = "/tmp/wall-1.png",
        )
        val settings = Settings(
            currentWallpaperId = item.id,
            currentSource = WallpaperSource.LIBRARY,
            screensaverWallpaper = true,
        )
        val controller = AppController(
            paths = AppPaths(root),
            settingsStore = MemorySettingsStore(settings),
            libraryStore = MemoryLibraryStore(LibraryData(listOf(item))),
            backend = RecordingBackend(),
            onQuit = {},
        )
        try {
            controller.restoreOnLaunch()

            val saverFile = AppPaths(root).saverFile
            assertTrue(waitForFile(saverFile.toFile()), "saver.json was not written")
            val config = SaverConfig.decode(saverFile.readText())
            assertEquals(item.path, config?.image)
        } finally {
            controller.shutdown()
            root.toFile().deleteRecursively()
        }
    }

    private fun waitForFile(file: java.io.File, timeoutMs: Long = 3_000): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (file.isFile && file.length() > 0) return true
            Thread.sleep(20)
        }
        return file.isFile && file.length() > 0
    }

    private class RecordingBackend : WallpaperBackend {
        override val name = "test"

        @Volatile
        var lastImage: String? = null

        override fun applyImage(path: String): Boolean {
            lastImage = path
            return true
        }
    }

    private class MemorySettingsStore(private var value: Settings) : SettingsStore {
        override fun load(): Settings = value

        override fun save(settings: Settings) {
            value = settings
        }
    }

    private class MemoryLibraryStore(private var value: LibraryData) : LibraryStore {
        override fun load(): LibraryData = value

        override fun save(data: LibraryData) {
            value = data
        }

        override fun add(items: List<WallpaperItem>): LibraryData {
            value = LibraryData((items + value.items).distinctBy { it.id })
            return value
        }

        override fun remove(id: String): LibraryData {
            value = LibraryData(value.items.filterNot { it.id == id })
            return value
        }
    }
}
