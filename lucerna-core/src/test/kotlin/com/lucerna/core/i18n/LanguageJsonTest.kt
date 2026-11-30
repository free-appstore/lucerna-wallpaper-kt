package com.lucerna.core.i18n

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class LanguageJsonTest {

    private val known = setOf("TAB_MINE", "TAB_COLOR", "TAB_IMPORT")

    @Test
    fun `只合并 JSON 里存在且属于已知 key 的字符串值`() {
        val current = mapOf(
            "TAB_MINE" to "Mine",
            "TAB_COLOR" to "Color",
            "TAB_IMPORT" to "Import",
        )
        val result = assertNotNull(
            LanguageJson.merge(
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
            ),
        )

        assertEquals("Home", result.values["TAB_MINE"])
        // 非字符串值、未知 key、大小写不对的 key 都不修改
        assertEquals("Color", result.values["TAB_COLOR"])
        assertEquals("Import", result.values["TAB_IMPORT"])
        assertEquals(1, result.imported)
    }

    @Test
    fun `缺失的 key 保持原值`() {
        val current = mapOf("TAB_MINE" to "Mine", "TAB_COLOR" to "Color")
        val result = assertNotNull(
            LanguageJson.merge(current, """{"TAB_IMPORT": "Import"}""", known),
        )
        assertEquals(current["TAB_MINE"], result.values["TAB_MINE"])
        assertEquals(current["TAB_COLOR"], result.values["TAB_COLOR"])
        assertEquals("Import", result.values["TAB_IMPORT"])
        assertEquals(1, result.imported)
    }

    @Test
    fun `不是 JSON 对象时返回 null`() {
        assertNull(LanguageJson.merge(emptyMap(), "[]", known))
        assertNull(LanguageJson.merge(emptyMap(), "not json", known))
    }

    @Test
    fun `导出保留全部 key`() {
        val text = LanguageJson.encode(mapOf("TAB_MINE" to "Home", "TAB_COLOR" to "色"))
        val root = Json.parseToJsonElement(text).jsonObject
        assertEquals(2, root.size)
        assertEquals("Home", root["TAB_MINE"]!!.jsonPrimitive.content)
        assertEquals("色", root["TAB_COLOR"]!!.jsonPrimitive.content)
    }
}
