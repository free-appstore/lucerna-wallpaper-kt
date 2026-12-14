package com.lucerna.core.i18n

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull

class LanguageJsonTest : FunSpec({
    val known = setOf("TAB_MINE", "TAB_COLOR", "TAB_IMPORT")

    test("只合并 JSON 里存在且属于已知 key 的字符串值") {
        val current = mapOf(
            "TAB_MINE" to "Mine",
            "TAB_COLOR" to "Color",
            "TAB_IMPORT" to "Import",
        )
        val result = (LanguageJson.merge(
                current,
                """
                {
                  "TAB_MINE": "Home",
                  "TAB_COLOR": 42,
                  "UNKNOWN_KEY": "ignored",
                  "tab_import": "ignored"
                }
                """.trimIndent(),
                known,
            )).shouldNotBeNull()

        (result.values["TAB_MINE"]) shouldBe ("Home")
        // 非字符串值、未知 key、大小写不对的 key 都不修改
        (result.values["TAB_COLOR"]) shouldBe ("Color")
        (result.values["TAB_IMPORT"]) shouldBe ("Import")
        (result.imported) shouldBe (1)
    }

    test("缺失的 key 保持原值") {
        val current = mapOf("TAB_MINE" to "Mine", "TAB_COLOR" to "Color")
        val result = (LanguageJson.merge(current, """{"TAB_IMPORT": "Import"}""", known)).shouldNotBeNull()
        (result.values["TAB_MINE"]) shouldBe (current["TAB_MINE"])
        (result.values["TAB_COLOR"]) shouldBe (current["TAB_COLOR"])
        (result.values["TAB_IMPORT"]) shouldBe ("Import")
        (result.imported) shouldBe (1)
    }

    test("不是 JSON 对象时返回 null") {
        (LanguageJson.merge(emptyMap(), "[]", known)).shouldBeNull()
        (LanguageJson.merge(emptyMap(), "not json", known)).shouldBeNull()
    }

    test("导出保留全部 key") {
        val text = LanguageJson.encode(mapOf("TAB_MINE" to "Home", "TAB_COLOR" to "色"))
        val root = Json.parseToJsonElement(text).jsonObject
        (root.size) shouldBe (2)
        (root["TAB_MINE"]!!.jsonPrimitive.content) shouldBe ("Home")
        (root["TAB_COLOR"]!!.jsonPrimitive.content) shouldBe ("色")
    }
})
