package com.lucerna.core.model

import kotlinx.serialization.Serializable

/**
 * 用户自定义的界面语言。
 *
 * [translations] 的 key 必须是大写字母 / 数字 / 下划线；值可以包含
 * `{name}` 这样的占位符。缺失的 key 回退到 [base] 对应的内置语言。
 *
 * 内置中文 / 英文不放在这里，它们不能删除，文案编译在程序里。
 */
@Serializable
data class CustomLanguage(
    val id: String,
    val name: String,
    val base: Language = Language.ZH,
    val translations: Map<String, String> = emptyMap(),
) {
    fun normalized(): CustomLanguage {
        val safeName = name.trim().take(MAX_NAME_LENGTH)
        val safeTranslations = translations
            .filterKeys { KEY_PATTERN.matches(it) }
            .filterValues { it.isNotBlank() }
        return copy(name = safeName, translations = safeTranslations)
    }

    companion object {
        /** key 只允许大写字母开头，后面跟大写字母、数字或下划线。 */
        val KEY_PATTERN = Regex("^[A-Z][A-Z0-9_]*$")

        const val MAX_NAME_LENGTH = 32
    }
}
