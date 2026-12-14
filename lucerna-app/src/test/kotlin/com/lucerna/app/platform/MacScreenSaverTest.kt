package com.lucerna.app.platform

import com.lucerna.core.model.SaverConfig
import com.lucerna.core.paths.AppPaths
import com.lucerna.core.platform.DesktopOs
import java.nio.file.Files
import kotlin.io.path.readText
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class MacScreenSaverTest : FunSpec({
    // 屏保插件只在 macOS 上存在；其他平台的测试机跳过
    test("配置原子写到数据目录的 saver json").config(enabled = DesktopOs.current == DesktopOs.MACOS) {
        val root = Files.createTempDirectory("lucerna-saver-test")
        try {
            val paths = AppPaths(root)

            val image = SaverConfig.forImage("/tmp/wall.png")
            (MacScreenSaver.writeConfig(paths, image)).shouldBe(true)
            (Files.isRegularFile(paths.saverFile)).shouldBe(true)
            (SaverConfig.decode(paths.saverFile.readText())) shouldBe (image)
            // 临时文件不能留在目录里
            (Files.exists(paths.saverFile.resolveSibling("saver.json.tmp"))).shouldBe(false)

            MacScreenSaver.clearConfig(paths)
            (Files.exists(paths.saverFile)).shouldBe(false)
        } finally {
            root.toFile().deleteRecursively()
        }
    }
})
