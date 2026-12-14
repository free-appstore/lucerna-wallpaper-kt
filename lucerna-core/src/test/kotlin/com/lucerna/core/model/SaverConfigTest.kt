package com.lucerna.core.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.nulls.shouldNotBeNull

/**
 * `saver.json` 是 App 和系统屏保插件（Rust 版 Lucerna.saver）之间的契约，
 * 字段名 / 字段有无都必须和插件里的 `SaverConfig` 对齐，否则插件解析失败会黑屏。
 */
class SaverConfigTest : FunSpec({
    fun fields(config: SaverConfig) =
        Json.parseToJsonElement(SaverConfig.encode(config)).jsonObject

    test("图片配置也写出 path time audio 三个必填字段") {
        val root = fields(SaverConfig.forImage("/tmp/wall.png"))

        // Rust 端这三个字段没有 serde(default)，缺一个整份配置都读不出来
        (root.containsKey("path")).shouldBe(true)
        (root.containsKey("time")).shouldBe(true)
        (root.containsKey("audio")).shouldBe(true)
        (root["path"]!!.jsonPrimitive.content) shouldBe ("")
        (root["time"]!!.jsonPrimitive.content) shouldBe ("0.0")
        (root["audio"]!!.jsonPrimitive.content) shouldBe ("false")
        (root["image"]!!.jsonPrimitive.content) shouldBe ("/tmp/wall.png")
        (root["fill"]) shouldBe (JsonNull)
    }

    test("视频配置带路径进度与声音开关") {
        val root = fields(SaverConfig.forVideo("/tmp/clip.mp4", 12.5, audio = true))

        (root["path"]!!.jsonPrimitive.content) shouldBe ("/tmp/clip.mp4")
        (root["time"]!!.jsonPrimitive.content) shouldBe ("12.5")
        (root["audio"]!!.jsonPrimitive.content) shouldBe ("true")
        (root["image"]) shouldBe (JsonNull)
        (root["fill"]) shouldBe (JsonNull)
    }

    test("色彩配置用插件认识的数组颜色与 snake_case 类型") {
        val fill = ColorFill(
            kind = ColorKind.STEPS,
            colors = listOf(Rgb(1f, 0f, 0f), Rgb(0f, 0f, 1f)),
            angle = 180f,
            steps = 6,
        )
        val root = fields(SaverConfig.forColor(fill))
        val encoded = (root["fill"]).shouldNotBeNull().jsonObject

        // Rust 的 ColorKind 用 snake_case 反序列化
        (encoded["kind"]!!.jsonPrimitive.content) shouldBe ("steps")
        (encoded["angle"]!!.jsonPrimitive.content) shouldBe ("180.0")
        (encoded["steps"]!!.jsonPrimitive.content) shouldBe ("6")

        // Rust 的 colors 是 Vec<[f64; 3]>，不是 {r,g,b} 对象
        val colors = encoded["colors"]!!.jsonArray
        (colors.size) shouldBe (2)
        (colors[0].jsonArray.size) shouldBe (3)
        (colors[0].jsonArray[0].jsonPrimitive.content) shouldBe ("1.0")
        (colors[0].jsonArray[1].jsonPrimitive.content) shouldBe ("0.0")
        (colors[0].jsonArray[2].jsonPrimitive.content) shouldBe ("0.0")
        (colors[1].jsonArray[2].jsonPrimitive.content) shouldBe ("1.0")
    }

    test("写出的配置可以读回") {
        val config = SaverConfig.forVideo("/tmp/clip.mp4", 3.25, audio = false)
        (SaverConfig.decode(SaverConfig.encode(config))) shouldBe (config)
    }
})
