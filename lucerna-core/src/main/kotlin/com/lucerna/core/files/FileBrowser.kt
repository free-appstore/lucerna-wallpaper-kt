package com.lucerna.core.files

import com.lucerna.core.media.MediaFormats
import com.lucerna.core.model.WallpaperType
import java.io.File

/** 导入页里的筛选条件；标签由界面按当前语言决定。 */
enum class ImportFilter {
    ALL,
    IMAGE,
    VIDEO,
}

/** 导入页的常用位置；标签由界面按当前语言决定。 */
enum class RootKind {
    HOME,
    PICTURES,
    MOVIES,
    DOWNLOADS,
    DESKTOP,
}

data class BrowseRoot(
    val kind: RootKind,
    val file: File,
)

/** 导入页文件列表的一行。 */
data class BrowserEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val size: Long,
    val type: WallpaperType?,
) {
    val file: File get() = File(path)
}

/** 纯文件系统操作，方便在后台线程调用与单元测试。 */
object FileBrowser {

    private const val ENTRY_LIMIT = 3000

    /** 目录里可能有几万个文件，按名字排序时不额外生成小写副本。 */
    private val NAME_ORDER = compareBy(String.CASE_INSENSITIVE_ORDER, File::getName)

    private val SIZE_UNITS = listOf("KB", "MB", "GB", "TB")

    /** 列出目录内容：文件夹在前，文件按名称排序，最多返回 [limit] 项。 */
    fun list(dir: File, filter: ImportFilter, limit: Int = ENTRY_LIMIT): List<BrowserEntry> {
        val children = dir.listFiles() ?: return emptyList()
        children.sortWith(NAME_ORDER)
        // 边遍历边判断上限：超出部分不必构造 BrowserEntry
        val result = ArrayList<BrowserEntry>(minOf(children.size, limit))
        for (child in children) {
            if (result.size >= limit) return result
            if (child.isHidden || !child.isDirectory) continue
            result += BrowserEntry(child.name, child.absolutePath, true, 0L, null)
        }
        for (child in children) {
            if (result.size >= limit) break
            if (child.isHidden || child.isDirectory) continue
            val type = MediaFormats.typeOf(child) ?: continue
            if (!filter.matches(type)) continue
            result += BrowserEntry(child.name, child.absolutePath, false, child.length(), type)
        }
        return result
    }

    private fun ImportFilter.matches(type: WallpaperType): Boolean = when (this) {
        ImportFilter.ALL -> true
        ImportFilter.IMAGE -> type == WallpaperType.IMAGE
        ImportFilter.VIDEO -> type == WallpaperType.VIDEO
    }

    /** 常用位置，只返回真实存在的目录。 */
    fun roots(): List<BrowseRoot> {
        val home = File(System.getProperty("user.home"))
        val candidates = listOf(
            RootKind.HOME to home,
            RootKind.PICTURES to File(home, "Pictures"),
            RootKind.MOVIES to File(home, "Movies"),
            RootKind.DOWNLOADS to File(home, "Downloads"),
            RootKind.DESKTOP to File(home, "Desktop"),
        )
        val roots = candidates.filter { it.second.isDirectory }.toMutableList()
        if (roots.none { it.second == home }) roots.add(0, RootKind.HOME to home)
        return roots.map { BrowseRoot(it.first, it.second) }
    }

    /** 上一级目录，已到根目录时返回自身。 */
    fun parentOf(dir: File): File = dir.parentFile ?: dir

    /** 人类可读的文件大小。 */
    fun humanSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        var value = bytes / 1024.0
        var index = 0
        while (value >= 1024 && index < SIZE_UNITS.lastIndex) {
            value /= 1024
            index++
        }
        return if (value >= 100) "${value.toInt()} ${SIZE_UNITS[index]}"
        else String.format(java.util.Locale.US, "%.1f %s", value, SIZE_UNITS[index])
    }
}
