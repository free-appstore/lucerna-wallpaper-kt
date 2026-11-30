package com.lucerna.core.util

/**
 * 进程实际占用的物理内存（RSS）。
 *
 * 之前用 JVM 的 `totalMemory - freeMemory`，只能看到 Java 堆，会把 mpv / AVFoundation /
 * Skia 等 native 内存漏掉。面板里的「内存」应该看整个进程的 RSS。
 */
object MemoryStats {

    fun usedMegabytes(): Long = when {
        isWindows() -> windowsWorkingSetBytes()?.let { it / MEGABYTE } ?: jvmUsedMegabytes()
        else -> psRssKilobytes()?.let { it / 1024L } ?: jvmUsedMegabytes()
    }

    /** macOS / Linux 的 `ps -o rss=` 都以 KB 输出。 */
    private fun psRssKilobytes(): Long? = runCatching {
        val pid = ProcessHandle.current().pid().toString()
        val output = ProcessBuilder("ps", "-o", "rss=", "-p", pid)
            .redirectErrorStream(true)
            .start()
            .inputStream
            .bufferedReader()
            .use { it.readText() }
            .trim()
        output.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.toLongOrNull()
    }.getOrNull()

    private fun windowsWorkingSetBytes(): Long? = runCatching {
        val pid = ProcessHandle.current().pid().toString()
        val output = ProcessBuilder(
            "powershell",
            "-NoProfile",
            "-Command",
            "(Get-Process -Id $pid).WorkingSet64",
        )
            .redirectErrorStream(true)
            .start()
            .inputStream
            .bufferedReader()
            .use { it.readText() }
            .trim()
        output.lineSequence().lastOrNull { it.isNotBlank() }?.trim()?.toLongOrNull()
    }.getOrNull()

    /** 命令不可用时的兜底：至少还能看到 JVM 堆。 */
    private fun jvmUsedMegabytes(): Long {
        val runtime = Runtime.getRuntime()
        return (runtime.totalMemory() - runtime.freeMemory()) / MEGABYTE
    }

    private fun isWindows(): Boolean =
        System.getProperty("os.name").orEmpty().lowercase().contains("win")

    private const val MEGABYTE = 1024L * 1024L
}
