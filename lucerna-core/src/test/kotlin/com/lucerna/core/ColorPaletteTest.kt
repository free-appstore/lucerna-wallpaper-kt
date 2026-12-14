package com.lucerna.core

import com.lucerna.core.model.ColorFill
import com.lucerna.core.model.ColorKind
import com.lucerna.core.model.randomized
import kotlin.random.Random
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

/** 刷新按钮的随机配色：类型不变，数量 / 角度 / 阶数随机，颜色要“亮”而不脏。 */
class ColorPaletteTest : FunSpec({
    /** 不是灰阶，也不是接近纯黑 / 纯白的颜色。 */
    fun assertLivelyColor(color: com.lucerna.core.model.Rgb) {
        val max = maxOf(color.r, color.g, color.b)
        val min = minOf(color.r, color.g, color.b)
        (max - min > 0.05f).shouldBe(true, "颜色太灰: $color")
        (max > 0.25f).shouldBe(true, "颜色太暗: $color")
        (min < 0.95f).shouldBe(true, "颜色太亮: $color")
    }

    test("随机配色保持类型") {
        ColorKind.entries.forEach { kind ->
            val next = ColorFill(kind = kind).randomized(Random(42))
            (next.kind) shouldBe (kind)
        }
    }

    test("纯色只生成一个颜色") {
        val next = ColorFill(kind = ColorKind.SOLID).randomized(Random(1))

        (next.colors.size) shouldBe (1)
        (next.wellCount) shouldBe (1)
    }

    test("渐变随机颜色数量与角度") {
        val fill = ColorFill(kind = ColorKind.GRADIENT)
        repeat(50) { seed ->
            val next = fill.randomized(Random(seed))
            (next.colors.size in 2..4).shouldBe(true, "颜色数量越界: ${next.colors.size}")
            (next.angle in ColorFill.DIRECTIONS).shouldBe(true, "角度不是 8 个方向之一: ${next.angle}")
            next.colors.forEach(::assertLivelyColor)
        }
    }

    test("色阶随机颜色数量角度与阶数") {
        val fill = ColorFill(kind = ColorKind.STEPS)
        repeat(50) { seed ->
            val next = fill.randomized(Random(seed))
            (next.colors.size in 2..5).shouldBe(true, "颜色数量越界: ${next.colors.size}")
            (next.steps in next.colors.size..12).shouldBe(true, "阶数越界: ${next.steps}")
            (next.angle in ColorFill.DIRECTIONS).shouldBe(true, "角度不是 8 个方向之一: ${next.angle}")
            next.colors.forEach(::assertLivelyColor)
        }
    }

    test("随机方向只使用八个预设角度") {
        val directions = (0 until 200)
            .map { ColorFill(kind = ColorKind.GRADIENT).randomized(Random(it)).angle }
            .toSet()

        (directions) shouldBe (ColorFill.DIRECTIONS.toSet())
    }

    test("同一个种子生成相同配色") {
        val fill = ColorFill(kind = ColorKind.GRADIENT)

        (fill.randomized(Random(7))) shouldBe (fill.randomized(Random(7)))
    }

    test("不同种子会得到不同配色") {
        val fill = ColorFill(kind = ColorKind.GRADIENT)
        val generated = (0 until 20).map { fill.randomized(Random(it)) }.toSet()

        (generated.size > 1).shouldBe(true)
    }
})
