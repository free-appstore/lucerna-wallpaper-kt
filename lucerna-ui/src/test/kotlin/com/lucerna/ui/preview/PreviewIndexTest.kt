package com.lucerna.ui.preview

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe


/** 预览窗口左侧缩略图列表的循环切换。 */
class PreviewIndexTest : FunSpec({
    test("向下越过最后一项回到第一项") {
        (nextPreviewIndex(current = 3, delta = 1, size = 4)) shouldBe (0)
    }

    test("向上越过第一项回到最后一项") {
        (nextPreviewIndex(current = 0, delta = -1, size = 4)) shouldBe (3)
    }

    test("中间的条目正常前后移动") {
        (nextPreviewIndex(current = 1, delta = 1, size = 4)) shouldBe (2)
        (nextPreviewIndex(current = 1, delta = -1, size = 4)) shouldBe (0)
    }

    test("只有一个条目时停在原处") {
        (nextPreviewIndex(current = 0, delta = 1, size = 1)) shouldBe (0)
        (nextPreviewIndex(current = 0, delta = -1, size = 1)) shouldBe (0)
    }
})
