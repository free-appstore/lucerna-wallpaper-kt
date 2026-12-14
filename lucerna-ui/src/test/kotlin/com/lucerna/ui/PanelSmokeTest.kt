package com.lucerna.ui

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.percentOffset
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.lucerna.core.AppInfo
import com.lucerna.core.actions.WallpaperActions
import com.lucerna.core.media.Importer
import com.lucerna.core.media.MediaFormats
import com.lucerna.core.media.VideoThumbnail
import com.lucerna.core.media.VideoThumbnailer
import com.lucerna.core.model.Appearance
import com.lucerna.core.model.ColorFill
import com.lucerna.core.model.ColorKind
import com.lucerna.core.model.Language
import com.lucerna.core.model.LibraryData
import com.lucerna.core.model.Rgb
import com.lucerna.core.model.TrayIconStyle
import com.lucerna.core.model.WallpaperItem
import com.lucerna.core.model.WallpaperType
import com.lucerna.core.paths.AppPaths
import com.lucerna.db.LucernaDb
import com.lucerna.ui.i18n.TranslationKeys
import com.lucerna.ui.panel.LucernaPanel
import com.lucerna.ui.state.LucernaState
import com.lucerna.ui.state.PreviewRequest
import com.lucerna.ui.state.MineFilter
import com.lucerna.ui.state.PanelTab
import com.lucerna.ui.state.SettingsSubpage
import com.lucerna.ui.theme.LucernaTheme
import java.io.File
import java.nio.file.Files
import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.floats.plusOrMinus

@OptIn(ExperimentalTestApi::class)
class PanelSmokeTest : FunSpec({
    test("四个分页可以切换且色彩编辑器可用") {
        runComposeUiTest {
            val root = Files.createTempDirectory("lucerna-ui-smoke").toFile()
            val paths = AppPaths.at(root).also { it.ensure() }
            val actions = RecordingActions()
            val db = LucernaDb.inMemory()
            val library = db.libraryStore
            val state = LucernaState(
                paths = paths,
                settingsStore = db.settingsStore,
                libraryStore = library,
                actions = actions,
                importer = Importer(paths, library),
            )

            setContent {
                LucernaTheme(state.settings.appearance) {
                    LucernaPanel(
                        state = state,
                        modifier = Modifier.size(392.dp, 752.dp),
                    )
                }
            }

            // 我的页
            onNodeWithText("我的").assertExists()
            onNodeWithText("图库还是空的").assertExists()

            // 色彩页：默认渐变，切到色阶后出现阶数输入
            onNodeWithText("颜色").performClick()
            onNodeWithText("渐变").assertExists()
            onNodeWithText("添加并应用").assertExists()
            onNodeWithText("应用颜色壁纸").assertDoesNotExist()
            onNodeWithText("阶数").assertDoesNotExist()
            onNodeWithText("色阶").performClick()
            onNodeWithText("阶数").assertExists()

            // 设置页
            onNodeWithText("设置").performClick()
            onNodeWithText("视频声音").assertExists()
            onNodeWithText("登录时启动").assertExists()
            onNodeWithText("屏幕保护程序").assertExists()
            onNodeWithText("语言").assertExists()
            // 菜单栏图标样式：默认彩色，点「单色」后切换
            onNodeWithText("菜单栏图标").assertExists()
            onNodeWithText("单色").performClick()
            (state.settings.trayIconStyle) shouldBe (TrayIconStyle.MONO)
            (actions.trayIconStyles.last()) shouldBe (TrayIconStyle.MONO)
            // 深浅色主题：默认深色，点「浅色」立即生效
            (state.settings.appearance) shouldBe (Appearance.DARK)
            onNodeWithText("界面主题").assertExists()
            onNodeWithText("浅色").performClick()
            (state.settings.appearance) shouldBe (Appearance.LIGHT)

            // 导入页
            onNodeWithText("导入").performClick()
            onNodeWithText("全部").assertExists()
        }
    }

    test("色彩预览显示全部颜色，两端色点控制角度") {
        runComposeUiTest {
            val root = Files.createTempDirectory("lucerna-ui-color-preview").toFile()
            val paths = AppPaths.at(root).also { it.ensure() }
            val db = LucernaDb.inMemory()
            val library = db.libraryStore
            val state = LucernaState(
                paths = paths,
                settingsStore = db.settingsStore,
                libraryStore = library,
                actions = RecordingActions(),
                importer = Importer(paths, library),
            )
            // 三个颜色：中间色点用来验证沿轴拖动，两端色点用来验证控制角度
            state.updateColorDraft(
                ColorFill(
                    kind = ColorKind.GRADIENT,
                    colors = listOf(Rgb.of(0xFF0000), Rgb.of(0x00FF00), Rgb.of(0x0000FF)),
                    angle = 90f,
                ),
            )

            setContent {
                LucernaTheme {
                    LucernaPanel(
                        state = state,
                        modifier = Modifier.size(392.dp, 752.dp),
                    )
                }
            }
            onNodeWithText("颜色").performClick()
            (state.colorDraft.angle) shouldBe (90f)

            val preview = onNodeWithContentDescription("颜色预览")

            // 90° 时最后一个色点在预览底部；把它拖到右侧，角度应变成 0°
            preview.performMouseInput {
                moveTo(Offset(centerX, height - 11.dp.toPx()))
                press()
                moveTo(Offset(centerX + 90f, centerY), delayMillis = 100L)
                release()
            }
            waitForIdle()
            val endpointAngle = state.colorDraft.angle % 360f
            (endpointAngle < 2f || endpointAngle > 358f).shouldBe(true, "拖动端点后方向应接近 0°，实际 $endpointAngle")

            // 0° 时中间色点在预览中心；沿渐变轴拖到 25%，只改变它的位置，不改变两端
            preview.performMouseInput {
                val inset = 11.dp.toPx()
                moveTo(Offset(centerX, centerY))
                press()
                moveTo(Offset(inset + (width - inset * 2f) * 0.25f, centerY), delayMillis = 100L)
                release()
            }
            waitForIdle()
            (state.colorDraft.stops.size) shouldBe (3)
            (state.colorDraft.stops[0]) shouldBe (0f)
            (state.colorDraft.stops[1]) shouldBe ((0.25f) plusOrMinus (0.08f))
            (state.colorDraft.stops[2]) shouldBe (1f)

            // 空白处拖动仍然可以改方向：从上方拖到左侧 → 180°
            preview.performMouseInput {
                val inset = 11.dp.toPx()
                moveTo(Offset(centerX, inset + 10f))
                press()
                moveTo(Offset(inset + 10f, centerY), delayMillis = 100L)
                release()
            }
            waitForIdle()
            val blankAngle = state.colorDraft.angle % 360f
            (blankAngle > 178f && blankAngle < 182f).shouldBe(true, "空白处拖动后方向应接近 180°，实际 $blankAngle")

            // 180° 时第一个色点在预览右侧边缘；把它拖到下方 → 270°，验证起点色点也能控制角度
            preview.performMouseInput {
                moveTo(Offset(width - 11.dp.toPx(), centerY))
                press()
                moveTo(Offset(centerX, centerY + 90f), delayMillis = 100L)
                release()
            }
            waitForIdle()
            val firstAngle = state.colorDraft.angle % 360f
            (firstAngle > 268f && firstAngle < 272f).shouldBe(true, "拖动起点色点后方向应接近 270°，实际 $firstAngle")
        }
    }

    test("我的页按图片视频色彩切换") {
        runComposeUiTest {
            val root = Files.createTempDirectory("lucerna-ui-sections").toFile()
            val paths = AppPaths.at(root).also { it.ensure() }
            val actions = RecordingActions()
            val db = LucernaDb.inMemory()
            val library = db.libraryStore
            library.save(
                LibraryData(
                    listOf(
                        WallpaperItem("p1", "one.png", WallpaperType.IMAGE, "/tmp/one.png", 1),
                        WallpaperItem("p2", "two.png", WallpaperType.IMAGE, "/tmp/two.png", 2),
                        WallpaperItem("v1", "clip.mp4", WallpaperType.VIDEO, "/tmp/clip.mp4", 3),
                    ),
                ),
            )
            val state = LucernaState(
                paths = paths,
                settingsStore = db.settingsStore,
                libraryStore = library,
                actions = actions,
                importer = Importer(paths, library),
            )
            state.addAndApplyColor(ColorFill(kind = ColorKind.STEPS, steps = 8))

            setContent {
                LucernaTheme {
                    LucernaPanel(
                        state = state,
                        modifier = Modifier.size(392.dp, 752.dp),
                    )
                }
            }

            // 顶部二级分类带数量；默认显示图片
            onNodeWithText("图片 2").assertExists()
            onNodeWithText("视频 1").assertExists()
            onNodeWithText("颜色 1").assertExists()
            // 卡片只显示格式、尺寸、大小，不再显示文件名
            onAllNodesWithText("PNG").assertCountEquals(2)
            onNodeWithText("one.png").assertDoesNotExist()
            onNodeWithText("clip.mp4").assertDoesNotExist()

            // 切到视频：只显示视频
            onNodeWithText("视频 1").performClick()
            (state.mineFilter) shouldBe (MineFilter.VIDEO)
            onNodeWithText("MP4").assertExists()
            onNodeWithText("clip.mp4").assertDoesNotExist()
            onNodeWithText("one.png").assertDoesNotExist()

            // 切到色彩：只显示色彩壁纸；类别在左，颜色数 / 角度 / 阶数在右
            onNodeWithText("颜色 1").performClick()
            (state.mineFilter) shouldBe (MineFilter.COLOR)
            onNodeWithText("色阶").assertExists()
            onNodeWithText("clip.mp4").assertDoesNotExist()

            // 切回图片
            onNodeWithText("图片 2").performClick()
            onAllNodesWithText("PNG").assertCountEquals(2)
        }
    }

    test("悬停移除按钮删除卡片且不会应用壁纸") {
        runComposeUiTest {
            val root = Files.createTempDirectory("lucerna-ui-card-remove").toFile()
            val paths = AppPaths.at(root).also { it.ensure() }
            val actions = RecordingActions()
            val db = LucernaDb.inMemory()
            val library = db.libraryStore
            val item = WallpaperItem("p1", "one.png", WallpaperType.IMAGE, "/tmp/one.png", 1, 640, 360)
            library.save(LibraryData(listOf(item)))
            val state = LucernaState(paths, db.settingsStore, library, actions, Importer(paths, library))

            setContent {
                LucernaTheme {
                    LucernaPanel(
                        state = state,
                        modifier = Modifier.size(392.dp, 752.dp),
                    )
                }
            }

            onNodeWithContentDescription("one.png").performMouseInput { moveTo(center) }
            onNodeWithContentDescription("从图库移除", useUnmergedTree = true).performClick()

            (state.items.isEmpty()).shouldBe(true)
            (actions.appliedItems.isEmpty()).shouldBe(true)
            (state.pendingRemoval != null).shouldBe(true)

            onNodeWithContentDescription("还原").performClick()
            (state.items) shouldBe (listOf(item))
        }
    }

    test("移除条目后可以撤销") {
        val root = Files.createTempDirectory("lucerna-ui-undo").toFile()
        val paths = AppPaths.at(root).also { it.ensure() }
        val actions = RecordingActions()
        val db = LucernaDb.inMemory()
        val library = db.libraryStore
        val item = WallpaperItem("p1", "one.png", WallpaperType.IMAGE, "/tmp/one.png", 1)
        library.save(LibraryData(listOf(item)))
        val state = LucernaState(paths, db.settingsStore, library, actions, Importer(paths, library))
        val fill = ColorFill(kind = ColorKind.GRADIENT, angle = 45f)
        state.addAndApplyColor(fill)

        // 图片：移除后保留撤销状态，撤销能回到图库
        state.removeItem(item)
        (state.items.isEmpty()).shouldBe(true)
        (state.pendingRemoval != null).shouldBe(true)
        state.undoRemoval()
        (state.items) shouldBe (listOf(item))
        (state.pendingRemoval == null).shouldBe(true)

        // 色彩：移除后撤销回到原来的位置
        state.removeSavedColor(fill)
        (state.savedColors.isEmpty()).shouldBe(true)
        state.undoRemoval()
        (state.savedColors) shouldBe (listOf(fill))
    }

    test("应用色彩会写设置并触发动作为色阶") {
        val root = Files.createTempDirectory("lucerna-ui-state").toFile()
        val paths = AppPaths.at(root).also { it.ensure() }
        val actions = RecordingActions()
        val db = LucernaDb.inMemory()
        val library = db.libraryStore
        val settings = db.settingsStore
        val state = LucernaState(paths, settings, library, actions, Importer(paths, library))

        val fill = ColorFill(kind = ColorKind.STEPS, steps = 8)
        state.updateColorDraft(fill)
        state.applyColor(fill)

        (settings.load().colorFill.kind) shouldBe (ColorKind.STEPS)
        (settings.load().colorFill.steps) shouldBe (8)
        (actions.appliedColors.size) shouldBe (1)
        // 切换壁纸不再弹底部提示
        (state.toast == null).shouldBe(true)
    }

    test("色彩页正好铺满面板且阶数输入受范围约束") {
        runComposeUiTest {
            val root = Files.createTempDirectory("lucerna-ui-fit").toFile()
            val paths = AppPaths.at(root).also { it.ensure() }
            val actions = RecordingActions()
            val db = LucernaDb.inMemory()
            val library = db.libraryStore
            val state = LucernaState(paths, db.settingsStore, library, actions, Importer(paths, library))
            state.selectTab(PanelTab.COLOR)
            state.updateColorDraft(
                ColorFill(
                    kind = ColorKind.STEPS,
                    colors = listOf(Rgb(0.9f, 0.4f, 0.2f), Rgb(0.2f, 0.4f, 0.9f), Rgb(0.3f, 0.8f, 0.5f)),
                    steps = 5,
                ),
            )

            setContent {
                LucernaTheme {
                    LucernaPanel(
                        state = state,
                        modifier = Modifier.size(392.dp, 752.dp),
                    )
                }
            }

            // 预览固定 16:9
            val preview = onNodeWithContentDescription("颜色预览").getUnclippedBoundsInRoot()
            ((preview.right - preview.left).value) shouldBe ((360f) plusOrMinus (0.5f))
            ((preview.bottom - preview.top).value) shouldBe ((202.5f) plusOrMinus (0.5f))

            // 方向、阶数与按钮都在面板内，底部不需要滚动
            val steps = onNodeWithText("阶数").getUnclippedBoundsInRoot()
            val button = onNodeWithText("添加并应用").getUnclippedBoundsInRoot()
            (button.bottom.value in 700f..750f).shouldBe(true)
            // 底部留白与左右两侧一致：按钮距右、距底都是 16dp
            (button.right.value) shouldBe ((376f) plusOrMinus (0.5f))
            (button.bottom.value) shouldBe ((736f) plusOrMinus (0.5f))
            (steps.bottom.value < button.top.value).shouldBe(true)

            // 角度 / 阶数并排，两个 label 顶部对齐（左右各自距卡片 10dp）
            val angleLabel = onNodeWithText("角度").getUnclippedBoundsInRoot()
            (steps.top.value) shouldBe ((angleLabel.top.value) plusOrMinus (0.5f))

            // 左下角刷新按钮：方形，高度与右侧主按钮一致
            val randomButton = onNodeWithContentDescription("随机配色").getUnclippedBoundsInRoot()
            val randomHeight = (randomButton.bottom - randomButton.top).value
            (randomHeight) shouldBe ((38f) plusOrMinus (0.5f))
            ((randomButton.right - randomButton.left).value) shouldBe ((randomHeight) plusOrMinus (0.5f))
            (randomButton.bottom.value) shouldBe ((button.bottom.value) plusOrMinus (0.5f))

            // 阶数输入框：2–20，且不少于 3 个颜色
            // 文本输入走 TextFieldState + snapshotFlow，写回草稿要等一帧
            onNodeWithText("5").performTextReplacement("12")
            waitForIdle()
            (state.colorDraft.steps) shouldBe (12)
            onNodeWithText("12").performTextReplacement("30")
            waitForIdle()
            (state.colorDraft.steps) shouldBe (12)
            onNodeWithText("30").performTextReplacement("2")
            waitForIdle()
            (state.colorDraft.steps) shouldBe (12)
            onNodeWithText("2").performTextReplacement("3")
            waitForIdle()
            (state.colorDraft.steps) shouldBe (3)

            // 随机按钮：只换编辑区里的配色，不直接改壁纸；类型必须保持色阶
            onNodeWithContentDescription("随机配色").performClick()
            (actions.appliedColors.size) shouldBe (0)
            (state.colorDraft.kind) shouldBe (ColorKind.STEPS)
            (state.colorDraft.colors.size in 2..5).shouldBe(true)

            // 只有点「添加并应用」才真正换壁纸
            onNodeWithText("添加并应用").performClick()
            (actions.appliedColors.size) shouldBe (1)
        }
    }

    test("阶数可以用上下按钮调节") {
        runComposeUiTest {
            val root = Files.createTempDirectory("lucerna-ui-steps").toFile()
            val paths = AppPaths.at(root).also { it.ensure() }
            val db = LucernaDb.inMemory()
            val library = db.libraryStore
            val state = LucernaState(paths, db.settingsStore, library, RecordingActions(), Importer(paths, library))
            state.selectTab(PanelTab.COLOR)
            state.updateColorDraft(
                ColorFill(
                    kind = ColorKind.STEPS,
                    colors = listOf(Rgb(0.2f, 0.4f, 0.8f), Rgb(0.9f, 0.1f, 0.1f)),
                    steps = 4,
                ),
            )

            setContent {
                LucernaTheme {
                    LucernaPanel(
                        state = state,
                        modifier = Modifier.size(392.dp, 752.dp),
                    )
                }
            }

            // 输入框先拿到焦点，再点上下按钮：框里的数字必须跟着变
            onNodeWithText("4").performClick()
            onNodeWithContentDescription("阶数加一").performClick()
            (state.colorDraft.steps) shouldBe (5)
            onNodeWithText("5").assertExists()
            onNodeWithContentDescription("阶数减一").performClick()
            (state.colorDraft.steps) shouldBe (4)
            onNodeWithText("4").assertExists()
            onNodeWithText("5").assertDoesNotExist()
        }
    }

    test("颜色输入支持十六进制和十进制切换") {
        runComposeUiTest {
            val root = Files.createTempDirectory("lucerna-ui-hex").toFile()
            val paths = AppPaths.at(root).also { it.ensure() }
            val db = LucernaDb.inMemory()
            val library = db.libraryStore
            val state = LucernaState(paths, db.settingsStore, library, RecordingActions(), Importer(paths, library))
            state.selectTab(PanelTab.COLOR)
            state.updateColorDraft(
                ColorFill(
                    kind = ColorKind.STEPS,
                    colors = listOf(Rgb(0.2f, 0.4f, 0.8f), Rgb(0.9f, 0.1f, 0.1f)),
                    steps = 4,
                ),
            )

            setContent {
                LucernaTheme {
                    LucernaPanel(
                        state = state,
                        modifier = Modifier.size(392.dp, 752.dp),
                    )
                }
            }

            // 十六进制：'#' 前缀 + 6 位色值
            onNodeWithText("#").assertExists()
            onNodeWithText("3366CC").assertExists()
            onAllNodesWithText("R").assertCountEquals(1)

            // 十进制：R / G / B 三个输入框（滑杆标签 + 输入框标签各一个）
            onNodeWithText("10进制").performClick()
            onAllNodesWithText("R").assertCountEquals(2)
            onAllNodesWithText("102").assertCountEquals(2)
        }
    }

    test("拖动分量滑杆只修改当前选中的颜色") {
        runComposeUiTest {
            val root = Files.createTempDirectory("lucerna-ui-slider").toFile()
            val paths = AppPaths.at(root).also { it.ensure() }
            val db = LucernaDb.inMemory()
            val library = db.libraryStore
            val state = LucernaState(paths, db.settingsStore, library, RecordingActions(), Importer(paths, library))
            state.selectTab(PanelTab.COLOR)
            val first = Rgb(0.2f, 0.4f, 0.8f)
            val second = Rgb(0.9f, 0.3f, 0.1f)
            state.updateColorDraft(ColorFill(kind = ColorKind.STEPS, colors = listOf(first, second), steps = 4))

            setContent {
                LucernaTheme {
                    LucernaPanel(
                        state = state,
                        modifier = Modifier.size(392.dp, 752.dp),
                    )
                }
            }

            // 先切到第二个颜色，再拖 R：不应写回第一个颜色，也不该改动 G / B
            state.selectedColorIndex = 1
            waitForIdle()
            onNodeWithContentDescription("R 分量滑杆").performTouchInput { click(percentOffset(0.8f, 0.5f)) }
            waitForIdle()

            (state.colorDraft.colors[0]) shouldBe (first)
            val changed = state.colorDraft.colors[1]
            (changed.r > 0.7f).shouldBe(true)
            (changed.g) shouldBe (second.g)
            (changed.b) shouldBe (second.b)
        }
    }

    test("删除选中的颜色不会少于最小值") {
        val root = Files.createTempDirectory("lucerna-ui-color-delete").toFile()
        val paths = AppPaths.at(root).also { it.ensure() }
        val db = LucernaDb.inMemory()
        val library = db.libraryStore
        val state = LucernaState(paths, db.settingsStore, library, RecordingActions(), Importer(paths, library))

        // 渐变 / 色阶至少 2 色：3 个颜色时删掉中间那个，选中下标回到新的范围
        state.updateColorDraft(
            ColorFill(
                kind = ColorKind.GRADIENT,
                colors = listOf(Rgb.of(0xFF0000), Rgb.of(0x00FF00), Rgb.of(0x0000FF)),
            ),
        )
        state.selectedColorIndex = 2
        (state.removeSelectedColor()).shouldBe(true)
        (state.colorDraft.colors.size) shouldBe (2)
        (state.colorDraft.colors) shouldBe (listOf(Rgb.of(0xFF0000), Rgb.of(0x00FF00)))
        (state.selectedColorIndex) shouldBe (1)

        // 到下限后再删无效，颜色列表原样不动
        (state.removeSelectedColor()).shouldBe(false)
        (state.colorDraft.colors.size) shouldBe (2)

        // 纯色只有 1 个颜色，任何情况下都不能删
        state.updateColorDraft(ColorFill(kind = ColorKind.SOLID, colors = listOf(Rgb.of(0x3366CC))))
        (state.removeSelectedColor()).shouldBe(false)
        (state.colorDraft.colors.size) shouldBe (1)
    }

    test("预览色点和颜色色块选中后按删除键可以删色") {
        runComposeUiTest {
            val root = Files.createTempDirectory("lucerna-ui-color-key").toFile()
            val paths = AppPaths.at(root).also { it.ensure() }
            val db = LucernaDb.inMemory()
            val library = db.libraryStore
            val state = LucernaState(paths, db.settingsStore, library, RecordingActions(), Importer(paths, library))
            state.updateColorDraft(
                ColorFill(
                    kind = ColorKind.GRADIENT,
                    colors = listOf(
                        Rgb.of(0xFF0000),
                        Rgb.of(0x00FF00),
                        Rgb.of(0x0000FF),
                        Rgb.of(0xFFFF00),
                    ),
                    angle = 0f,
                ),
            )
            state.selectTab(PanelTab.COLOR)

            setContent {
                LucernaTheme {
                    LucernaPanel(
                        state = state,
                        modifier = Modifier.size(392.dp, 752.dp),
                    )
                }
            }

            // 预览：0° 时第 3 个色点在轴上的 2/3 处，点中它再按 Delete
            val preview = onNodeWithContentDescription("颜色预览")
            preview.performMouseInput {
                val inset = 11.dp.toPx()
                moveTo(Offset(inset + (width - inset * 2f) * (2f / 3f), centerY))
                press()
                release()
            }
            waitForIdle()
            (state.selectedColorIndex) shouldBe (2)
            preview.performKeyInput { pressKey(Key.Delete) }
            waitForIdle()
            (state.colorDraft.colors.size) shouldBe (3)
            (state.colorDraft.colors) shouldBe (listOf(Rgb.of(0xFF0000), Rgb.of(0x00FF00), Rgb.of(0xFFFF00)))

            // 颜色列表：点第二个色块选中，再按 Backspace
            onNodeWithContentDescription("颜色 2").performClick()
            waitForIdle()
            (state.selectedColorIndex) shouldBe (1)
            onNodeWithContentDescription("颜色 2").performKeyInput { pressKey(Key.Backspace) }
            waitForIdle()
            (state.colorDraft.colors.size) shouldBe (2)

            // 只剩 2 个颜色：再按删除键不会继续删
            onNodeWithContentDescription("颜色 1").performKeyInput { pressKey(Key.Delete) }
            waitForIdle()
            (state.colorDraft.colors.size) shouldBe (2)

            // 焦点在色值输入框里时，Backspace 只删字符，不会把颜色删掉
            onNodeWithText("FFFF00").performClick()
            onNodeWithText("FFFF00").performKeyInput { pressKey(Key.Backspace) }
            waitForIdle()
            (state.colorDraft.colors.size) shouldBe (2)
        }
    }

    test("点击预览线条会在那个位置新增颜色") {
        runComposeUiTest {
            val root = Files.createTempDirectory("lucerna-ui-color-insert").toFile()
            val paths = AppPaths.at(root).also { it.ensure() }
            val db = LucernaDb.inMemory()
            val library = db.libraryStore
            val state = LucernaState(paths, db.settingsStore, library, RecordingActions(), Importer(paths, library))
            state.updateColorDraft(
                ColorFill(
                    kind = ColorKind.GRADIENT,
                    colors = listOf(Rgb.of(0xFF0000), Rgb.of(0x0000FF)),
                    angle = 0f,
                ),
            )
            state.selectTab(PanelTab.COLOR)

            setContent {
                LucernaTheme {
                    LucernaPanel(
                        state = state,
                        modifier = Modifier.size(392.dp, 752.dp),
                    )
                }
            }

            // 0° 时线条就是预览的水平中线：在 25% 处单击
            val preview = onNodeWithContentDescription("颜色预览")
            preview.performMouseInput {
                val inset = 11.dp.toPx()
                moveTo(Offset(inset + (width - inset * 2f) * 0.25f, centerY))
                press()
                release()
            }
            waitForIdle()

            (state.colorDraft.colors.size) shouldBe (3)
            (state.selectedColorIndex) shouldBe (1)
            // 新颜色就是那个位置原本的颜色：红 → 蓝 在 25% 处是 (0.75, 0, 0.25)
            val inserted = state.colorDraft.colors[1]
            (abs(inserted.r - 0.75f) < 0.01f).shouldBe(true, "插入的颜色应取自线条，实际 $inserted")
            (abs(inserted.b - 0.25f) < 0.01f).shouldBe(true, "插入的颜色应取自线条，实际 $inserted")
            (state.colorDraft.stops.first()) shouldBe (0f)
            (abs(state.colorDraft.stops[1] - 0.25f) < 0.01f).shouldBe(true, "新色点应落在点击的位置")
            (state.colorDraft.stops.last()) shouldBe (1f)

            // 线条之外的空白单击（没有拖动）不会加色
            preview.performMouseInput {
                moveTo(Offset(centerX, 20.dp.toPx()))
                press()
                release()
            }
            waitForIdle()
            (state.colorDraft.colors.size) shouldBe (3)
        }
    }

    test("添加并应用会把色彩存进我的色彩列表") {
        val root = Files.createTempDirectory("lucerna-ui-colors").toFile()
        val paths = AppPaths.at(root).also { it.ensure() }
        val actions = RecordingActions()
        val db = LucernaDb.inMemory()
        val library = db.libraryStore
        val settings = db.settingsStore
        val state = LucernaState(paths, settings, library, actions, Importer(paths, library))

        val fill = ColorFill(kind = ColorKind.SOLID, colors = listOf(Rgb(0.2f, 0.4f, 0.8f)))
        state.updateColorDraft(fill)
        state.addAndApplyColor(fill)

        (state.savedColors) shouldBe (listOf(fill))
        (settings.load().savedColors) shouldBe (listOf(fill))
        (settings.load().colorFill) shouldBe (fill)
        (actions.appliedColors.size) shouldBe (1)
        (state.activeColor) shouldBe (fill)
        // 添加并应用也算切换壁纸，不再弹底部提示
        (state.toast == null).shouldBe(true)

        // 同一份色彩再点一次不会重复入列
        state.addAndApplyColor(fill)
        (state.savedColors.size) shouldBe (1)

        // 新的一份排在最前
        val second = fill.copy(colors = listOf(Rgb(0.9f, 0.3f, 0.1f)))
        state.addAndApplyColor(second)
        (state.savedColors) shouldBe (listOf(second, fill))

        // 移除后列表与磁盘同步，正在使用的壁纸保持不动
        state.removeSavedColor(fill)
        (state.savedColors) shouldBe (listOf(second))
        (settings.load().savedColors) shouldBe (listOf(second))
        (settings.load().colorFill) shouldBe (second)
    }

    test("添加并应用后我的页能在色彩分类看到") {
        runComposeUiTest {
            val root = Files.createTempDirectory("lucerna-ui-color-grid").toFile()
            val paths = AppPaths.at(root).also { it.ensure() }
            val actions = RecordingActions()
            val db = LucernaDb.inMemory()
            val library = db.libraryStore
            val settings = db.settingsStore
            val state = LucernaState(paths, settings, library, actions, Importer(paths, library))

            state.addAndApplyColor(ColorFill(kind = ColorKind.SOLID, colors = listOf(Rgb(0.2f, 0.4f, 0.8f))))

            setContent {
                LucernaTheme {
                    LucernaPanel(
                        state = state,
                        modifier = Modifier.size(392.dp, 752.dp),
                    )
                }
            }

            // 只有色彩时默认停在「图片」，切到「色彩」才能看到
            onNodeWithText("图片 0").assertExists()
            onNodeWithText("颜色 1").performClick()
            onNodeWithText("使用中").assertExists()

            // 右键「编辑」会回到色彩页，并进入编辑模式
            val saved = state.savedColors.single()
            state.editColor(saved)
            (state.tab) shouldBe (PanelTab.COLOR)
            (state.colorDraft) shouldBe (saved)
            (state.colorEdit).shouldNotBeNull()
        }
    }

    test("编辑保存的色彩时只能取消或修改且其它分页被锁住") {
        runComposeUiTest {
            val root = Files.createTempDirectory("lucerna-ui-color-edit").toFile()
            val paths = AppPaths.at(root).also { it.ensure() }
            val actions = RecordingActions()
            val db = LucernaDb.inMemory()
            val library = db.libraryStore
            val state = LucernaState(paths, db.settingsStore, library, actions, Importer(paths, library))
            val first = ColorFill(kind = ColorKind.SOLID, colors = listOf(Rgb(0.9f, 0.3f, 0.2f)))
            val second = ColorFill(kind = ColorKind.GRADIENT, angle = 45f)
            state.addAndApplyColor(first)
            state.addAndApplyColor(second)
            // 当前壁纸换回第一条：编辑第二条时不应重新应用壁纸
            state.applyColor(first)
            val appliedBefore = actions.appliedColors.toList()

            setContent {
                LucernaTheme {
                    LucernaPanel(
                        state = state,
                        modifier = Modifier.size(392.dp, 752.dp),
                    )
                }
            }

            // 进入编辑前分页可以正常切换（用来对照下面的禁用态）
            onNodeWithText("设置").assertIsEnabled()

            state.editColor(second)
            waitForIdle()
            (state.tab) shouldBe (PanelTab.COLOR)
            (state.colorEdit).shouldNotBeNull()

            // 底部只有一个「取消」和一个「修改」，没有随机配色 / 添加并应用
            onNodeWithText("取消").assertExists()
            onNodeWithText("修改").assertExists()
            onNodeWithText("添加并应用").assertDoesNotExist()

            // 其它三个分页是禁用态，点了也留在色彩页
            onNodeWithText("我的").assertIsNotEnabled()
            onNodeWithText("导入").assertIsNotEnabled()
            onNodeWithText("设置").assertIsNotEnabled()
            state.selectTab(PanelTab.MINE)
            (state.tab) shouldBe (PanelTab.COLOR)

            // 取消：回到「我的」，保存列表与草稿都还原
            onNodeWithText("取消").performClick()
            waitForIdle()
            (state.tab) shouldBe (PanelTab.MINE)
            (state.savedColors) shouldBe (listOf(second, first))
            (state.settings.colorFill) shouldBe (first)
            (state.colorDraft) shouldBe (first)
            (actions.appliedColors) shouldBe (appliedBefore)

            // 重新进入编辑并修改：原位替换，不新增；不是当前壁纸，不重新应用
            val modifiedSecond = second.copy(angle = 180f).normalized()
            state.editColor(second)
            state.updateColorDraft(modifiedSecond)
            waitForIdle()
            onNodeWithText("修改").performClick()
            waitForIdle()
            (state.tab) shouldBe (PanelTab.MINE)
            (state.savedColors) shouldBe (listOf(modifiedSecond, first))
            (actions.appliedColors) shouldBe (appliedBefore)

            // 编辑当前壁纸：修改后同步更新色彩并重新应用到桌面
            val modifiedFirst = first.copy(colors = listOf(Rgb(0.1f, 0.2f, 0.9f))).normalized()
            state.editColor(first)
            state.updateColorDraft(modifiedFirst)
            waitForIdle()
            onNodeWithText("修改").performClick()
            waitForIdle()
            (state.tab) shouldBe (PanelTab.MINE)
            (state.savedColors) shouldBe (listOf(modifiedSecond, modifiedFirst))
            (state.settings.colorFill) shouldBe (modifiedFirst)
            (actions.appliedColors.last()) shouldBe (modifiedFirst)
        }
    }

    test("设置页可以调整视频播放速度") {
        runComposeUiTest {
            val root = Files.createTempDirectory("lucerna-ui-video-speed").toFile()
            val paths = AppPaths.at(root).also { it.ensure() }
            val actions = RecordingActions()
            val db = LucernaDb.inMemory()
            val library = db.libraryStore
            val state = LucernaState(
                paths = paths,
                settingsStore = db.settingsStore,
                libraryStore = library,
                actions = actions,
                importer = Importer(paths, library),
            )
            state.selectTab(PanelTab.SETTINGS)

            setContent {
                LucernaTheme {
                    LucernaPanel(
                        state = state,
                        modifier = Modifier.size(392.dp, 752.dp),
                    )
                }
            }

            onNodeWithText("播放速度").assertExists()
            onNodeWithContentDescription("视频播放速度").performTouchInput {
                click(percentOffset(0.75f, 0.5f))
            }

            (state.settings.videoSpeed) shouldBe (2f)
            (actions.videoSpeeds) shouldBe (listOf(2f))

            // 「清理内存」是设置页最后一项，懒加载列表要先滚过去才会组合出来
            onNode(hasScrollAction()).performScrollToNode(hasText("清理内存"))
            onNode(hasScrollAction()).performTouchInput {
                swipeUp(startY = bottom - 1f, endY = bottom - 3000f)
            }
            waitForIdle()
            // 滚到底部时，最后一张卡片距面板底部也是 16dp；卡片内边距 4dp，
            // 所以整行（含自身 9dp 内边距）的底边压在这张卡片的内容底边上。
            val lastRow = onNodeWithContentDescription("清理内存")
            (lastRow.getUnclippedBoundsInRoot().bottom.value) shouldBe ((732f) plusOrMinus (1f))
        }
    }

    test("壁纸分组可以进入格式支持页面并返回") {
        runComposeUiTest {
            val root = Files.createTempDirectory("lucerna-ui-formats").toFile()
            val paths = AppPaths.at(root).also { it.ensure() }
            val db = LucernaDb.inMemory()
            val library = db.libraryStore
            val state = LucernaState(
                paths = paths,
                settingsStore = db.settingsStore,
                libraryStore = library,
                actions = RecordingActions(),
                importer = Importer(paths, library),
            )
            state.selectTab(PanelTab.SETTINGS)

            setContent {
                LucernaTheme {
                    LucernaPanel(
                        state = state,
                        modifier = Modifier.size(392.dp, 752.dp),
                    )
                }
            }

            // 原来的「播放」分组改名为「壁纸」，格式支持入口在这个分组的卡片最下面
            onNode(hasScrollAction()).performScrollToNode(hasText("壁纸"))
            onNodeWithText("壁纸").assertExists()
            onNodeWithText("播放").assertDoesNotExist()
            // 入口右侧是图片 / 视频的格式数量摘要，数字和 MediaFormats 一致
            val summary = state.strings.formatSupportSummary(
                images = MediaFormats.IMAGE_EXTENSIONS.size,
                videos = MediaFormats.VIDEO_EXTENSIONS.size,
            )
            onNodeWithText(summary).assertExists()

            // 整行可点区域（也就是悬停底色）的左右边距必须和「语言」入口一致：
            // 两个入口都在 4dp 内边距的卡片里，行自身的 10dp 内边距只影响文字
            val languageRow = onNodeWithContentDescription("语言").getUnclippedBoundsInRoot()
            onNode(hasScrollAction()).performScrollToNode(hasText("格式支持"))
            val formatRow = onNodeWithContentDescription("格式支持").getUnclippedBoundsInRoot()
            (formatRow.left.value) shouldBe ((languageRow.left.value) plusOrMinus (0.5f))
            (formatRow.right.value) shouldBe ((languageRow.right.value) plusOrMinus (0.5f))

            onNodeWithContentDescription("格式支持").performClick()
            (state.subpage) shouldBe (SettingsSubpage.FORMATS)

            // 图片和视频两组格式都按 MediaFormats 逐条列出来，扩展名统一大写
            onNodeWithText("图片格式").assertExists()
            onNodeWithText("视频格式").assertExists()
            MediaFormats.IMAGE_EXTENSIONS.forEach { extension ->
                onNodeWithText(extension.uppercase()).assertExists()
            }
            MediaFormats.VIDEO_EXTENSIONS.forEach { extension ->
                onNodeWithText(extension.uppercase()).assertExists()
            }

            // 返回按钮回到设置根页面
            onNodeWithContentDescription("返回").performClick()
            (state.subpage) shouldBe (SettingsSubpage.ROOT)
            onNode(hasScrollAction()).performScrollToNode(hasText("格式支持"))
            onNodeWithContentDescription("格式支持").assertExists()

            // 再进一次，然后切到别的分页：子页面要自动收起，不留在下次进入的设置页里
            onNodeWithContentDescription("格式支持").performClick()
            (state.subpage) shouldBe (SettingsSubpage.FORMATS)
            state.selectTab(PanelTab.MINE)
            (state.subpage) shouldBe (SettingsSubpage.ROOT)
        }
    }

    test("面板顶部显示版本号并且设置页底部可以清理内存") {
        runComposeUiTest {
            val root = Files.createTempDirectory("lucerna-ui-clear-memory").toFile()
            val paths = AppPaths.at(root).also { it.ensure() }
            val actions = RecordingActions()
            val db = LucernaDb.inMemory()
            val library = db.libraryStore
            val state = LucernaState(
                paths = paths,
                settingsStore = db.settingsStore,
                libraryStore = library,
                actions = actions,
                importer = Importer(paths, library),
            )
            state.selectTab(PanelTab.SETTINGS)

            setContent {
                LucernaTheme {
                    LucernaPanel(
                        state = state,
                        modifier = Modifier.size(392.dp, 752.dp),
                    )
                }
            }

            // 版本号是纯文字，跟在面板标题「Lucerna」右侧 12dp，并且和标题 baseline 对齐
            val titleBounds = onNodeWithText("Lucerna").getUnclippedBoundsInRoot()
            val versionBounds = onNodeWithText(AppInfo.VERSION_LABEL).getUnclippedBoundsInRoot()
            (versionBounds.left.value - titleBounds.right.value) shouldBe ((12f) plusOrMinus (0.5f))
            // 字号不同，baseline 对齐后两者底边只相差字体 descent
            (versionBounds.bottom.value) shouldBe ((titleBounds.bottom.value) plusOrMinus (3f))

            // 清理内存和语言入口一样是整行可点的卡片，滚到底部才会组合出来
            onNode(hasScrollAction()).performScrollToNode(hasText("清理内存"))
            // 顶部标题和设置页底部的内存值来自同一个状态，两处显示完全一致
            val memoryText = state.strings.formatMemory(state.usedMemoryMb)
            onNodeWithText(state.strings.panelSubtitle(state.usedMemoryMb), substring = true).assertExists()
            onNodeWithText(memoryText).assertExists()
            onNodeWithContentDescription("清理内存").performClick()

            (actions.memoryTrimCalls) shouldBe (1)
            (state.toast) shouldBe ("已清理内存")
            onNodeWithText("已清理内存").assertExists()
        }
    }

    test("语言列表切换内置语言并可以撤销") {
        runComposeUiTest {
            val root = Files.createTempDirectory("lucerna-ui-language").toFile()
            val paths = AppPaths.at(root).also { it.ensure() }
            val db = LucernaDb.inMemory()
            val library = db.libraryStore
            val state = LucernaState(
                paths = paths,
                settingsStore = db.settingsStore,
                libraryStore = library,
                actions = RecordingActions(),
                importer = Importer(paths, library),
            )
            state.selectTab(PanelTab.SETTINGS)

            setContent {
                LucernaTheme {
                    LucernaPanel(
                        state = state,
                        modifier = Modifier.size(392.dp, 752.dp),
                    )
                }
            }

            // 默认中文；语言设置是一个可以进入列表的行，而不是水平选择条
            (state.settings.language) shouldBe (Language.ZH)
            onNodeWithText("设置").assertExists()
            onNodeWithContentDescription("语言").performClick()
            onNodeWithText("中文").assertExists()
            onNodeWithText("English").assertExists()
            // 语言行统一成 44dp 高（原来内置语言因为只有一行，比自定义语言矮一截）
            onNodeWithText("中文").getUnclippedBoundsInRoot().let { row ->
                (row.bottom.value - row.top.value) shouldBe ((44f) plusOrMinus (0.5f))
            }
            // 内置语言不能删除
            onAllNodesWithContentDescription("删除语言").assertCountEquals(0)

            // 点 English 立即切换整个面板，无需重启
            onNodeWithText("English").performClick()
            (state.settings.language) shouldBe (Language.EN)
            (state.settings.activeLanguageId) shouldBe ("EN")
            onNodeWithText("Settings").assertExists()
            onNodeWithText("Language").assertExists()
            onNodeWithText("设置").assertDoesNotExist()
            (db.settingsStore.load().language) shouldBe (Language.EN)
            (db.settingsStore.load().activeLanguageId) shouldBe ("EN")

            // 底部提示右侧的还原按钮可以撤销切换
            onNodeWithContentDescription("Restore").performClick()
            (state.settings.language) shouldBe (Language.ZH)
            (state.settings.activeLanguageId) shouldBe ("ZH")
            onNodeWithText("语言").assertExists()
        }
    }

    test("自定义语言可以应用完成删除并撤销") {
        runComposeUiTest {
            val root = Files.createTempDirectory("lucerna-ui-custom-language").toFile()
            val paths = AppPaths.at(root).also { it.ensure() }
            val db = LucernaDb.inMemory()
            val library = db.libraryStore
            val state = LucernaState(
                paths = paths,
                settingsStore = db.settingsStore,
                libraryStore = library,
                actions = RecordingActions(),
                importer = Importer(paths, library),
            )
            state.selectTab(PanelTab.SETTINGS)

            setContent {
                LucernaTheme {
                    LucernaPanel(
                        state = state,
                        modifier = Modifier.size(392.dp, 752.dp),
                    )
                }
            }

            onNodeWithContentDescription("语言").performClick()
            onNodeWithContentDescription("添加语言").performClick()

            // key 右侧会列出可用占位符：PANEL_SUBTITLE → MEMORY_SIZE
            onNodeWithText("MEMORY_SIZE").assertExists()

            // 名称一开始是 placeholder，不是实际值；空名称点完成会提示且不创建语言
            onNodeWithText("自定义语言").assertExists()
            onNodeWithText("完成").performClick()
            (state.toast) shouldBe ("请输入语言名称")
            (state.settings.customLanguages.isEmpty()).shouldBe(true)
            (state.languageDraft?.name.isNullOrEmpty()).shouldBe(true)

            // 新语言默认使用当前语言的全部文案；这里改一个 key 验证「应用」只影响界面
            onNodeWithContentDescription("语言名称").performTextReplacement("测试语言")
            onNodeWithContentDescription("TAB_MINE").performTextReplacement("Mine!")
            onNodeWithText("应用").performClick()
            (state.strings.tabLabel(PanelTab.MINE)) shouldBe ("Mine!")
            // 应用只是预览，还没有写进语言列表
            (state.settings.customLanguages.isEmpty()).shouldBe(true)
            // 标签栏和编辑框里的 TAB_MINE 都已经是预览文案
            onAllNodesWithText("Mine!").assertCountEquals(2)

            // 完成才加入语言列表并立即使用
            onNodeWithText("完成").performClick()
            (state.settings.customLanguages.size) shouldBe (1)
            val language = state.settings.customLanguages.single()
            (state.settings.activeLanguageId) shouldBe (language.id)
            (language.name) shouldBe ("测试语言")
            (language.translations["TAB_MINE"]) shouldBe ("Mine!")
            (db.settingsStore.load().activeLanguageId) shouldBe (language.id)
            (db.settingsStore.load().customLanguages.size) shouldBe (1)
            onNodeWithText("测试语言").assertExists()
            // 行里不再有「自定义」小字；自定义语言和内置语言一样只显示一行名称
            onNodeWithText("自定义").assertDoesNotExist()
            onNodeWithText("测试语言").getUnclippedBoundsInRoot().let { row ->
                (row.bottom.value - row.top.value) shouldBe ((44f) plusOrMinus (0.5f))
            }

            // 悬停自定义语言行后行尾出现 close，点击直接删除，并给出可撤销提示
            onNodeWithText("测试语言").performMouseInput { moveTo(center) }
            onNodeWithContentDescription("删除语言", useUnmergedTree = true).performClick()
            (state.settings.customLanguages.isEmpty()).shouldBe(true)
            (state.settings.language) shouldBe (Language.ZH)
            onNodeWithText("测试语言").assertDoesNotExist()
            onNodeWithContentDescription("还原").performClick()
            (state.settings.customLanguages.size) shouldBe (1)
            (state.settings.resolvedLanguageId) shouldBe (language.id)
            (db.settingsStore.load().activeLanguageId) shouldBe (language.id)
            onNodeWithText("测试语言").assertExists()

            // 悬停后行尾的 edit 进入编辑页；完成后原位更新
            onNodeWithText("测试语言").performMouseInput { moveTo(center) }
            onNodeWithContentDescription("编辑语言", useUnmergedTree = true).performClick()
            onNodeWithContentDescription("语言名称").performTextReplacement("测试语言2")
            onNodeWithContentDescription("TAB_MINE").performTextReplacement("Mine2!")
            onNodeWithText("完成").performClick()
            val edited = state.settings.customLanguages.single()
            (edited.id) shouldBe (language.id)
            (edited.name) shouldBe ("测试语言2")
            (edited.translations["TAB_MINE"]) shouldBe ("Mine2!")
            (state.strings.tabLabel(PanelTab.MINE)) shouldBe ("Mine2!")
            onNodeWithText("测试语言2").assertExists()
        }
    }

    test("自定义语言导入只合并且导出包含全部 key") {
        runComposeUiTest {
            val root = Files.createTempDirectory("lucerna-ui-language-json").toFile()
            val paths = AppPaths.at(root).also { it.ensure() }
            val db = LucernaDb.inMemory()
            val library = db.libraryStore
            val actions = RecordingActions()
            val state = LucernaState(
                paths = paths,
                settingsStore = db.settingsStore,
                libraryStore = library,
                actions = actions,
                importer = Importer(paths, library),
            )
            state.selectTab(PanelTab.SETTINGS)

            setContent {
                LucernaTheme {
                    LucernaPanel(
                        state = state,
                        modifier = Modifier.size(392.dp, 752.dp),
                    )
                }
            }

            onNodeWithContentDescription("语言").performClick()
            onNodeWithContentDescription("添加语言").performClick()

            actions.jsonToOpen = """
                {
                  "TAB_MINE": "Home",
                  "UNKNOWN_KEY": "ignored",
                  "TAB_COLOR": 42
                }
            """.trimIndent()
            onNodeWithText("导入 JSON").performClick()

            val draft = state.languageDraft
            (draft).shouldNotBeNull()
            // 只合并已知且是字符串的 key；其它 key / 非字符串值保持原值
            (draft.values["TAB_MINE"]) shouldBe ("Home")
            (draft.values["TAB_COLOR"]) shouldBe ("颜色")
            (draft.values.size) shouldBe (TranslationKeys.ALL.size)

            onNodeWithText("导出 JSON").performClick()
            val exported = actions.savedJson.single()
            (exported.first.endsWith(".json")).shouldBe(true)
            val rootJson = Json.parseToJsonElement(exported.second).jsonObject
            (rootJson.size) shouldBe (TranslationKeys.ALL.size)
            (rootJson["TAB_MINE"]!!.jsonPrimitive.content) shouldBe ("Home")
        }
    }

    test("我的页色彩卡片右键可以预览") {
        runComposeUiTest {
            val root = Files.createTempDirectory("lucerna-ui-color-preview").toFile()
            val paths = AppPaths.at(root).also { it.ensure() }
            val actions = RecordingActions()
            val db = LucernaDb.inMemory()
            val library = db.libraryStore
            var previewed: PreviewRequest? = null
            val state = LucernaState(
                paths = paths,
                settingsStore = db.settingsStore,
                libraryStore = library,
                actions = actions,
                importer = Importer(paths, library),
                onPreviewRequest = { previewed = it },
            )
            val fill = ColorFill(kind = ColorKind.SOLID, colors = listOf(Rgb(0.9f, 0.3f, 0.2f)))
            state.addAndApplyColor(fill)

            setContent {
                LucernaTheme {
                    LucernaPanel(
                        state = state,
                        modifier = Modifier.size(392.dp, 752.dp),
                    )
                }
            }

            onNodeWithText("颜色 1").performClick()
            onNodeWithContentDescription("颜色壁纸").performMouseInput { rightClick() }
            onNodeWithText("预览").performClick()

            val request = previewed
            (request?.colorFill) shouldBe (fill.normalized())
            (request?.item?.type) shouldBe (WallpaperType.IMAGE)
            ((request?.item?.width ?: 0) > 0 && (request?.item?.height ?: 0) > 0).shouldBe(true)
        }
    }

    test("空格预览优先悬停卡片再退回当前壁纸") {
        val root = Files.createTempDirectory("lucerna-ui-space-preview").toFile()
        val paths = AppPaths.at(root).also { it.ensure() }
        val actions = RecordingActions()
        val db = LucernaDb.inMemory()
        val library = db.libraryStore
        val first = WallpaperItem("a", "a.png", WallpaperType.IMAGE, "/tmp/a.png", 1)
        val second = WallpaperItem("b", "b.png", WallpaperType.IMAGE, "/tmp/b.png", 2)
        library.save(LibraryData(listOf(first, second)))
        var previewed: PreviewRequest? = null
        val state = LucernaState(
            paths = paths,
            settingsStore = db.settingsStore,
            libraryStore = library,
            actions = actions,
            importer = Importer(paths, library),
            onPreviewRequest = { previewed = it },
        )
        state.applyItem(second)

        // 没有悬停：预览当前壁纸
        (state.previewFromKeyboard()).shouldBe(true)
        (previewed?.item?.id) shouldBe (second.id)

        // 悬停卡片：优先预览悬停的那张
        state.hoverItem(first)
        (state.previewFromKeyboard()).shouldBe(true)
        (previewed?.item?.id) shouldBe (first.id)
    }

    test("导入页文件右键可以预览和在系统中定位") {
        runComposeUiTest {
            val root = Files.createTempDirectory("lucerna-ui-import-menu").toFile()
            val paths = AppPaths.at(root).also { it.ensure() }
            val actions = RecordingActions()
            val db = LucernaDb.inMemory()
            val library = db.libraryStore
            var previewed: PreviewRequest? = null
            val state = LucernaState(
                paths = paths,
                settingsStore = db.settingsStore,
                libraryStore = library,
                actions = actions,
                importer = Importer(paths, library),
                onPreviewRequest = { previewed = it },
            )
            val browseDir = Files.createTempDirectory("lucerna-ui-import-files").toFile()
            val photo = File(browseDir, "photo.png").apply { writeText("x") }
            state.rememberImportDir(browseDir)
            state.selectTab(PanelTab.IMPORT)

            setContent {
                LucernaTheme {
                    LucernaPanel(
                        state = state,
                        modifier = Modifier.size(392.dp, 752.dp),
                    )
                }
            }

            // 文件夹没有右键菜单，文件才有
            onNodeWithText("photo.png").performMouseInput { rightClick() }
            onNodeWithText("预览").assertExists()
            onNodeWithText("打开文件位置").assertExists()

            onNodeWithText("预览").performClick()
            (previewed?.item?.path) shouldBe (photo.absolutePath)
            (previewed?.item?.type) shouldBe (WallpaperType.IMAGE)

            onNodeWithText("photo.png").performMouseInput { rightClick() }
            onNodeWithText("打开文件位置").performClick()
            (actions.revealedPaths) shouldBe (listOf(photo.absolutePath))
        }
    }

    test("导入页选中文件后空格可以预览并再次关闭") {
        runComposeUiTest {
            val root = Files.createTempDirectory("lucerna-ui-import-space").toFile()
            val paths = AppPaths.at(root).also { it.ensure() }
            val actions = RecordingActions()
            val db = LucernaDb.inMemory()
            val library = db.libraryStore
            val previews = mutableListOf<PreviewRequest>()
            val state = LucernaState(
                paths = paths,
                settingsStore = db.settingsStore,
                libraryStore = library,
                actions = actions,
                importer = Importer(paths, library),
                onPreviewRequest = { previews += it },
            )
            val browseDir = Files.createTempDirectory("lucerna-ui-import-space-files").toFile()
            val photo = File(browseDir, "photo.png").apply { writeText("x") }
            // 第二个文件让「全选」有多项可选；大小不同，避免列表里出现两个 "1 B"
            val photo2 = File(browseDir, "photo2.png").apply { writeText("0123456789") }
            state.rememberImportDir(browseDir)
            state.selectTab(PanelTab.IMPORT)

            setContent {
                LucernaTheme {
                    LucernaPanel(
                        state = state,
                        modifier = Modifier.size(392.dp, 752.dp),
                    )
                }
            }

            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("photo.png").fetchSemanticsNodes().isNotEmpty()
            }
            val metaBefore = onNodeWithText("1 B").getUnclippedBoundsInRoot().left
            // 选中一个文件：导入页把它记为空格预览的目标
            onNodeWithText("photo.png").performClick()
            waitForIdle()
            // 选中只换文字颜色 / 背景，不再插入勾图标，右侧的尺寸和大小不会跳
            (onNodeWithText("1 B").getUnclippedBoundsInRoot().left.value) shouldBe ((metaBefore.value) plusOrMinus (0.5f))
            (state.importPreviewTargets.single().file.absolutePath) shouldBe (photo.absolutePath)
            (state.previewImportSelection()).shouldBe(true)
            (previews.single().items.map { it.path }) shouldBe (listOf(photo.absolutePath))
            (previews.single().item.type) shouldBe (WallpaperType.IMAGE)

            // 左下角是「清空」「全选」两个窄按钮，右下角是导入按钮
            val clearButton = onNodeWithText("清空").getUnclippedBoundsInRoot()
            val selectAllButton = onNodeWithText("全选").getUnclippedBoundsInRoot()
            val importButton = onNodeWithText("导入 1 项").getUnclippedBoundsInRoot()
            val smallWidth = (clearButton.right - clearButton.left).value
            val buttonHeight = (clearButton.bottom - clearButton.top).value
            // 两个小按钮等宽等高，导入按钮更高更宽、贴右边
            ((selectAllButton.right - selectAllButton.left).value) shouldBe ((smallWidth) plusOrMinus (0.5f))
            ((selectAllButton.bottom - selectAllButton.top).value) shouldBe ((buttonHeight) plusOrMinus (0.5f))
            ((importButton.bottom - importButton.top).value) shouldBe ((buttonHeight) plusOrMinus (0.5f))
            (buttonHeight) shouldBe ((38f) plusOrMinus (0.5f))
            (clearButton.left.value) shouldBe ((16f) plusOrMinus (0.5f))
            (selectAllButton.left.value) shouldBe ((clearButton.right.value + 8f) plusOrMinus (0.5f))
            (importButton.left.value) shouldBe ((selectAllButton.right.value + 8f) plusOrMinus (0.5f))
            (importButton.right.value) shouldBe ((376f) plusOrMinus (0.5f))
            ((importButton.right - importButton.left).value > smallWidth).shouldBe(true)
            // 底栏和面板底部同样留 16dp
            (importButton.bottom.value) shouldBe ((736f) plusOrMinus (0.5f))

            // 普通点击已经是选中项时保持单选（macOS 行为），不会取消选中
            onNodeWithText("photo.png").performClick()
            waitForIdle()
            (state.importPreviewTargets.map { it.file.absolutePath }) shouldBe (listOf(photo.absolutePath))
            (state.previewImportSelection()).shouldBe(true)
            (previews.size) shouldBe (2)

            // 双击和按空格一样打开预览
            onNodeWithText("photo.png").performMouseInput { doubleClick() }
            waitForIdle()
            (previews.size) shouldBe (3)
            (previews.last().items.map { it.path }) shouldBe (listOf(photo.absolutePath))

            // 全选：目录里可导入的文件一次性全选中，导入按钮跟着变成 2 项
            onNodeWithText("全选").performClick()
            waitForIdle()
            (state.importPreviewTargets.map { it.file.absolutePath }.toSet()) shouldBe (setOf(photo.absolutePath, photo2.absolutePath))
            onNodeWithText("导入 2 项").assertExists()
            // 清空：回到一个都没选的状态
            onNodeWithText("清空").performClick()
            waitForIdle()
            (state.importPreviewTargets.isEmpty()).shouldBe(true)
            onNodeWithText("导入 0 项").assertExists()
        }
    }

    test("导入页文件列表的尺寸和大小靠右对齐") {
        runComposeUiTest {
            val root = Files.createTempDirectory("lucerna-ui-import-meta").toFile()
            val paths = AppPaths.at(root).also { it.ensure() }
            val actions = RecordingActions()
            val db = LucernaDb.inMemory()
            val library = db.libraryStore
            val state = LucernaState(
                paths = paths,
                settingsStore = db.settingsStore,
                libraryStore = library,
                actions = actions,
                importer = Importer(paths, library),
            )
            val browseDir = Files.createTempDirectory("lucerna-ui-import-meta-files").toFile()
            File(browseDir, "a.png").writeBytes(ByteArray(1))
            File(browseDir, "a-very-long-file-name.png").writeBytes(ByteArray(2048))
            state.rememberImportDir(browseDir)
            state.selectTab(PanelTab.IMPORT)

            setContent {
                LucernaTheme {
                    LucernaPanel(
                        state = state,
                        modifier = Modifier.size(392.dp, 752.dp),
                    )
                }
            }

            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("a-very-long-file-name.png").fetchSemanticsNodes().isNotEmpty()
            }
            val shortMeta = onNodeWithText("1 B").getUnclippedBoundsInRoot()
            val longMeta = onNodeWithText("2.0 KB").getUnclippedBoundsInRoot()
            // 名称长短不同，右侧的尺寸 / 大小仍共用同一条右边缘
            (longMeta.right.value) shouldBe ((shortMeta.right.value) plusOrMinus (0.5f))
        }
    }

    test("导入视频后即使导入页被销毁也仍会生成缩略图") {
        runComposeUiTest {
            val root = Files.createTempDirectory("lucerna-ui-import-video").toFile()
            val paths = AppPaths.at(root).also { it.ensure() }
            val actions = RecordingActions()
            val db = LucernaDb.inMemory()
            val library = db.libraryStore
            val state = LucernaState(
                paths = paths,
                settingsStore = db.settingsStore,
                libraryStore = library,
                actions = actions,
                importer = Importer(paths, library),
                videoThumbnailer = FakeVideoThumbnailer(paths),
            )
            val browseDir = Files.createTempDirectory("lucerna-ui-import-video-files").toFile()
            File(browseDir, "clip.mp4").writeBytes(ByteArray(4))
            state.rememberImportDir(browseDir)
            state.selectTab(PanelTab.IMPORT)

            setContent {
                LucernaTheme {
                    LucernaPanel(
                        state = state,
                        modifier = Modifier.size(392.dp, 752.dp),
                    )
                }
            }

            waitUntil(timeoutMillis = 5_000) {
                onAllNodesWithText("clip.mp4").fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithText("clip.mp4").performClick()
            waitForIdle()
            // 导入完成就切到「我的」，ImportPage 随即被销毁：导入协程如果挂在页面作用域上，
            // 后面的抽帧会被一起取消，视频卡片只能一直显示黑色占位图。
            onNodeWithText("导入 1 项").performClick()

            waitUntil(timeoutMillis = 10_000) {
                state.library.items.firstOrNull()?.thumbnail != null
            }
            (state.tab) shouldBe (PanelTab.MINE)
            val item = state.library.items.single()
            (item.type) shouldBe (WallpaperType.VIDEO)
            (item.thumbnailFrameMs) shouldBe (0L)
            (File(item.thumbnail!!).isFile).shouldBe(true)
            (item.width to item.height) shouldBe (640 to 360)
            // 缩略图与尺寸都写进数据库，下次启动不用重新抽帧
            val saved = db.libraryStore.load().items.single()
            (saved.thumbnail) shouldBe (item.thumbnail)
            (saved.width to saved.height) shouldBe (640 to 360)
        }
    }
})

private class FakeVideoThumbnailer(
    private val paths: AppPaths,
) : VideoThumbnailer {
    override suspend fun generate(item: WallpaperItem): VideoThumbnail {
        val file = paths.thumbnailDir.resolve("${item.id}.png").toFile()
        ImageIO.write(BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "png", file)
        return VideoThumbnail(file = file, frameMillis = 0L)
    }

    override suspend fun probeSize(item: WallpaperItem): Pair<Int, Int> = 640 to 360
}

private class RecordingActions : WallpaperActions {
    val appliedItems = mutableListOf<WallpaperItem>()
    val appliedColors = mutableListOf<ColorFill>()
    val trayIconStyles = mutableListOf<TrayIconStyle>()
    val revealedPaths = mutableListOf<String>()
    val videoSpeeds = mutableListOf<Float>()
    var jsonToOpen: String? = null
    val savedJson = mutableListOf<Pair<String, String>>()
    var memoryTrimCalls = 0

    override fun applyLibrary(item: WallpaperItem, preview: Boolean) {
        appliedItems += item
    }

    override fun applyColor(fill: ColorFill, preview: Boolean) {
        appliedColors += fill
    }

    override fun setVolume(volume: Float) = Unit
    override fun setAudioEnabled(enabled: Boolean) = Unit

    override fun setVideoPlaybackSpeed(speed: Float) {
        videoSpeeds += speed
    }

    override fun setDisabled(disabled: Boolean) = Unit
    override fun setLaunchAtLogin(enabled: Boolean) = Unit
    override fun setScreensaverWallpaper(enabled: Boolean) = Unit
    override fun setAllSpacesShared(enabled: Boolean) = Unit
    override fun setTrayIconStyle(style: TrayIconStyle) {
        trayIconStyles += style
    }

    override fun openWallpaperSettings() = Unit
    override fun openFileLocation(path: String) {
        revealedPaths += path
    }

    override fun openDirectory(path: String) = Unit
    override fun trimMemory() {
        memoryTrimCalls++
    }

    override fun openJsonFile(title: String): String? = jsonToOpen
    override fun saveJsonFile(title: String, suggestedName: String, content: String): Boolean {
        savedJson += suggestedName to content
        return true
    }

    override fun quit() = Unit
}
