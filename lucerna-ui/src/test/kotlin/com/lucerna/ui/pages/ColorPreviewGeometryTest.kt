package com.lucerna.ui.pages

import androidx.compose.ui.geometry.Size
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.test.Test
import kotlin.test.assertTrue

class ColorPreviewGeometryTest {

    @Test
    fun `渐变轴端点始终在预览内缩范围里且方向不变`() {
        val size = Size(360f, 202.5f)
        val inset = 11f
        val maxX = size.width - inset
        val maxY = size.height - inset

        listOf(0f, 35f, 45f, 90f, 135f, 180f, 225f, 270f, 315f, 359f).forEach { angle ->
            val (start, end) = gradientAxis(angle, size, inset)
            listOf(start, end).forEach { point ->
                assertTrue(
                    point.x in inset - 0.01f..maxX + 0.01f &&
                        point.y in inset - 0.01f..maxY + 0.01f,
                    "角度 $angle° 的端点 $point 跑出了预览可见范围",
                )
            }

            val axisAngle = Math.toDegrees(
                atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble()),
            ).toFloat().mod(360f)
            val diff = abs(axisAngle - angle.mod(360f)).let { minOf(it, 360f - it) }
            assertTrue(diff < 0.01f, "角度 $angle° 被裁切后方向变成了 $axisAngle°")
        }
    }
}
