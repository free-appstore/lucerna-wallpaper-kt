package com.lucerna.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 色彩壁纸的三种形态：纯色、平滑渐变、硬边色阶。
 */
@Serializable
enum class ColorKind {
    @SerialName("solid")
    SOLID,

    @SerialName("gradient")
    GRADIENT,

    @SerialName("steps")
    STEPS;

    /** 纯色没有方向，只有渐变与色阶需要方向角。 */
    val usesAngle: Boolean
        get() = this != SOLID
}

/**
 * 一个 sRGB 颜色，三个分量都在 0..1 之间。
 */
@Serializable
data class Rgb(val r: Float, val g: Float, val b: Float) {

    fun normalized(): Rgb = Rgb(
        r = r.coerceIn(0f, 1f),
        g = g.coerceIn(0f, 1f),
        b = b.coerceIn(0f, 1f),
    )

    /** 在两色之间做线性插值，t 会被夹在 0..1。 */
    fun mix(other: Rgb, t: Float): Rgb {
        val f = t.coerceIn(0f, 1f)
        return Rgb(
            r = r + (other.r - r) * f,
            g = g + (other.g - g) * f,
            b = b + (other.b - b) * f,
        )
    }

    fun toHex(): String {
        val ri = (r.coerceIn(0f, 1f) * 255f).roundToInt()
        val gi = (g.coerceIn(0f, 1f) * 255f).roundToInt()
        val bi = (b.coerceIn(0f, 1f) * 255f).roundToInt()
        return "#" + hex(ri) + hex(gi) + hex(bi)
    }

    companion object {
        val White = Rgb(1f, 1f, 1f)
        val Black = Rgb(0f, 0f, 0f)

        fun of(hex: Int): Rgb = Rgb(
            r = ((hex shr 16) and 0xFF) / 255f,
            g = ((hex shr 8) and 0xFF) / 255f,
            b = (hex and 0xFF) / 255f,
        )

        /** 解析 #RRGGBB 或 RRGGBB，失败时返回 null。 */
        fun parseHex(text: String): Rgb? {
            val clean = text.trim().removePrefix("#")
            if (clean.length != 6) return null
            val value = clean.toIntOrNull(16) ?: return null
            return of(value)
        }

        private fun hex(value: Int): String = value.coerceIn(0, 255).toString(16).padStart(2, '0').uppercase()
    }
}

/**
 * 一条可以铺满整块屏幕的色彩填充。
 *
 * 角度以屏幕坐标度量（y 轴向下）：0° 从左到右，90° 从上到下，
 * 45° 沿 “\” 对角线，135° 沿 “/” 对角线。
 */
@Serializable
data class ColorFill(
    val kind: ColorKind = ColorKind.GRADIENT,
    val colors: List<Rgb> = DEFAULT_COLORS,
    val angle: Float = 90f,
    val steps: Int = 4,
    /**
     * 每个颜色在渐变轴上的位置（0..1，与 [colors] 一一对应且非递减）。
     * 空列表表示均分；旧数据没有这个字段时也按均分处理。
     */
    val stops: List<Float> = emptyList(),
) {
    /** 实际参与绘制的颜色数量，纯色只使用第一个。 */
    val wellCount: Int
        get() = if (kind == ColorKind.SOLID) 1 else colors.size

    /** 实际参与绘制的色点位置：没有自定义时按颜色数量均分。 */
    fun stopPositions(): List<Float> = if (hasCustomStops()) stops else evenStops(colors.size)

    /** 第 [index] 个颜色在渐变轴上的位置。 */
    fun stopAt(index: Int): Float = stopPositions().getOrElse(index) { 0f }

    /** 自定义位置必须与颜色一一对应、在 0..1 之间且不倒退。 */
    private fun hasCustomStops(): Boolean =
        stops.size == colors.size &&
            stops.all { it in 0f..1f } &&
            stops.zipWithNext().all { [previous, next] -> previous <= next }

    /** 顶部卡片上的一行摘要，例如「色阶 · 3 色 · 6 阶」。 */
    fun summary(): String = when (kind) {
        ColorKind.SOLID -> "纯色"
        ColorKind.GRADIENT -> "渐变 · ${colors.size} 色"
        ColorKind.STEPS -> "色阶 · ${colors.size} 色 · $steps 阶"
    }

    fun colorAt(index: Int): Rgb = colors.getOrNull(index) ?: colors.lastOrNull() ?: Rgb.White

    fun canAddColor(): Boolean = kind != ColorKind.SOLID && colors.size < MAX_COLORS

    fun canRemoveColor(): Boolean = kind != ColorKind.SOLID && colors.size > 2

    fun withColor(index: Int, color: Rgb): ColorFill {
        if (index !in colors.indices) return this
        val next = colors.toMutableList()
        next[index] = color.normalized()
        return copy(colors = next)
    }

    fun addingColor(color: Rgb = colors.lastOrNull() ?: Rgb.White): ColorFill {
        if (!canAddColor()) return this
        val next = colors + color.normalized()
        // 色阶的阶数不能少于颜色数量，加色时自动抬到新数量
        return copy(
            colors = next,
            stops = if (hasCustomStops()) stops + stops.last() else emptyList(),
            steps = if (kind == ColorKind.STEPS) maxOf(steps, next.size) else steps,
        )
    }

    fun removingColor(index: Int): ColorFill {
        if (!canRemoveColor() || index !in colors.indices) return this
        val next = colors.toMutableList().apply { removeAt(index) }
        return copy(
            colors = next,
            stops = if (hasCustomStops()) stops.filterIndexed { i, _ -> i != index } else emptyList(),
        )
    }

    /**
     * 预览里沿渐变轴 [position]（0..1）处实际显示的颜色。
     *
     * 渐变取插值结果；色阶是一整块硬边色，取所在那一阶的颜色。
     */
    fun colorAtPosition(position: Float): Rgb {
        val t = position.coerceIn(0f, 1f)
        return when (kind) {
            ColorKind.SOLID -> colorAt(0)
            ColorKind.GRADIENT -> sample(t)
            ColorKind.STEPS -> {
                val bands = sampledSteps()
                bands[(t * bands.size).toInt().coerceIn(0, bands.lastIndex)]
            }
        }
    }

    /**
     * 在渐变轴 [position]（0..1）处插一个颜色，颜色取那个位置原本显示的颜色
     * （见 [colorAtPosition]）。
     *
     * 会把原来的色点位置固定写进 [stops]，新颜色正好落在用户点的地方，
     * 渐变（[ColorKind.GRADIENT]）的观感也不会因为多了一个色点而变化。
     * 纯色或颜色已经到 [MAX_COLORS] 时返回 null。
     */
    fun insertingColorAt(position: Float): ColorInsert? {
        if (!canAddColor()) return null
        val t = position.coerceIn(0f, 1f)
        val positions = stopPositions()
        // 插在第一个更靠后的色点前面；比所有色点都靠后时放到末尾
        val index = positions.indexOfFirst { it > t }.let { if (it < 0) colors.size else it }
        val next = colors.toMutableList().apply { add(index, colorAtPosition(t).normalized()) }
        val nextStops = positions.toMutableList().apply { add(index, t) }
        val fill = copy(
            colors = next,
            stops = nextStops,
            // 色阶的阶数不能少于颜色数量（和 [addingColor] 一致）
            steps = if (kind == ColorKind.STEPS) maxOf(steps, next.size) else steps,
        )
        return ColorInsert(fill, index)
    }

    /**
     * 把第 [index] 个颜色在渐变轴上的位置拖到 [position]。
     *
     * 位置越过相邻色点时按新位置重排颜色，[ColorStopMove.index] 是重排后的下标：
     * 拖动中的颜色始终跟着指针，不会卡在邻居旁边。
     */
    fun moveStop(index: Int, position: Float): ColorStopMove {
        if (kind == ColorKind.SOLID || index !in colors.indices) return ColorStopMove(this, index)
        val positions = stopPositions().toMutableList()
        positions[index] = position.coerceIn(0f, 1f)
        val order = colors.indices.sortedBy { positions[it] }
        return ColorStopMove(
            fill = copy(
                colors = order.map { colors[it] },
                stops = order.map { positions[it] },
            ),
            index = order.indexOf(index),
        )
    }

    /** 把旧数据或连续操作后的状态收拢到合法范围。 */
    fun normalized(): ColorFill {
        val safeAngle = if (angle.isFinite()) angle.roundToInt().mod(360) else 90
        // 色阶至少为 2 阶，且不能少于颜色数量
        val minSteps = if (kind == ColorKind.STEPS) colors.size.coerceIn(MIN_STEPS, MAX_STEPS) else MIN_STEPS
        val safeSteps = steps.coerceIn(minSteps, MAX_STEPS)
        // 已经合法时直接返回自己：拖动滑杆时每次取色都要归一化，省掉一次颜色列表拷贝
        if (safeAngle.toFloat() == angle && safeSteps == steps && colorsAreValid() && stopsAreValid()) return this
        val safeColors = colors
            .map { it.normalized() }
            .take(MAX_COLORS)
            .ifEmpty { listOf(Rgb.White) }
            .toMutableList()
        if (kind != ColorKind.SOLID) {
            // 渐变至少两个颜色；只有一个时复制一份，效果仍是纯色但不越界
            while (safeColors.size < 2) safeColors += safeColors.last()
        }
        var previous = 0f
        val safeStops = if (stops.size != safeColors.size) {
            emptyList()
        } else {
            stops.map { value ->
                val safe = value.coerceIn(0f, 1f).coerceAtLeast(previous)
                previous = safe
                safe
            }
        }
        return copy(
            colors = safeColors,
            angle = safeAngle.toFloat(),
            steps = safeSteps,
            stops = safeStops,
        )
    }

    private fun colorsAreValid(): Boolean {
        if (colors.isEmpty() || colors.size > MAX_COLORS) return false
        if (kind != ColorKind.SOLID && colors.size < 2) return false
        return colors.all { (val r, val g, val b) ->
            r in 0f..1f && g in 0f..1f && b in 0f..1f
        }
    }

    private fun stopsAreValid(): Boolean = stops.isEmpty() || hasCustomStops()

    /** 在渐变轴上按位置 t 取色，多个颜色之间按各自位置线性插值。 */
    fun sample(t: Float): Rgb {
        if (colors.isEmpty()) return Rgb.White
        if (colors.size == 1) return colors[0]
        return sampleAt(stopPositions(), t)
    }

    /** [sample] 的实现；色点位置由调用方传入，批量取色时只计算一次。 */
    private fun sampleAt(positions: List<Float>, t: Float): Rgb {
        val clamped = t.coerceIn(0f, 1f)
        // 第一个色点之前 / 最后一个色点之后是纯色区间
        if (clamped <= positions.first()) return colors.first()
        if (clamped >= positions.last()) return colors.last()
        for (index in 0 until colors.size - 1) {
            val start = positions[index]
            val end = positions[index + 1]
            if (clamped <= end) {
                if (end <= start) return colors[index + 1]
                return colors[index].mix(colors[index + 1], (clamped - start) / (end - start))
            }
        }
        return colors.last()
    }

    /** 色阶段颜色：均分后取每段正中间的颜色。 */
    fun sampledSteps(): List<Rgb> {
        val count = steps.coerceIn(MIN_STEPS, MAX_STEPS)
        if (colors.isEmpty()) return List(count) { Rgb.White }
        if (colors.size == 1) return List(count) { colors[0] }
        // 色点位置只算一次，逐段取色时不必每段都重建位置列表
        val positions = stopPositions()
        return List(count) { index -> sampleAt(positions, (index + 0.5f) / count) }
    }

    companion object {
        const val MAX_COLORS = 20
        const val MIN_STEPS = 2
        const val MAX_STEPS = 20

        /**
         * 渐变 / 色阶的 8 个预设方向，对应界面九宫格里的 8 个方向键。
         * 随机配色只会从这些角度里取，不会出现 360° 任意角。
         */
        val DIRECTIONS: List<Float> = listOf(0f, 45f, 90f, 135f, 180f, 225f, 270f, 315f)

        /** 没有自定义色点时的均分位置：n 个颜色均匀铺满 0..1。 */
        private fun evenStops(count: Int): List<Float> =
            if (count <= 1) listOf(0f) else List(count) { index -> index / (count - 1f) }

        val DEFAULT_COLORS = listOf(
            Rgb(1.0f, 0.77f, 0.42f),
            Rgb(0.06f, 0.09f, 0.16f),
        )

        fun default(): ColorFill = ColorFill(
            kind = ColorKind.GRADIENT,
            colors = DEFAULT_COLORS,
            angle = 90f,
            steps = 4,
        )
    }
}

/** [ColorFill.moveStop] 的结果：重排后的填充与被拖动颜色在新顺序里的下标。 */
data class ColorStopMove(
    val fill: ColorFill,
    val index: Int,
)

/** [ColorFill.insertingColorAt] 的结果：插入后的填充与新颜色在列表里的下标。 */
data class ColorInsert(
    val fill: ColorFill,
    val index: Int,
)

/** 渐变端点的归一化坐标（0..1），供 Compose 与 Java2D 共用。 */
data class GradientPoint(val x: Float, val y: Float)

/**
 * 根据方向角与区域宽高比计算渐变线两端。
 *
 * 渐变线长度取区域在该方向上的投影长度，斜角时也能覆盖两个角，
 * 不会在边角留下单色死区。宽高比 = 宽 / 高。
 */
fun gradientEndpoints(angle: Float, aspect: Float): Pair<GradientPoint, GradientPoint> {
    val radians = Math.toRadians(angle.roundToInt().mod(360).toDouble())
    val sin = sin(radians)
    val cos = cos(radians)
    val width = aspect.coerceAtLeast(0.001f).toDouble()
    val height = 1.0
    val length = abs(width * cos) + abs(height * sin)
    val dx = length * cos / (2.0 * width)
    val dy = length * sin / (2.0 * height)
    return GradientPoint((0.5 - dx).toFloat(), (0.5 - dy).toFloat()) to
        GradientPoint((0.5 + dx).toFloat(), (0.5 + dy).toFloat())
}
