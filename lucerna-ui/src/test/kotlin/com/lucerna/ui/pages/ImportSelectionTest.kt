package com.lucerna.ui.pages

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe


/** 导入页按 macOS Finder 的规则处理普通点击 / Shift / Command。 */
class ImportSelectionTest : FunSpec({
    val files = listOf("/a.jpg", "/b.jpg", "/c.jpg", "/d.jpg", "/e.jpg")

    test("普通点击只选中一项并把锚点移到它上面") {
        val result = applyFileSelection(
            current = setOf("/a.jpg", "/b.jpg"),
            anchor = "/a.jpg",
            visibleFiles = files,
            clicked = "/c.jpg",
            mode = FileSelectionMode.REPLACE,
        )

        (result.selected) shouldBe (setOf("/c.jpg"))
        (result.anchor) shouldBe ("/c.jpg")
    }

    test("Shift 从锚点向后扩展范围") {
        val result = applyFileSelection(
            current = setOf("/b.jpg"),
            anchor = "/b.jpg",
            visibleFiles = files,
            clicked = "/d.jpg",
            mode = FileSelectionMode.EXTEND,
        )

        (result.selected) shouldBe (setOf("/b.jpg", "/c.jpg", "/d.jpg"))
        // 锚点不跟着点击移动，继续 Shift 仍从原锚点扩展
        (result.anchor) shouldBe ("/b.jpg")
    }

    test("Shift 从锚点向前扩展范围") {
        val result = applyFileSelection(
            current = setOf("/d.jpg"),
            anchor = "/d.jpg",
            visibleFiles = files,
            clicked = "/b.jpg",
            mode = FileSelectionMode.EXTEND,
        )

        (result.selected) shouldBe (setOf("/b.jpg", "/c.jpg", "/d.jpg"))
        (result.anchor) shouldBe ("/d.jpg")
    }

    test("Command 在多选结果上切换单项") {
        val added = applyFileSelection(
            current = setOf("/a.jpg", "/b.jpg"),
            anchor = "/b.jpg",
            visibleFiles = files,
            clicked = "/c.jpg",
            mode = FileSelectionMode.TOGGLE,
        )
        (added.selected) shouldBe (setOf("/a.jpg", "/b.jpg", "/c.jpg"))
        (added.anchor) shouldBe ("/c.jpg")

        val removed = applyFileSelection(
            current = added.selected,
            anchor = added.anchor,
            visibleFiles = files,
            clicked = "/c.jpg",
            mode = FileSelectionMode.TOGGLE,
        )
        (removed.selected) shouldBe (setOf("/a.jpg", "/b.jpg"))
        (removed.anchor) shouldBe ("/c.jpg")
    }

    test("没有锚点时 Shift 退化成单选") {
        val result = applyFileSelection(
            current = emptySet(),
            anchor = null,
            visibleFiles = files,
            clicked = "/b.jpg",
            mode = FileSelectionMode.EXTEND,
        )

        (result.selected) shouldBe (setOf("/b.jpg"))
        (result.anchor) shouldBe ("/b.jpg")
    }

    test("Command 跨选之后 Shift 继续扩展会保留之前的选择") {
        val plain = applyFileSelection(
            current = emptySet(),
            anchor = null,
            visibleFiles = files,
            clicked = "/a.jpg",
            mode = FileSelectionMode.REPLACE,
        )
        // Command 跨过 b 选中 c
        val toggled = applyFileSelection(
            current = plain.selected,
            anchor = plain.anchor,
            visibleFiles = files,
            clicked = "/c.jpg",
            mode = FileSelectionMode.TOGGLE,
            base = plain.base,
        )
        // 再 Shift 往下多选：a 不能被清掉，跨过去的 b 也不能被带进来
        val extended = applyFileSelection(
            current = toggled.selected,
            anchor = toggled.anchor,
            visibleFiles = files,
            clicked = "/e.jpg",
            mode = FileSelectionMode.EXTEND,
            base = toggled.base,
        )

        (extended.selected) shouldBe (setOf("/a.jpg", "/c.jpg", "/d.jpg", "/e.jpg"))
        (extended.anchor) shouldBe ("/c.jpg")
        (extended.base) shouldBe (setOf("/a.jpg", "/c.jpg"))
    }

    test("Shift 往回缩范围时上一次扩展的末端会取消") {
        val base = setOf("/a.jpg", "/c.jpg")
        val extended = applyFileSelection(
            current = base + listOf("/c.jpg", "/d.jpg", "/e.jpg"),
            anchor = "/c.jpg",
            visibleFiles = files,
            clicked = "/e.jpg",
            mode = FileSelectionMode.EXTEND,
            base = base,
        )

        val shrunk = applyFileSelection(
            current = extended.selected,
            anchor = extended.anchor,
            visibleFiles = files,
            clicked = "/d.jpg",
            mode = FileSelectionMode.EXTEND,
            base = extended.base,
        )

        (shrunk.selected) shouldBe (setOf("/a.jpg", "/c.jpg", "/d.jpg"))
    }
})
