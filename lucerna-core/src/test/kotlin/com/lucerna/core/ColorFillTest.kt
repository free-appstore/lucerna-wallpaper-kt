package com.lucerna.core

import com.lucerna.core.model.ColorFill
import com.lucerna.core.model.ColorKind
import com.lucerna.core.model.Rgb
import com.lucerna.core.model.gradientEndpoints
import kotlinx.serialization.json.Json
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull

class ColorFillTest : FunSpec({
    test("色阶数量与采样位置") {
        val fill = ColorFill(
            kind = ColorKind.STEPS,
            colors = listOf(Rgb.Black, Rgb.White),
            steps = 4,
        ).normalized()
        val bands = fill.sampledSteps()
        (bands.size) shouldBe (4)
        (kotlin.math.abs(bands[0].r - 0.125f) < 1e-4).shouldBe(true)
        (kotlin.math.abs(bands[3].r - 0.875f) < 1e-4).shouldBe(true)
    }

    test("渐变端点与预设角度一致") {
        val (start, end) = gradientEndpoints(0f, 1.5f)
        (kotlin.math.abs(start.x) < 1e-4 && kotlin.math.abs(start.y - 0.5f) < 1e-4).shouldBe(true)
        (kotlin.math.abs(end.x - 1f) < 1e-4 && kotlin.math.abs(end.y - 0.5f) < 1e-4).shouldBe(true)

        val (top, bottom) = gradientEndpoints(90f, 1.5f)
        (kotlin.math.abs(top.x - 0.5f) < 1e-4 && kotlin.math.abs(top.y) < 1e-4).shouldBe(true)
        (kotlin.math.abs(bottom.x - 0.5f) < 1e-4 && kotlin.math.abs(bottom.y - 1f) < 1e-4).shouldBe(true)
    }

    test("归一化会补齐颜色并夹取参数") {
        val minimal = ColorFill(
            kind = ColorKind.GRADIENT,
            colors = listOf(Rgb(2f, -1f, 0.5f)),
            angle = 180.4f,
            steps = 99,
        ).normalized()
        (minimal.colors.size) shouldBe (2)
        (minimal.colors[0]) shouldBe (Rgb(1f, 0f, 0.5f))
        (minimal.angle) shouldBe (180f)
        (minimal.steps) shouldBe (ColorFill.MAX_STEPS)
    }

    test("颜色增删遵守上下限") {
        var fill = ColorFill.default()
        (fill.colors.size) shouldBe (2)
        (fill.addingColor().colors.size == 3).shouldBe(true)
        (fill.removingColor(0).colors.size) shouldBe (2)
        fill = fill.copy(colors = List(ColorFill.MAX_COLORS) { Rgb.White })
        (!fill.canAddColor()).shouldBe(true)
        (fill.addingColor().colors.size) shouldBe (ColorFill.MAX_COLORS)
    }

    test("纯色只显示一格") {
        val fill = ColorFill.default().copy(kind = ColorKind.SOLID, colors = listOf(Rgb.of(0xFF0000)))
        (fill.wellCount) shouldBe (1)
        (fill.summary()) shouldBe ("纯色")
    }

    test("色阶阶数不少于颜色数量") {
        val colors = List(5) { Rgb.of(0x336699) }

        // 旧数据或手输更小的阶数时，归一化会抬到颜色数量
        (ColorFill(kind = ColorKind.STEPS, colors = colors, steps = 2).normalized().steps) shouldBe (5)

        // 加色后阶数跟着涨，不会出现颜色比阶数多
        val grown = ColorFill(kind = ColorKind.STEPS, colors = colors.take(2), steps = 2).addingColor()
        (grown.colors.size) shouldBe (3)
        (grown.steps) shouldBe (3)

        // 渐变没有这个下限
        (ColorFill(kind = ColorKind.GRADIENT, colors = colors, steps = 2).normalized().steps) shouldBe (2)
    }

    test("自定义色点位置影响采样") {
        val fill = ColorFill(
            kind = ColorKind.GRADIENT,
            colors = listOf(Rgb.Black, Rgb.White),
            stops = listOf(0f, 0.5f),
        )
        // 第二个色点之前线性过渡，之后保持白色
        (kotlin.math.abs(fill.sample(0.125f).r - 0.25f) < 1e-4f).shouldBe(true)
        (fill.sample(0.75f).r) shouldBe (1f)
    }

    test("拖动色点越过邻居会重排颜色") {
        val fill = ColorFill(
            kind = ColorKind.GRADIENT,
            colors = listOf(Rgb.Black, Rgb.White, Rgb.of(0xFF0000)),
        )
        val moved = fill.moveStop(2, 0.2f)
        (moved.index) shouldBe (1)
        (moved.fill.colors[1]) shouldBe (Rgb.of(0xFF0000))
        (moved.fill.stops) shouldBe (listOf(0f, 0.2f, 0.5f))
        // 重排后第 1 个位置仍然是刚拖的红点
        (moved.fill.stopAt(1)) shouldBe (0.2f)
    }

    test("色点数量与颜色不一致时回退均分") {
        val fill = ColorFill(
            kind = ColorKind.GRADIENT,
            colors = listOf(Rgb.Black, Rgb.White),
            stops = listOf(0.3f),
        ).normalized()
        (fill.stops) shouldBe (emptyList())
        (fill.stopPositions()) shouldBe (listOf(0f, 1f))
    }

    test("加色会为新色点补上位置") {
        val fill = ColorFill(
            kind = ColorKind.GRADIENT,
            colors = listOf(Rgb.Black, Rgb.White),
            stops = listOf(0f, 0.4f),
        ).addingColor()
        (fill.stops) shouldBe (listOf(0f, 0.4f, 0.4f))
    }

    test("线条上插色取那个位置原本的颜色") {
        val fill = ColorFill(
            kind = ColorKind.GRADIENT,
            colors = listOf(Rgb.Black, Rgb.White),
        )
        val before = fill.sample(0.25f)
        val insert = (fill.insertingColorAt(0.25f)).shouldNotBeNull()
        (insert.index) shouldBe (1)
        (insert.fill.colors.size) shouldBe (3)
        (insert.fill.colors[1]) shouldBe (before)
        // 原来的均分位置固定下来，新颜色正好落在 0.25
        (insert.fill.stops) shouldBe (listOf(0f, 0.25f, 1f))
        (insert.fill.stopAt(1)) shouldBe (0.25f)
        // 插入的是一个「原本就有的颜色」，所以渐变观感不变
        listOf(0f, 0.1f, 0.25f, 0.7f, 1f).forEach { t ->
            (kotlin.math.abs(fill.sample(t).r - insert.fill.sample(t).r) < 1e-4f).shouldBe(true)
        }
    }

    test("色阶插色取所在那一阶的颜色") {
        val fill = ColorFill(
            kind = ColorKind.STEPS,
            colors = listOf(Rgb.Black, Rgb.White),
            steps = 4,
        )
        // 0.6 落在第 3 阶（0.5..0.75），一整阶是同一种颜色
        val insert = (fill.insertingColorAt(0.6f)).shouldNotBeNull()
        (insert.index) shouldBe (1)
        (insert.fill.colors.size) shouldBe (3)
        (insert.fill.colors[1]) shouldBe (fill.sampledSteps()[2])
        (insert.fill.stops) shouldBe (listOf(0f, 0.6f, 1f))
        // 阶数不能少于颜色数量，但这里 4 阶本来就够
        (insert.fill.steps) shouldBe (4)
    }

    test("插色位置按色点顺序决定") {
        val fill = ColorFill(
            kind = ColorKind.GRADIENT,
            colors = listOf(Rgb.Black, Rgb.White, Rgb.of(0xFF0000)),
            stops = listOf(0f, 0.5f, 1f),
        )
        val head = (fill.insertingColorAt(0.1f)).shouldNotBeNull()
        (head.index) shouldBe (1)
        (head.fill.stops) shouldBe (listOf(0f, 0.1f, 0.5f, 1f))
        val tail = (fill.insertingColorAt(0.9f)).shouldNotBeNull()
        (tail.index) shouldBe (2)
        (tail.fill.stops) shouldBe (listOf(0f, 0.5f, 0.9f, 1f))
    }

    test("纯色和到上限时不能插色") {
        val solid = ColorFill(kind = ColorKind.SOLID, colors = listOf(Rgb.of(0x3366CC)))
        (solid.insertingColorAt(0.5f)).shouldBeNull()
        val full = ColorFill(
            kind = ColorKind.GRADIENT,
            colors = List(ColorFill.MAX_COLORS) { Rgb.White },
        )
        (full.insertingColorAt(0.5f)).shouldBeNull()
        (full.colors.size) shouldBe (ColorFill.MAX_COLORS)
    }

    test("旧数据没有色点字段时按均分") {
        val legacy = Json.decodeFromString<ColorFill>(
            """{"kind":"gradient","colors":[{"r":0.0,"g":0.0,"b":0.0},{"r":1.0,"g":1.0,"b":1.0}],"angle":90.0,"steps":4}""",
        )
        (legacy.stops) shouldBe (emptyList())
        (legacy.stopPositions()) shouldBe (listOf(0f, 1f))
    }

    test("十六进制解析") {
        (Rgb.parseHex("#FFC46B")) shouldBe (Rgb.of(0xFFC46B))
        (Rgb.parseHex("0a0b0c")) shouldBe (Rgb.of(0x0A0B0C))
        (Rgb.parseHex("oops")) shouldBe (null)
    }
})
