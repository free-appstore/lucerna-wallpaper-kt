package com.lucerna.core

import com.lucerna.core.model.ColorFill
import com.lucerna.core.model.ColorKind
import com.lucerna.core.model.Rgb
import com.lucerna.core.model.gradientEndpoints
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ColorFillTest {

    @Test
    fun `色阶数量与采样位置`() {
        val fill = ColorFill(
            kind = ColorKind.STEPS,
            colors = listOf(Rgb.Black, Rgb.White),
            steps = 4,
        ).normalized()
        val bands = fill.sampledSteps()
        assertEquals(4, bands.size)
        assertTrue(kotlin.math.abs(bands[0].r - 0.125f) < 1e-4)
        assertTrue(kotlin.math.abs(bands[3].r - 0.875f) < 1e-4)
    }

    @Test
    fun `渐变端点与预设角度一致`() {
        val (start, end) = gradientEndpoints(0f, 1.5f)
        assertTrue(kotlin.math.abs(start.x) < 1e-4 && kotlin.math.abs(start.y - 0.5f) < 1e-4)
        assertTrue(kotlin.math.abs(end.x - 1f) < 1e-4 && kotlin.math.abs(end.y - 0.5f) < 1e-4)

        val (top, bottom) = gradientEndpoints(90f, 1.5f)
        assertTrue(kotlin.math.abs(top.x - 0.5f) < 1e-4 && kotlin.math.abs(top.y) < 1e-4)
        assertTrue(kotlin.math.abs(bottom.x - 0.5f) < 1e-4 && kotlin.math.abs(bottom.y - 1f) < 1e-4)
    }

    @Test
    fun `归一化会补齐颜色并夹取参数`() {
        val minimal = ColorFill(
            kind = ColorKind.GRADIENT,
            colors = listOf(Rgb(2f, -1f, 0.5f)),
            angle = 180.4f,
            steps = 99,
        ).normalized()
        assertEquals(2, minimal.colors.size)
        assertEquals(Rgb(1f, 0f, 0.5f), minimal.colors[0])
        assertEquals(180f, minimal.angle)
        assertEquals(ColorFill.MAX_STEPS, minimal.steps)
    }

    @Test
    fun `颜色增删遵守上下限`() {
        var fill = ColorFill.default()
        assertEquals(2, fill.colors.size)
        assertTrue(fill.addingColor().colors.size == 3)
        assertEquals(2, fill.removingColor(0).colors.size)
        fill = fill.copy(colors = List(ColorFill.MAX_COLORS) { Rgb.White })
        assertTrue(!fill.canAddColor())
        assertEquals(ColorFill.MAX_COLORS, fill.addingColor().colors.size)
    }

    @Test
    fun `纯色只显示一格`() {
        val fill = ColorFill.default().copy(kind = ColorKind.SOLID, colors = listOf(Rgb.of(0xFF0000)))
        assertEquals(1, fill.wellCount)
        assertEquals("纯色", fill.summary())
    }

    @Test
    fun `色阶阶数不少于颜色数量`() {
        val colors = List(5) { Rgb.of(0x336699) }

        // 旧数据或手输更小的阶数时，归一化会抬到颜色数量
        assertEquals(5, ColorFill(kind = ColorKind.STEPS, colors = colors, steps = 2).normalized().steps)

        // 加色后阶数跟着涨，不会出现颜色比阶数多
        val grown = ColorFill(kind = ColorKind.STEPS, colors = colors.take(2), steps = 2).addingColor()
        assertEquals(3, grown.colors.size)
        assertEquals(3, grown.steps)

        // 渐变没有这个下限
        assertEquals(2, ColorFill(kind = ColorKind.GRADIENT, colors = colors, steps = 2).normalized().steps)
    }

    @Test
    fun `自定义色点位置影响采样`() {
        val fill = ColorFill(
            kind = ColorKind.GRADIENT,
            colors = listOf(Rgb.Black, Rgb.White),
            stops = listOf(0f, 0.5f),
        )
        // 第二个色点之前线性过渡，之后保持白色
        assertTrue(kotlin.math.abs(fill.sample(0.125f).r - 0.25f) < 1e-4f)
        assertEquals(1f, fill.sample(0.75f).r)
    }

    @Test
    fun `拖动色点越过邻居会重排颜色`() {
        val fill = ColorFill(
            kind = ColorKind.GRADIENT,
            colors = listOf(Rgb.Black, Rgb.White, Rgb.of(0xFF0000)),
        )
        val moved = fill.moveStop(2, 0.2f)
        assertEquals(1, moved.index)
        assertEquals(Rgb.of(0xFF0000), moved.fill.colors[1])
        assertEquals(listOf(0f, 0.2f, 0.5f), moved.fill.stops)
        // 重排后第 1 个位置仍然是刚拖的红点
        assertEquals(0.2f, moved.fill.stopAt(1))
    }

    @Test
    fun `色点数量与颜色不一致时回退均分`() {
        val fill = ColorFill(
            kind = ColorKind.GRADIENT,
            colors = listOf(Rgb.Black, Rgb.White),
            stops = listOf(0.3f),
        ).normalized()
        assertEquals(emptyList(), fill.stops)
        assertEquals(listOf(0f, 1f), fill.stopPositions())
    }

    @Test
    fun `加色会为新色点补上位置`() {
        val fill = ColorFill(
            kind = ColorKind.GRADIENT,
            colors = listOf(Rgb.Black, Rgb.White),
            stops = listOf(0f, 0.4f),
        ).addingColor()
        assertEquals(listOf(0f, 0.4f, 0.4f), fill.stops)
    }

    @Test
    fun `线条上插色取那个位置原本的颜色`() {
        val fill = ColorFill(
            kind = ColorKind.GRADIENT,
            colors = listOf(Rgb.Black, Rgb.White),
        )
        val before = fill.sample(0.25f)
        val insert = assertNotNull(fill.insertingColorAt(0.25f))
        assertEquals(1, insert.index)
        assertEquals(3, insert.fill.colors.size)
        assertEquals(before, insert.fill.colors[1])
        // 原来的均分位置固定下来，新颜色正好落在 0.25
        assertEquals(listOf(0f, 0.25f, 1f), insert.fill.stops)
        assertEquals(0.25f, insert.fill.stopAt(1))
        // 插入的是一个「原本就有的颜色」，所以渐变观感不变
        listOf(0f, 0.1f, 0.25f, 0.7f, 1f).forEach { t ->
            assertTrue(kotlin.math.abs(fill.sample(t).r - insert.fill.sample(t).r) < 1e-4f)
        }
    }

    @Test
    fun `色阶插色取所在那一阶的颜色`() {
        val fill = ColorFill(
            kind = ColorKind.STEPS,
            colors = listOf(Rgb.Black, Rgb.White),
            steps = 4,
        )
        // 0.6 落在第 3 阶（0.5..0.75），一整阶是同一种颜色
        val insert = assertNotNull(fill.insertingColorAt(0.6f))
        assertEquals(1, insert.index)
        assertEquals(3, insert.fill.colors.size)
        assertEquals(fill.sampledSteps()[2], insert.fill.colors[1])
        assertEquals(listOf(0f, 0.6f, 1f), insert.fill.stops)
        // 阶数不能少于颜色数量，但这里 4 阶本来就够
        assertEquals(4, insert.fill.steps)
    }

    @Test
    fun `插色位置按色点顺序决定`() {
        val fill = ColorFill(
            kind = ColorKind.GRADIENT,
            colors = listOf(Rgb.Black, Rgb.White, Rgb.of(0xFF0000)),
            stops = listOf(0f, 0.5f, 1f),
        )
        val head = assertNotNull(fill.insertingColorAt(0.1f))
        assertEquals(1, head.index)
        assertEquals(listOf(0f, 0.1f, 0.5f, 1f), head.fill.stops)
        val tail = assertNotNull(fill.insertingColorAt(0.9f))
        assertEquals(2, tail.index)
        assertEquals(listOf(0f, 0.5f, 0.9f, 1f), tail.fill.stops)
    }

    @Test
    fun `纯色和到上限时不能插色`() {
        val solid = ColorFill(kind = ColorKind.SOLID, colors = listOf(Rgb.of(0x3366CC)))
        assertNull(solid.insertingColorAt(0.5f))
        val full = ColorFill(
            kind = ColorKind.GRADIENT,
            colors = List(ColorFill.MAX_COLORS) { Rgb.White },
        )
        assertNull(full.insertingColorAt(0.5f))
        assertEquals(ColorFill.MAX_COLORS, full.colors.size)
    }

    @Test
    fun `旧数据没有色点字段时按均分`() {
        val legacy = Json.decodeFromString<ColorFill>(
            """{"kind":"gradient","colors":[{"r":0.0,"g":0.0,"b":0.0},{"r":1.0,"g":1.0,"b":1.0}],"angle":90.0,"steps":4}""",
        )
        assertEquals(emptyList(), legacy.stops)
        assertEquals(listOf(0f, 1f), legacy.stopPositions())
    }

    @Test
    fun `十六进制解析`() {
        assertEquals(Rgb.of(0xFFC46B), Rgb.parseHex("#FFC46B"))
        assertEquals(Rgb.of(0x0A0B0C), Rgb.parseHex("0a0b0c"))
        assertEquals(null, Rgb.parseHex("oops"))
    }
}
