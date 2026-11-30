package com.lucerna.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.io.File

/** 图库条目的媒体类型。 */
@Serializable
enum class WallpaperType {
    @SerialName("image")
    IMAGE,

    @SerialName("video")
    VIDEO,
}

/**
 * 导入到 Lucerna 图库的一条壁纸。
 *
 * [path] 指向图库目录里的副本，[thumbnail] 是缩略图文件。
 * 视频的 [thumbnailFrameMs] 非空表示缩略图已经生成（首帧为 0），启动时据此跳过重复抽帧。
 */
@Serializable
data class WallpaperItem(
    val id: String,
    val name: String,
    val type: WallpaperType,
    val path: String,
    val addedAt: Long = 0L,
    val width: Int? = null,
    val height: Int? = null,
    val thumbnail: String? = null,
    /** 视频缩略图取帧的时间点（首帧为 0）；图片或还没有缩略图时为 null。 */
    val thumbnailFrameMs: Long? = null,
    val durationSeconds: Int? = null,
) {
    val file: File get() = File(path)

    val exists: Boolean get() = file.isFile
}
