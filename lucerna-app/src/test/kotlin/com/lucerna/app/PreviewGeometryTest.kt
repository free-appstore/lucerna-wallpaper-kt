package com.lucerna.app

import java.awt.Dimension
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.floats.plusOrMinus

/** 预览窗口尺寸的纯计算：高度固定为屏幕一半，画面区域按媒体宽高比自适应。 */
class PreviewGeometryTest : FunSpec({
    test("横屏图片用屏幕高度一半和媒体比例算窗口") {
        val size = PanelPlacement.previewWindowSize(2560, 1440, 3840, 2160)

        (size) shouldBe (Dimension(1198, 720))
    }

    test("竖屏图片的宽度按比例收窄") {
        val size = PanelPlacement.previewWindowSize(1440, 900, 1080, 1920)

        // 窗口高 450；画面区高 450 - 46 = 404，宽 = 404 × 9/16
        (size.height) shouldBe (450)
        (size.width) shouldBe (227)
    }

    test("超宽图片受屏幕宽度限制而高度按比例收回") {
        val size = PanelPlacement.previewWindowSize(1440, 900, 8000, 1000)

        (size.width) shouldBe (1424)
        val contentRatio = size.width.toFloat() / (size.height - 46)
        (contentRatio) shouldBe ((8f) plusOrMinus (0.02f))
    }

    test("尺寸未知时按16比9占位") {
        (PanelPlacement.previewWindowSize(1440, 900, 0, 0)) shouldBe (PanelPlacement.previewWindowSize(1440, 900, 1920, 1080))
    }

    test("缩略图列表会额外占用窗口宽度") {
        val base = PanelPlacement.previewWindowSize(2560, 1440, 3840, 2160)
        val withStrip = PanelPlacement.previewWindowSize(2560, 1440, 3840, 2160, extraWidth = 76)

        // 多出来的宽度只给左侧列表，画面区比例不变
        (withStrip.width - base.width) shouldBe (76)
        (withStrip.height) shouldBe (base.height)
    }
})
