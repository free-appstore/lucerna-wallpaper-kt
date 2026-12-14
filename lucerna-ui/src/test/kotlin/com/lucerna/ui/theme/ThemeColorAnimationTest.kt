package com.lucerna.ui.theme

import androidx.compose.animation.core.tween
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.v2.runComposeUiTest
import com.lucerna.core.model.Appearance
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

class ThemeColorAnimationTest : FunSpec({
    /** 深色 / 浅色切换时颜色直接落位：只有悬停、选中这类交互才补间。 */

    test("深浅色切换时颜色不补间") {
        runComposeUiTest {
            var appearance by mutableStateOf(Appearance.DARK)
            // 每次重组后的实际颜色：动画期间会逐帧变化，正好用来判断有没有过渡
            val seen = mutableListOf<Color>()

            setContent {
                LucernaTheme(appearance) {
                    val color by animateThemeColorAsState(
                        targetValue = LucernaColors.PanelTop,
                        animationSpec = tween(durationMillis = 400),
                        label = "themeSwitch",
                    )
                    SideEffect { seen += color }
                }
            }
            waitForIdle()
            val dark = seen.last()

            appearance = Appearance.LIGHT
            waitForIdle()
            val light = seen.last()
            (light) shouldNotBe (dark)
            // 切换主题后的第一帧就已经是浅色，而不是从深色渐变的中间值
            (seen.first { it != dark }) shouldBe (light)
        }
    }
})
