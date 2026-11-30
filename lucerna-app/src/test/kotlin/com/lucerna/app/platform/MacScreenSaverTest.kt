package com.lucerna.app.platform

import com.lucerna.core.model.SaverConfig
import com.lucerna.core.paths.AppPaths
import com.lucerna.core.platform.DesktopOs
import org.junit.Assume.assumeTrue
import java.nio.file.Files
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MacScreenSaverTest {

    @Test
    fun `配置原子写到数据目录的 saver json`() {
        // 屏保插件只在 macOS 上存在；其他平台的测试机跳过
        assumeTrue(DesktopOs.current == DesktopOs.MACOS)
        val root = Files.createTempDirectory("lucerna-saver-test")
        try {
            val paths = AppPaths(root)

            val image = SaverConfig.forImage("/tmp/wall.png")
            assertTrue(MacScreenSaver.writeConfig(paths, image))
            assertTrue(Files.isRegularFile(paths.saverFile))
            assertEquals(image, SaverConfig.decode(paths.saverFile.readText()))
            // 临时文件不能留在目录里
            assertFalse(Files.exists(paths.saverFile.resolveSibling("saver.json.tmp")))

            MacScreenSaver.clearConfig(paths)
            assertFalse(Files.exists(paths.saverFile))
        } finally {
            root.toFile().deleteRecursively()
        }
    }
}
