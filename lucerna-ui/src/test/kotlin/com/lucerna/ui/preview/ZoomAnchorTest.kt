package com.lucerna.ui.preview

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.floats.plusOrMinus

class ZoomAnchorTest : FunSpec({
    val viewport = IntSize(width = 800, height = 600)
    val center = Offset(400f, 300f)









    /** 预览区横坐标 -> 内容横坐标（缩放前）。 */
    fun contentXAt(screen: Float, zoom: Float, pan: Float): Float =
        (screen - center.x - pan) / zoom + center.x

    fun contentYAt(screen: Float, zoom: Float, pan: Float): Float =
        (screen - center.y - pan) / zoom + center.y

    /** 内容横坐标 -> 预览区横坐标（缩放后）。 */
    fun screenX(content: Float, zoom: Float, pan: Float): Float =
        center.x + pan + zoom * (content - center.x)

    fun screenY(content: Float, zoom: Float, pan: Float): Float =
        center.y + pan + zoom * (content - center.y)

    test("放大时指针下的内容保持不动") {
        val pan = Offset(40f, -20f)
        val currentZoom = 2f
        val targetZoom = 3f
        val focus = Offset(620f, 150f)

        val next = anchoredPan(pan, currentZoom, targetZoom, viewport, focus)

        (screenX(contentXAt(focus.x, currentZoom, pan.x), targetZoom, next.x)) shouldBe ((focus.x) plusOrMinus (0.01f))
        (screenY(contentYAt(focus.y, currentZoom, pan.y), targetZoom, next.y)) shouldBe ((focus.y) plusOrMinus (0.01f))
    }

    test("缩小时指针下的内容保持不动") {
        val pan = Offset(-50f, 45f)
        val currentZoom = 4f
        val targetZoom = 2.5f
        val focus = Offset(180f, 480f)

        val next = anchoredPan(pan, currentZoom, targetZoom, viewport, focus)

        (screenX(contentXAt(focus.x, currentZoom, pan.x), targetZoom, next.x)) shouldBe ((focus.x) plusOrMinus (0.01f))
        (screenY(contentYAt(focus.y, currentZoom, pan.y), targetZoom, next.y)) shouldBe ((focus.y) plusOrMinus (0.01f))
    }

    test("回到原始大小时平移归零") {
        val next = anchoredPan(
            pan = Offset(120f, -80f),
            currentZoom = 4f,
            targetZoom = 1f,
            viewportSize = viewport,
            focus = Offset(700f, 100f),
        )

        (next) shouldBe (Offset.Zero)
    }

    test("平移被限制在缩放后多出来的范围内") {
        val clamped = clampPan(Offset(1000f, -900f), viewport, zoom = 2f)

        (clamped.x) shouldBe (400f)
        (clamped.y) shouldBe (-300f)
    }

    test("加减号从任意连续缩放跳到相邻固定档位") {
        (nextZoomLevel(3.3f)) shouldBe (4f)
        (previousZoomLevel(3.3f)) shouldBe (3f)
        (nextZoomLevel(1.2f)) shouldBe (1.5f)
        (previousZoomLevel(1.2f)) shouldBe (1f)
        (nextZoomLevel(7.8f)) shouldBe (8f)
        (previousZoomLevel(7.8f)) shouldBe (6f)
    }
})

