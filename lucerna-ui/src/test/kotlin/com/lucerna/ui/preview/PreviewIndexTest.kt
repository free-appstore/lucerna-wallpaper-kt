package com.lucerna.ui.preview

import kotlin.test.Test
import kotlin.test.assertEquals

/** 预览窗口左侧缩略图列表的循环切换。 */
class PreviewIndexTest {

    @Test
    fun `向下越过最后一项回到第一项`() {
        assertEquals(0, nextPreviewIndex(current = 3, delta = 1, size = 4))
    }

    @Test
    fun `向上越过第一项回到最后一项`() {
        assertEquals(3, nextPreviewIndex(current = 0, delta = -1, size = 4))
    }

    @Test
    fun `中间的条目正常前后移动`() {
        assertEquals(2, nextPreviewIndex(current = 1, delta = 1, size = 4))
        assertEquals(0, nextPreviewIndex(current = 1, delta = -1, size = 4))
    }

    @Test
    fun `只有一个条目时停在原处`() {
        assertEquals(0, nextPreviewIndex(current = 0, delta = 1, size = 1))
        assertEquals(0, nextPreviewIndex(current = 0, delta = -1, size = 1))
    }
}
