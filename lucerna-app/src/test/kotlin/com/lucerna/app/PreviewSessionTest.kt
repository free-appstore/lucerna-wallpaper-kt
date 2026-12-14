package com.lucerna.app

import androidx.compose.ui.graphics.TransformOrigin
import com.lucerna.core.model.WallpaperItem
import com.lucerna.core.model.WallpaperType
import java.awt.Point
import java.awt.Rectangle
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.floats.plusOrMinus

/** 预览窗口展开 / 收回动画的缩放原点。 */
class PreviewSessionTest : FunSpec({
    val item = WallpaperItem(
        id = "test",
        name = "test",
        type = WallpaperType.IMAGE,
        path = "/nonexistent/test",
    )

    test("光标在窗口内时按相对位置计算原点") {
        val session = PreviewSession(
            item = item,
            bounds = Rectangle(100, 200, 400, 300),
            anchor = Point(300, 350),
        )

        val origin = session.transformOrigin()

        (origin.pivotFractionX) shouldBe ((0.5f) plusOrMinus (0.001f))
        (origin.pivotFractionY) shouldBe ((0.5f) plusOrMinus (0.001f))
    }

    test("光标在窗口外时原点允许超出0到1") {
        val session = PreviewSession(
            item = item,
            bounds = Rectangle(100, 200, 400, 300),
            anchor = Point(0, 0),
        )

        val origin = session.transformOrigin()

        (origin.pivotFractionX) shouldBe ((-0.25f) plusOrMinus (0.001f))
        (origin.pivotFractionY) shouldBe ((-0.6667f) plusOrMinus (0.001f))
    }

    test("没有光标位置时从窗口中心缩放") {
        val session = PreviewSession(
            item = item,
            bounds = Rectangle(0, 0, 200, 100),
            anchor = null,
        )

        (session.transformOrigin()) shouldBe (TransformOrigin.Center)
    }

    test("多条目预览按 index 取当前条目") {
        val second = item.copy(id = "second", name = "second")
        val session = PreviewSession(
            items = listOf(item, second),
            index = 1,
            bounds = Rectangle(0, 0, 200, 100),
            anchor = null,
        )

        (session.item.id) shouldBe ("second")
    }
})
