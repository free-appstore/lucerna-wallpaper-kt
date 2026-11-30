package com.lucerna.core.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * `saver.json` 是 App 和系统屏保插件（Rust 版 Lucerna.saver）之间的契约，
 * 字段名 / 字段有无都必须和插件里的 `SaverConfig` 对齐，否则插件解析失败会黑屏。
 */
class SaverConfigTest {

    private fun fields(config: SaverConfig) =
        Json.parseToJsonElement(SaverConfig.encode(config)).jsonObject

    @Test
    fun `图片配置也写出 path time audio 三个必填字段`() {
        val root = fields(SaverConfig.forImage("/tmp/wall.png"))

        // Rust 端这三个字段没有 serde(default)，缺一个整份配置都读不出来
        assertTrue(root.containsKey("path"))
        assertTrue(root.containsKey("time"))
        assertTrue(root.containsKey("audio"))
        assertEquals("", root["path"]!!.jsonPrimitive.content)
        assertEquals("0.0", root["time"]!!.jsonPrimitive.content)
        assertEquals("false", root["audio"]!!.jsonPrimitive.content)
        assertEquals("/tmp/wall.png", root["image"]!!.jsonPrimitive.content)
        assertEquals(JsonNull, root["fill"])
    }

    @Test
    fun `视频配置带路径进度与声音开关`() {
        val root = fields(SaverConfig.forVideo("/tmp/clip.mp4", 12.5, audio = true))

        assertEquals("/tmp/clip.mp4", root["path"]!!.jsonPrimitive.content)
        assertEquals("12.5", root["time"]!!.jsonPrimitive.content)
        assertEquals("true", root["audio"]!!.jsonPrimitive.content)
        assertEquals(JsonNull, root["image"])
        assertEquals(JsonNull, root["fill"])
    }

    @Test
    fun `色彩配置用插件认识的数组颜色与 snake_case 类型`() {
        val fill = ColorFill(
            kind = ColorKind.STEPS,
            colors = listOf(Rgb(1f, 0f, 0f), Rgb(0f, 0f, 1f)),
            angle = 180f,
            steps = 6,
        )
        val root = fields(SaverConfig.forColor(fill))
        val encoded = assertNotNull(root["fill"]).jsonObject

        // Rust 的 ColorKind 用 snake_case 反序列化
        assertEquals("steps", encoded["kind"]!!.jsonPrimitive.content)
        assertEquals("180.0", encoded["angle"]!!.jsonPrimitive.content)
        assertEquals("6", encoded["steps"]!!.jsonPrimitive.content)

        // Rust 的 colors 是 Vec<[f64; 3]>，不是 {r,g,b} 对象
        val colors = encoded["colors"]!!.jsonArray
        assertEquals(2, colors.size)
        assertEquals(3, colors[0].jsonArray.size)
        assertEquals("1.0", colors[0].jsonArray[0].jsonPrimitive.content)
        assertEquals("0.0", colors[0].jsonArray[1].jsonPrimitive.content)
        assertEquals("0.0", colors[0].jsonArray[2].jsonPrimitive.content)
        assertEquals("1.0", colors[1].jsonArray[2].jsonPrimitive.content)
    }

    @Test
    fun `写出的配置可以读回`() {
        val config = SaverConfig.forVideo("/tmp/clip.mp4", 3.25, audio = false)
        assertEquals(config, SaverConfig.decode(SaverConfig.encode(config)))
    }
}
