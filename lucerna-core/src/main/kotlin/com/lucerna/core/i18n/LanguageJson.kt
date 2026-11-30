package com.lucerna.core.i18n

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 自定义语言的导入 / 导出。
 *
 * 导入是**合并**语义：只读取 JSON 对象里存在、且属于 [knownKeys] 的字符串值，
 * 其它 key（拼错、未知、非字符串）和缺失的 key 都保持原值不变。
 */
object LanguageJson {

    private val json = Json { prettyPrint = true }

    data class ImportResult(
        val values: Map<String, String>,
        val imported: Int,
    )

    /** 解析失败（不是 JSON 对象）时返回 null。 */
    fun merge(
        current: Map<String, String>,
        text: String,
        knownKeys: Set<String>,
    ): ImportResult? {
        val root = runCatching { Json.parseToJsonElement(text) }.getOrNull() as? JsonObject
            ?: return null
        val values = current.toMutableMap()
        var imported = 0
        root.forEach { (key, element) ->
            if (key !in knownKeys) return@forEach
            val value = element as? JsonPrimitive ?: return@forEach
            if (!value.isString) return@forEach
            values[key] = value.content
            imported++
        }
        return ImportResult(values = values, imported = imported)
    }

    fun encode(values: Map<String, String>): String =
        json.encodeToString(
            JsonObject.serializer(),
            buildJsonObject {
                values.forEach { (key, value) -> put(key, value) }
            },
        )
}
