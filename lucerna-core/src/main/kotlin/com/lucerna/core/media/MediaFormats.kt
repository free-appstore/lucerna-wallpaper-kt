package com.lucerna.core.media

import com.lucerna.core.model.WallpaperType
import java.io.File
import javax.imageio.ImageIO

/** 支持的图片与视频扩展名，统一小写、不带点。 */
object MediaFormats {

    /**
     * 只列 Coil3（Skia）确实能解码的图片格式。
     *
     * 系统「预览」能打开 HEIC / HEIF / AVIF / TIFF，但 Skia 解不了，
     * 列出来只会得到破图或空白，所以这里不支持它们。
     */
    val IMAGE_EXTENSIONS: Set<String> = setOf(
        "jpg", "jpeg", "jfif", "png", "webp", "bmp", "gif",
    )

    /** 视频由 MediaMP 的 mpv / FFmpeg 解码，这些容器都能读。 */
    val VIDEO_EXTENSIONS: Set<String> = setOf(
        "mp4", "mov", "m4v", "mkv", "webm", "avi", "wmv", "flv", "ts", "m2ts", "mpg", "mpeg", "3gp",
    )

    fun extensionOf(file: File): String = file.name.substringAfterLast('.', "").lowercase()

    fun typeOf(file: File): WallpaperType? {
        val ext = extensionOf(file)
        return when {
            ext in IMAGE_EXTENSIONS -> WallpaperType.IMAGE
            ext in VIDEO_EXTENSIONS -> WallpaperType.VIDEO
            else -> null
        }
    }

    fun isSupported(file: File): Boolean = typeOf(file) != null

    /**
     * 只读图片文件头里的像素尺寸，不解码整张图；导入列表用它显示宽×高。
     * 视频或读不出来的文件返回 null（视频要启动播放器才知道尺寸，代价太大）。
     */
    fun imageSize(file: File): Pair<Int, Int>? = runCatching {
        ImageIO.createImageInputStream(file)?.use { stream ->
            val reader = ImageIO.getImageReaders(stream).asSequence().firstOrNull() ?: return@use null
            try {
                reader.input = stream
                val width = reader.getWidth(0)
                val height = reader.getHeight(0)
                if (width > 0 && height > 0) width to height else null
            } finally {
                reader.dispose()
            }
        }
    }.getOrNull()
}
