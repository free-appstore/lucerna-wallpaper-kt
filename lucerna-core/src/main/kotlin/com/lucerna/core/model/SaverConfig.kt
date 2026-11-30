package com.lucerna.core.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 屏保插件与 App 之间传递的「当前壁纸」。
 *
 * 屏保由系统在独立进程里加载，读不到 App 的内存状态，所以 App 把当前壁纸
 * 写进 `saver.json`：图片记文件路径，色彩记填充参数，视频记路径和播放位置。
 *
 * 字段名必须和 Rust 版 `Lucerna.saver` 里的 `SaverConfig` 完全一致。那边的
 * `path` / `time` / `audio` 没有 `#[serde(default)]`，**三个字段必须每次都写出来**，
 * 否则插件解析失败会直接黑屏。这里用 `encodeDefaults = true` 保证这一点。
 */
@Serializable
data class SaverConfig(
    /** 视频文件路径；空表示没有可播的视频。 */
    val path: String = "",
    /** 从壁纸停下的位置继续播（原视频的秒数）。 */
    val time: Double = 0.0,
    /** 是否播放声音，跟随设置里的音效开关。 */
    val audio: Boolean = false,
    /** 图片壁纸的源文件路径；插件按 AspectFill 铺满屏幕。 */
    val image: String? = null,
    /** 色彩壁纸的填充参数；插件按屏幕比例重绘渐变。 */
    val fill: SaverColorFill? = null,
) {
    companion object {
        private val json = Json {
            prettyPrint = true
            // 见类注释：Rust 端的 path / time / audio 没有默认值，必须写出全部字段
            encodeDefaults = true
        }

        fun forImage(path: String): SaverConfig = SaverConfig(image = path)

        fun forVideo(path: String, time: Double, audio: Boolean): SaverConfig =
            SaverConfig(path = path, time = time, audio = audio)

        fun forColor(fill: ColorFill): SaverConfig = SaverConfig(fill = SaverColorFill.from(fill))

        fun encode(config: SaverConfig): String = json.encodeToString(serializer(), config)

        /** 读回配置；文件损坏或格式不认识时返回 null（和插件一样退化成黑屏而不是崩溃）。 */
        fun decode(text: String): SaverConfig? =
            runCatching { json.decodeFromString(serializer(), text) }.getOrNull()
    }
}

/**
 * 色彩填充在屏保配置里的表示。
 *
 * 颜色写成 `[r, g, b]` 数组，而不是 Kotlin 的 `{r, g, b}` 对象：插件用
 * serde 按 `Vec<[f64; 3]>` 解析，格式不一致整份配置都会读不出来。
 * 插件不支持自定义色点位置，所以这里只带它认识的四个字段。
 */
@Serializable
data class SaverColorFill(
    /** `solid` / `gradient` / `steps`。 */
    val kind: ColorKind,
    val colors: List<List<Float>>,
    val angle: Float,
    val steps: Int,
) {
    companion object {
        fun from(fill: ColorFill): SaverColorFill {
            val normalized = fill.normalized()
            return SaverColorFill(
                kind = normalized.kind,
                colors = normalized.colors.map { listOf(it.r, it.g, it.b) },
                angle = normalized.angle,
                steps = normalized.steps,
            )
        }
    }
}
