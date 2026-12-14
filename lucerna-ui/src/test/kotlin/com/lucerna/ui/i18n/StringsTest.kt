package com.lucerna.ui.i18n

import com.lucerna.core.model.Language
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.assertions.withClue

class StringsTest : FunSpec({
    test("所有 key 都有中英文文案且没有重复") {
        (TranslationKeys.ALL.distinct().size) shouldBe (TranslationKeys.ALL.size)
        val zh = Strings.builtIn(Language.ZH)
        val en = Strings.builtIn(Language.EN)
        TranslationKeys.ALL.forEach { key ->
            val zhText = zh[key]
            val enText = en[key]
            (zhText != null).shouldBe(true, "缺少中文文案：$key")
            (enText != null).shouldBe(true, "缺少英文文案：$key")
            withClue("中文文案不能直接等于 key：$key") { (zhText) shouldNotBe (key) }
            withClue("英文文案不能直接等于 key：$key") { (enText) shouldNotBe (key) }
        }
    }

    test("占位符使用大写下划线并能在 key 右侧查询到") {
        (Strings.placeholdersFor(TranslationKeys.PANEL_SUBTITLE)) shouldBe (listOf("MEMORY_SIZE"))
        (Strings.placeholdersFor(TranslationKeys.COLOR_SUMMARY_STEPS)) shouldBe (listOf("COUNT", "STEPS"))
        (Strings.placeholdersFor(TranslationKeys.COLOR_CARD_META_STEPS)) shouldBe (listOf("COUNT", "ANGLE", "STEPS"))
        (Strings.placeholdersFor(TranslationKeys.TAB_MINE).isEmpty()).shouldBe(true)

        val anyPlaceholder = Regex("\\{([^{}]*)\\}")
        val validName = Regex("^[A-Z][A-Z0-9_]*$")
        (Strings.builtIn(Language.ZH).values + Strings.builtIn(Language.EN).values).forEach { template ->
            anyPlaceholder.findAll(template).forEach { match ->
                (validName.matches(match.groupValues[1])).shouldBe(true, "占位符必须是大写 + 下划线：${match.value}")
            }
        }
    }

    test("内存大小自适应 MB 和 GB") {
        val zh = Strings(Language.ZH)
        (zh.panelSubtitle(100).contains("100MB")).shouldBe(true)
        (zh.panelSubtitle(1000).contains("1000MB")).shouldBe(true)
        (zh.panelSubtitle(1024).contains("1GB")).shouldBe(true)
        (zh.panelSubtitle(1229).contains("1.2GB")).shouldBe(true)
        (zh.panelSubtitle(2048).contains("2GB")).shouldBe(true)
        // 模板里不再固定写死 MB
        (!zh.panelSubtitle(1229).contains("MB")).shouldBe(true)
        val en = Strings(Language.EN)
        (en.panelSubtitle(1229).contains("1.2GB")).shouldBe(true)
    }

    test("旧自定义语言里的小写占位符仍然能格式化") {
        val custom = com.lucerna.core.model.CustomLanguage(
            id = "legacy",
            name = "Legacy",
            base = Language.EN,
            translations = mapOf(TranslationKeys.APPLIED to "Applied {name}"),
        )
        val strings = Strings(Language.EN, custom)
        (strings.applied("wallpaper")) shouldBe ("Applied wallpaper")
    }

    test("自定义语言缺失的 key 回退到英文") {
        val custom = com.lucerna.core.model.CustomLanguage(
            id = "custom-zh",
            name = "测试",
            base = Language.ZH,
            translations = mapOf(TranslationKeys.TAB_MINE to "首页"),
        )
        val strings = Strings(Language.ZH, custom)
        (strings.tabLabel(com.lucerna.ui.state.PanelTab.MINE)) shouldBe ("首页")
        // 缺失 key 用英文，而不是创建时的中文
        (strings.tabLabel(com.lucerna.ui.state.PanelTab.COLOR)) shouldBe ("Color")
    }

    test("自定义语言只覆盖保存的 key，其余回退到 base") {
        val custom = com.lucerna.core.model.CustomLanguage(
            id = "custom-1",
            name = "测试",
            base = Language.EN,
            translations = mapOf(TranslationKeys.TAB_MINE to "Home"),
        )
        val strings = Strings(Language.EN, custom)
        (strings.tabLabel(com.lucerna.ui.state.PanelTab.MINE)) shouldBe ("Home")
        (strings.tabLabel(com.lucerna.ui.state.PanelTab.COLOR)) shouldBe ("Color")
    }
})
