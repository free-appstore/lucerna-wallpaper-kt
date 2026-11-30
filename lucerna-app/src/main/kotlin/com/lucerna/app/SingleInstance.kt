package com.lucerna.app

import com.lucerna.core.paths.AppPaths
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.file.StandardOpenOption

/**
 * 同一时间只允许一个 Lucerna 实例。
 *
 * 多开会让每块屏幕多一套壁纸层 / 视频播放器：内存翻倍，窗口层级也会互相覆盖。
 * 用数据目录下的文件锁做单实例保护。
 */
internal object SingleInstance {
    private var channel: FileChannel? = null
    private var lock: FileLock? = null

    fun acquire(paths: AppPaths): Boolean {
        if (lock?.isValid == true) return true
        return runCatching {
            paths.ensure()
            val nextChannel = FileChannel.open(
                paths.root.resolve("lucerna.lock"),
                StandardOpenOption.CREATE,
                StandardOpenOption.WRITE,
            )
            val nextLock = nextChannel.tryLock()
            if (nextLock == null) {
                nextChannel.close()
                false
            } else {
                channel = nextChannel
                lock = nextLock
                true
            }
        }.getOrElse { false }
    }

    fun release() {
        runCatching { lock?.release() }
        runCatching { channel?.close() }
        lock = null
        channel = null
    }
}
