package com.lucerna.app.platform

import com.lucerna.core.model.SaverConfig
import com.lucerna.core.paths.AppPaths
import com.lucerna.core.platform.DesktopOs
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * 和系统里的 `Lucerna.saver` 屏保插件协作。
 *
 * 屏保运行在独立的系统进程里，拿不到 App 的状态：App 把当前壁纸写进
 * `saver.json`，插件启动时读出来继续显示 / 播放，所以进入屏保不会变成黑屏，
 * 也不会停在上一张旧壁纸。
 *
 * 配置只在「进入屏保时保留当前壁纸」打开时写入；关闭时删掉，插件按自己的
 * 兜底逻辑显示黑屏。
 */
internal object MacScreenSaver {

    private const val BUNDLE_NAME = "Lucerna.saver"
    private const val MODULE_NAME = "Lucerna"
    private const val SAVER_FILE_NAME = "saver.json"

    private val bundleDir: File
        get() = File(System.getProperty("user.home"), "Library/Screen Savers/$BUNDLE_NAME")

    private val bundleExecutable: File
        get() = File(bundleDir, "Contents/MacOS/LucernaSaver")

    fun isSupported(): Boolean = DesktopOs.current == DesktopOs.MACOS

    /** 插件是否已经装进 `~/Library/Screen Savers`。 */
    fun isInstalled(): Boolean = isSupported() && bundleExecutable.isFile

    /**
     * 原子写配置：插件随时可能启动，不能让它读到半截 JSON。
     *
     * 先写临时文件再改名；系统不支持原子改名时退回普通替换。
     */
    fun writeConfig(paths: AppPaths, config: SaverConfig): Boolean {
        if (!isSupported()) return false
        return runCatching {
            val target = paths.saverFile
            Files.createDirectories(target.parent)
            val temp = tempFile(target)
            Files.writeString(temp, SaverConfig.encode(config))
            runCatching {
                Files.move(
                    temp,
                    target,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            }.getOrElse {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING)
            }
            true
        }.getOrElse { error ->
            println("[Lucerna] cannot write $SAVER_FILE_NAME: ${error.message}")
            false
        }
    }

    /** 关闭屏保壁纸时删掉配置，避免插件继续显示上一张。 */
    fun clearConfig(paths: AppPaths) {
        if (!isSupported()) return
        runCatching { Files.deleteIfExists(paths.saverFile) }
    }

    /**
     * 打开开关时把已经安装的插件选中。
     *
     * 系统把当前屏保记在 `com.apple.screensaver` 的 moduleName / moduleDict 里，
     * 和设置面板点选时写的是同一组键。没安装时返回 false，配置仍会写好，
     * 等插件安装后即可生效。
     */
    fun selectIfInstalled(): Boolean {
        if (!isInstalled()) {
            println("[Lucerna] $BUNDLE_NAME is not installed; screensaver config is ready but not selected")
            return false
        }
        val path = bundleDir.absolutePath
        val named = defaultsWrite(
            "-currentHost", "write", "com.apple.screensaver",
            "moduleName", "-string", MODULE_NAME,
        )
        val dictionary = defaultsWrite(
            "-currentHost", "write", "com.apple.screensaver",
            "moduleDict", "-dict", "moduleName", MODULE_NAME, "path", path,
        )
        val selected = named && dictionary && isSelected()
        if (selected) println("[Lucerna] screen saver selected: $MODULE_NAME")
        return selected
    }

    /** 系统当前选中的屏保是不是 Lucerna。 */
    fun isSelected(): Boolean {
        if (!isSupported()) return false
        return runCatching {
            val process = ProcessBuilder(
                "/usr/bin/defaults", "-currentHost", "read",
                "com.apple.screensaver", "moduleName",
            ).redirectErrorStream(true).start()
            val text = process.inputStream.bufferedReader().use { it.readText() }
            process.waitFor() == 0 && text.contains("lucerna", ignoreCase = true)
        }.getOrElse { false }
    }

    private fun defaultsWrite(vararg args: String): Boolean = runCatching {
        ProcessBuilder("/usr/bin/defaults", *args)
            .redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .start()
            .waitFor() == 0
    }.getOrElse { false }

    private fun tempFile(target: Path): Path = target.resolveSibling("$SAVER_FILE_NAME.tmp")
}
