package com.lucerna.ui.i18n

import com.lucerna.core.model.Language
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class StringsTest {

    @Test
    fun `所有 key 都有中英文文案且没有重复`() {
        assertEquals(TranslationKeys.ALL.size, TranslationKeys.ALL.distinct().size)
        val zh = Strings.builtIn(Language.ZH)
        val en = Strings.builtIn(Language.EN)
        TranslationKeys.ALL.forEach { key ->
            val zhText = zh[key]
            val enText = en[key]
            assertTrue(zhText != null, "缺少中文文案：$key")
            assertTrue(enText != null, "缺少英文文案：$key")
            assertNotEquals(key, zhText, "中文文案不能直接等于 key：$key")
            assertNotEquals(key, enText, "英文文案不能直接等于 key：$key")
        }
    }

    @Test
    fun `占位符使用大写下划线并能在 key 右侧查询到`() {
        assertEquals(listOf("MEMORY_SIZE"), Strings.placeholdersFor(TranslationKeys.PANEL_SUBTITLE))
        assertEquals(listOf("COUNT", "STEPS"), Strings.placeholdersFor(TranslationKeys.COLOR_SUMMARY_STEPS))
        assertEquals(
            listOf("COUNT", "ANGLE", "STEPS"),
            Strings.placeholdersFor(TranslationKeys.COLOR_CARD_META_STEPS),
        )
        assertTrue(Strings.placeholdersFor(TranslationKeys.TAB_MINE).isEmpty())

        val anyPlaceholder = Regex("\\{([^{}]*)\\}")
        val validName = Regex("^[A-Z][A-Z0-9_]*$")
        (Strings.builtIn(Language.ZH).values + Strings.builtIn(Language.EN).values).forEach { template ->
            anyPlaceholder.findAll(template).forEach { match ->
                assertTrue(
                    validName.matches(match.groupValues[1]),
                    "占位符必须是大写 + 下划线：${match.value}",
                )
            }
        }
    }

    @Test
    fun `内存大小自适应 MB 和 GB`() {
        val zh = Strings(Language.ZH)
        assertTrue(zh.panelSubtitle(100).contains("100MB"))
        assertTrue(zh.panelSubtitle(1000).contains("1000MB"))
        assertTrue(zh.panelSubtitle(1024).contains("1GB"))
        assertTrue(zh.panelSubtitle(1229).contains("1.2GB"))
        assertTrue(zh.panelSubtitle(2048).contains("2GB"))
        // 模板里不再固定写死 MB
        assertTrue(!zh.panelSubtitle(1229).contains("MB"))
        val en = Strings(Language.EN)
        assertTrue(en.panelSubtitle(1229).contains("1.2GB"))
    }

    @Test
    fun `旧自定义语言里的小写占位符仍然能格式化`() {
        val custom = com.lucerna.core.model.CustomLanguage(
            id = "legacy",
            name = "Legacy",
            base = Language.EN,
            translations = mapOf(TranslationKeys.APPLIED to "Applied {name}"),
        )
        val strings = Strings(Language.EN, custom)
        assertEquals("Applied wallpaper", strings.applied("wallpaper"))
    }

    @Test
    fun `自定义语言缺失的 key 回退到英文`() {
        val custom = com.lucerna.core.model.CustomLanguage(
            id = "custom-zh",
            name = "测试",
            base = Language.ZH,
            translations = mapOf(TranslationKeys.TAB_MINE to "首页"),
        )
        val strings = Strings(Language.ZH, custom)
        assertEquals("首页", strings.tabLabel(com.lucerna.ui.state.PanelTab.MINE))
        // 缺失 key 用英文，而不是创建时的中文
        assertEquals("Color", strings.tabLabel(com.lucerna.ui.state.PanelTab.COLOR))
    }

    @Test
    fun `自定义语言只覆盖保存的 key，其余回退到 base`() {
        val custom = com.lucerna.core.model.CustomLanguage(
            id = "custom-1",
            name = "测试",
            base = Language.EN,
            translations = mapOf(TranslationKeys.TAB_MINE to "Home"),
        )
        val strings = Strings(Language.EN, custom)
        assertEquals("Home", strings.tabLabel(com.lucerna.ui.state.PanelTab.MINE))
        assertEquals("Color", strings.tabLabel(com.lucerna.ui.state.PanelTab.COLOR))
    }
}
