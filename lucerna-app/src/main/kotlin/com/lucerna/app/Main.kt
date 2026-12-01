package com.lucerna.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.lucerna.app.platform.*
import com.lucerna.core.model.TrayIconStyle
import com.lucerna.core.model.WallpaperType
import com.lucerna.media.probeVideoSize
import com.lucerna.ui.i18n.LocalStrings
import com.lucerna.ui.panel.LucernaPanel
import com.lucerna.ui.preview.PREVIEW_FILMSTRIP_WIDTH
import com.lucerna.ui.preview.PreviewWindowContent
import com.lucerna.ui.state.MineFilter
import com.lucerna.ui.state.PanelTab
import com.lucerna.ui.state.PreviewRequest
import com.lucerna.ui.theme.LucernaTheme
import kotlinx.coroutines.*
import java.awt.Dimension
import java.awt.event.WindowEvent
import java.awt.event.WindowFocusListener
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * 把 AWT 焦点交给窗口里的 Compose 内容（SkiaLayer）。
 *
 * 只把焦点给 Window / JFrame 的话，按键事件照样能送到窗口，
 * 但 Compose 的 onPreviewKeyEvent 收不到（预览关掉之后空格失灵就是这个原因）。
 */
private fun focusComposeContent(window: java.awt.Window) {
    val target = findSkiaLayer(window) ?: window
    if (target.isShowing) target.requestFocusInWindow()
}

private fun findSkiaLayer(component: java.awt.Component): java.awt.Component? {
    if (component is org.jetbrains.skiko.SkiaLayer) return component
    if (component is java.awt.Container) {
        for (child in component.components) {
            findSkiaLayer(child)?.let { return it }
        }
    }
    return null
}

private const val PANEL_WIDTH = 392

/** 高度正好容纳「色彩」页：头部 66 + 菜单上 8 + 分页 36 + 菜单下 16 + 页内容 610 + 下 16。 */
private const val PANEL_HEIGHT = 752

/** 预览窗口展开 / 收起的动画时长。 */
private const val PREVIEW_OPEN_MS = 200
private const val PREVIEW_CLOSE_MS = 150

/** 面板和预览都关着时，每隔这么久回收一次图片缓存与空闲堆。 */
private val MEMORY_TRIM_INTERVAL_DURATION = 1.minutes

fun main(args: Array<String>) {
    // 先设置再初始化 AWT：隐藏 Dock 图标；托盘使用彩色实心图标
    System.setProperty("apple.awt.UIElement", "true")
    System.setProperty("apple.awt.enableTemplateImages", "false")

    if (args.contains("--detect-fullscreen")) {
        val covered = MacFullscreenDetector.fullscreenScreens()
        MacFullscreenDetector.screenBounds().forEachIndexed { index, bounds ->
            println("[Lucerna] screen[$index]=$bounds fullscreen=${covered.any { it == bounds }}")
        }
        println(
            "[Lucerna] pointer-screen-fullscreen=${MacFullscreenDetector.isPointerScreenFullscreen()} " +
                    "any-screen-fullscreen=${covered.isNotEmpty()}",
        )
        kotlin.system.exitProcess(0)
    }

    val fakeIndex = args.indexOf("--fake-fullscreen")
    if (fakeIndex >= 0) {
        val seconds = args.getOrNull(fakeIndex + 1)?.toIntOrNull() ?: 20
        val screen = args.getOrNull(fakeIndex + 2)?.toIntOrNull() ?: 0
        FakeFullscreenWindow.show(seconds, screen)
        kotlin.system.exitProcess(0)
    }

    if (args.contains("--enable-shared")) {
        println("[Lucerna] enable-shared=${MacSharedWallpaper.ensure()}")
        kotlin.system.exitProcess(0)
    }

    val applyAllIndex = args.indexOf("--apply-all-spaces")
    if (applyAllIndex >= 0) {
        val path = args.getOrNull(applyAllIndex + 1)
        println("[Lucerna] apply-all-spaces=${path?.let { MacWallpaperStore.applyToAllSpaces(it) } ?: false}")
        kotlin.system.exitProcess(0)
    }

    if (args.contains("--smoke-wallpaper") || args.contains("--smoke-fullscreen")) {
        val ok = WallpaperSmoke.run(simulateFullscreen = args.contains("--smoke-fullscreen"))
        kotlin.system.exitProcess(if (ok) 0 else 1)
    }

    if (args.contains("--smoke-spaces")) {
        val ok = WallpaperSpaceSmoke.run()
        kotlin.system.exitProcess(if (ok) 0 else 1)
    }

    val seedIndex = args.indexOf("--seed-dir")
    if (seedIndex >= 0 && seedIndex + 1 < args.size) {
        SeedDemo.run(args[seedIndex + 1])
        kotlin.system.exitProcess(0)
    }

    val smoke = System.getenv("LUCERNA_SMOKE") == "1"

    application {
        val environment = remember { AppEnvironment() }
        // 没有系统托盘时（少数 Linux 桌面）至少先把面板显示出来
        val panelStartsVisible = smoke || !java.awt.SystemTray.isSupported()
        var panelVisible by remember { mutableStateOf(panelStartsVisible) }
        // 面板的展开状态（用户意图）；panelVisible 决定窗口是否还存在
        var panelOpen by remember { mutableStateOf(panelStartsVisible) }
        val panelProgress = remember { Animatable(if (panelStartsVisible) 1f else 0f) }
        val panelScope = rememberCoroutineScope()
        var panelShownAt by remember { mutableStateOf(0L) }
        var panelHasFocused by remember { mutableStateOf(false) }
        // 面板的 AWT 窗口。窗口隐藏时内容不会重组，所以「抢焦点」不能放在
        // 窗口内容里的 LaunchedEffect(panelVisible) 里（第二次打开时它不会重跑），
        // 这里保存窗口引用，由 showPanel 每次打开时主动请求焦点。
        var panelWindow by remember { mutableStateOf<java.awt.Window?>(null) }
        val dismissGuard = remember { DismissGuard() }

        // 预览窗口：先解析媒体尺寸再开窗（视频会让播放器读一次元数据），
        // 然后用内容缩放 + 淡入展开，避免先按占位比例打开再跳一下。
        var previewSession by remember { mutableStateOf<PreviewSession?>(null) }
        // 正在解析尺寸 / 等待开窗；这期间窗口还没出现，面板不要因为失焦收起
        var previewBusy by remember { mutableStateOf(false) }
        val previewProgress = remember { Animatable(0f) }
        val previewScope = rememberCoroutineScope()
        var previewJob by remember { mutableStateOf<Job?>(null) }

        /** 把键盘焦点还给面板；预览关掉后还要靠它接收下一次空格。 */
        fun focusPanelWindow() {
            val window = panelWindow ?: return
            if (!window.isShowing) return
            // 1) 让 AppKit 把窗口设成 key window（并激活 App）；
            // 2) 再把 AWT 焦点交给窗口里的 Compose 内容。
            //    只做第一步的话焦点会落在 JFrame 上，按键到不了 Compose 的 onPreviewKeyEvent。
            MacNative.makeKeyAndOrderFront(window)
            focusComposeContent(window)
        }

        /** 预览窗口销毁需要一点时间，焦点可能晚一两帧才回得来，失败就重试几次。 */
        fun restorePanelFocus() {
            panelScope.launch {
                // 预览窗口还在销毁时抢焦点会被系统忽略：等它关掉再要 key window
                delay(40.milliseconds)
                repeat(8) {
                    if (!panelOpen || !panelVisible) return@launch
                    focusPanelWindow()
                    delay(45.milliseconds)
                    if (panelWindow?.isFocused == true) return@launch
                }
            }
        }

        fun openPreview(request: PreviewRequest) {
            previewJob?.cancel()
            previewBusy = true
            previewJob = previewScope.launch {
                val startItem = request.item
                val size = withContext(Dispatchers.IO) { startItem.mediaSizeForPreview() }
                    ?: if (startItem.type == WallpaperType.VIDEO) {
                        // 允许等一会儿：先读到真实比例再开窗，避免先按占位比例打开再跳一下
                        probeVideoSize(startItem.path, timeout = 3.seconds)
                    } else {
                        null
                    }
                val (mediaWidth, mediaHeight) = size ?: FallbackMediaSize
                previewProgress.snapTo(0f)
                previewSession = PreviewSession(
                    items = request.items,
                    index = request.index,
                    // 多选预览时给左侧缩略图列表预留宽度，画面区仍保持媒体比例
                    bounds = PanelPlacement.previewBounds(
                        mediaWidth = mediaWidth,
                        mediaHeight = mediaHeight,
                        extraWidth = if (request.items.size > 1) PREVIEW_FILMSTRIP_WIDTH else 0,
                    ),
                    anchor = request.anchor,
                    mediaSizeKnown = size != null,
                    colorFill = request.colorFill,
                )
                previewBusy = false
                previewProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(PREVIEW_OPEN_MS, easing = FastOutSlowInEasing),
                )
            }
        }

        fun closePreview() {
            previewJob?.cancel()
            previewBusy = false
            val session = previewSession ?: return
            previewJob = previewScope.launch {
                previewProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(PREVIEW_CLOSE_MS, easing = FastOutLinearInEasing),
                )
                if (previewSession === session) {
                    previewSession = null
                    // 预览窗口关掉后 macOS 不一定把键盘焦点交回面板；
                    // 不主动要回来的话，下一次空格就没有窗口接收了。
                    restorePanelFocus()
                }
            }
        }

        val state = remember {
            environment.createState { request -> openPreview(request) }
        }
        LaunchedEffect(state) {
            state.ensureVideoThumbnails()
        }
        val initialBounds = remember { PanelPlacement.panelBounds(PANEL_WIDTH, PANEL_HEIGHT) }
        val panelWindowState = rememberWindowState(
            position = WindowPosition.Absolute(initialBounds.x.dp, initialBounds.y.dp),
            size = DpSize(PANEL_WIDTH.dp, PANEL_HEIGHT.dp),
        )

        fun showPanel() {
            val bounds = PanelPlacement.panelBounds(PANEL_WIDTH, PANEL_HEIGHT)
            panelWindowState.position = WindowPosition.Absolute(bounds.x.dp, bounds.y.dp)
            panelWindowState.size = DpSize(bounds.width.dp, bounds.height.dp)
            panelShownAt = System.currentTimeMillis()
            val wasVisible = panelVisible
            panelOpen = true
            panelVisible = true
            panelHasFocused = false
            panelScope.launch {
                // 窗口刚出现时从 0 开始；从收起动画中途再打开则接着当前进度走
                if (!wasVisible) panelProgress.snapTo(0f)
                panelProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                )
            }
            // 每次打开都要重新抢焦点（窗口隐藏时 isVisible=false，重新显示后
            // macOS 不会自动把它变成 key window；不成为 key window 就收不到失焦事件，
            // 点面板外面也就关不掉了）。
            panelScope.launch {
                repeat(10) {
                    val window = panelWindow
                    if (window == null) {
                        delay(60.milliseconds)
                        return@repeat
                    }
                    if (window.isShowing) {
                        MacNative.makeKeyAndOrderFront(window)
                        // 焦点要落在 Compose 内容上，否则空格 / Esc 到不了面板
                        focusComposeContent(window)
                    }
                    delay(60.milliseconds)
                    if (window.isFocused && panelOpen) {
                        panelHasFocused = true
                        return@launch
                    }
                    if (!panelOpen) return@launch
                }
            }
        }

        /** 收起面板：缩放 / 透明度 1 -> 0，动画结束后才真正隐藏窗口（不退出程序）。 */
        fun hidePanel() {
            if (!panelOpen && !panelVisible) return
            panelOpen = false
            panelScope.launch {
                panelProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 140, easing = FastOutLinearInEasing),
                )
                // 动画途中又打开了面板时保持窗口存在
                if (!panelOpen) panelVisible = false
            }
        }

        DisposableEffect(Unit) {
            val tray = TrayController(
                initialStyle = environment.settingsStore.load().trayIconStyle,
                onToggle = {
                    // 点击状态栏：已打开就收起；刚因失焦收起时忽略这次点击
                    if (panelOpen) {
                        dismissGuard.markHidden()
                        hidePanel()
                    } else if (!dismissGuard.consumeRecent()) {
                        showPanel()
                    }
                },
            )
            val installed = tray.install()
            if (!installed) {
                panelOpen = true
                panelVisible = true
                panelScope.launch { panelProgress.snapTo(1f) }
            }
            environment.tray = tray
            environment.quitAction = { exitApplication() }
            println("[Lucerna] started backend=${environment.backend.name} tray=$installed")

            onDispose {
                println("[Lucerna] application disposed")
                tray.remove()
                environment.shutdown()
            }
        }

        // 面板窗口始终存在于组合中，只用 visible 控制显隐，
        // 这样收起面板时应用不会因为「没有窗口」而退出。
        // 另外保留一个 1×1 的全透明窗口，保证启动时（面板尚未展开）进程不会退出。
        key("keeper") {
            Window(
                onCloseRequest = {},
                state = rememberWindowState(
                    size = DpSize(1.dp, 1.dp),
                    position = WindowPosition(0.dp, 0.dp),
                ),
                visible = true,
                title = "Lucerna",
                undecorated = true,
                transparent = true,
                resizable = false,
                focusable = false,
                alwaysOnTop = false,
            ) {
                LaunchedEffect(window) {
                    window.opacity = 0f
                }
                Box(Modifier.size(1.dp))
            }
        }

        key("panel") {
            Window(
                onCloseRequest = { hidePanel() },
                state = panelWindowState,
                visible = panelVisible,
                title = "Lucerna",
                undecorated = true,
                transparent = true,
                resizable = false,
                alwaysOnTop = true,
                focusable = true,
                onPreviewKeyEvent = { event ->
                    when {
                        event.type == KeyEventType.KeyDown && event.key == Key.Escape -> {
                            // 预览开着时 Esc 先关预览（面板可能还握着键盘焦点），没预览才收起面板
                            if (previewSession != null) closePreview() else hidePanel()
                            true
                        }
                        // 「我的」页按空格预览：悬停的卡片 > 当前壁纸 > 当前分类第一项；
                        // 「导入」页按空格预览当前选中的文件。预览已经打开时再按空格关闭它
                        event.type == KeyEventType.KeyDown &&
                                event.key == Key.Spacebar &&
                                (state.tab == PanelTab.MINE || state.tab == PanelTab.IMPORT) -> {
                            when {
                                previewSession != null -> {
                                    closePreview()
                                    true
                                }

                                previewBusy -> false

                                state.tab == PanelTab.IMPORT -> state.previewImportSelection()

                                else -> state.previewFromKeyboard()
                            }
                        }

                        else -> false
                    }
                },
            ) {
                val windowScope = rememberCoroutineScope()
                LaunchedEffect(window) {
                    panelWindow = window
                    window.background = java.awt.Color(0, 0, 0, 0)
                    window.minimumSize = Dimension(PANEL_WIDTH, PANEL_HEIGHT)
                    window.maximumSize = Dimension(PANEL_WIDTH, PANEL_HEIGHT)
                    window.isAlwaysOnTop = true
                    window.addWindowFocusListener(object : WindowFocusListener {
                        override fun windowGainedFocus(event: WindowEvent?) {
                            panelHasFocused = true
                            // 窗口重新拿到焦点时，AWT 焦点可能落在 JFrame 上：
                            // 再把焦点交给 Compose 内容，空格 / Esc 才能继续用
                            windowScope.launch { focusComposeContent(window) }
                        }

                        override fun windowLostFocus(event: WindowEvent?) {
                            if (previewSession != null || previewBusy || !panelOpen || !panelHasFocused) return
                            // 切换瞬间可能只是短暂失焦：稍等一下，确认确实没有焦点再收起
                            windowScope.launch {
                                delay(120.milliseconds)
                                val settled = System.currentTimeMillis() - panelShownAt > 250
                                if (settled && panelOpen && !window.isFocused) {
                                    dismissGuard.markHidden()
                                    hidePanel()
                                }
                            }
                        }
                    })
                }
                LucernaTheme(state.settings.appearance) {
                    // 展开 / 收起：缩放与透明度一起从 0 到 1
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val progress = panelProgress.value
                                scaleX = progress
                                scaleY = progress
                                alpha = progress
                                // 从面板顶部水平居中的位置展开 / 收起
                                transformOrigin = TransformOrigin(0.5f, 0f)
                            },
                    ) {
                        LucernaPanel(
                            state = state,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }

        previewSession?.let { session ->
            key("preview", session.item.id) {
                val previewWindowState = rememberWindowState(
                    position = WindowPosition.Absolute(session.bounds.x.dp, session.bounds.y.dp),
                    size = DpSize(session.bounds.width.dp, session.bounds.height.dp),
                )
                val transformOrigin = session.transformOrigin()
                Window(
                    onCloseRequest = { closePreview() },
                    state = previewWindowState,
                    title = state.strings.previewTitle(session.item.name),
                    undecorated = true,
                    transparent = true,
                    resizable = false,
                    alwaysOnTop = true,
                    focusable = true,
                    // 兜底：AWT dispatcher 还没装好或窗口刚获得焦点时，Compose 也能关掉预览
                    onPreviewKeyEvent = { event ->
                        if (event.type == KeyEventType.KeyDown &&
                            (event.key == Key.Escape || event.key == Key.Spacebar)
                        ) {
                            closePreview()
                            true
                        } else {
                            false
                        }
                    },
                ) {
                    // 尺寸在开窗前就按媒体比例算好了；只有视频探测失败时才会在播放器回报后校正一次
                    LaunchedEffect(session) {
                        previewWindowState.position =
                            WindowPosition.Absolute(session.bounds.x.dp, session.bounds.y.dp)
                        previewWindowState.size =
                            DpSize(session.bounds.width.dp, session.bounds.height.dp)
                    }
                    LaunchedEffect(window) {
                        window.background = java.awt.Color(0, 0, 0, 0)
                        window.isResizable = false
                        MacNative.makeKeyAndOrderFront(window)
                        // 预览窗口也要拿到 Compose 焦点：空格 / Esc 由这个窗口自己处理
                        focusComposeContent(window)
                    }
                    LucernaTheme(state.settings.appearance) {
                        CompositionLocalProvider(
                            LocalStrings provides state.strings,
                        ) {
                            // 窗口本身停在屏幕中央，内容以光标为原点 0→1 缩放并淡入 / 淡出
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val progress = previewProgress.value
                                        scaleX = progress
                                        scaleY = progress
                                        alpha = progress
                                        this.transformOrigin = transformOrigin
                                    },
                            ) {
                                PreviewWindowContent(
                                    items = session.items,
                                    startIndex = session.index,
                                    volume = state.settings.volume,
                                    muted = !state.settings.audioEnabled,
                                    colorFill = session.colorFill,
                                    onVideoSize = { width, height ->
                                        // 只在单个视频的尺寸还未知时校正窗口；多选切换时不改窗口大小
                                        if (!session.mediaSizeKnown && session.items.size == 1) {
                                            previewSession = session.copy(
                                                bounds = PanelPlacement.previewBounds(width, height),
                                                mediaSizeKnown = true,
                                            )
                                        }
                                    },
                                    onClose = { closePreview() },
                                )
                            }
                        }
                    }
                }
            }
        }

        // 常驻菜单栏的 App 会反复打开面板看图：
        // 面板 / 预览都关着时定期清掉图片缓存并回收空闲堆（JVM 内存参数见 build.gradle.kts）
        LaunchedEffect(Unit) {
            while (true) {
                delay(MEMORY_TRIM_INTERVAL_DURATION)
                if (!panelVisible && previewSession == null) MemoryTrim.trim()
            }
        }

        LaunchedEffect(Unit) {
            when (System.getenv("LUCERNA_SMOKE_TAB")?.lowercase()) {
                "color" -> state.selectTab(PanelTab.COLOR)
                "import" -> state.selectTab(PanelTab.IMPORT)
                "settings" -> state.selectTab(PanelTab.SETTINGS)
                "mine" -> state.selectTab(PanelTab.MINE)
                "video" -> {
                    state.selectTab(PanelTab.MINE)
                    state.selectMineFilter(MineFilter.VIDEO)
                }
            }
            when (System.getenv("LUCERNA_SMOKE_PREVIEW")?.lowercase()) {
                "video" -> state.items.firstOrNull { it.type == WallpaperType.VIDEO }?.let {
                    panelVisible = false
                    openPreview(PreviewRequest(it))
                }

                "image" -> state.items.firstOrNull { it.type == WallpaperType.IMAGE }?.let {
                    panelVisible = false
                    openPreview(PreviewRequest(it))
                }

                "first" -> state.items.firstOrNull()?.let {
                    panelVisible = false
                    openPreview(PreviewRequest(it))
                }
            }
            when (System.getenv("LUCERNA_SMOKE_TRAY")?.lowercase()) {
                "mono" -> state.setTrayIconStyle(TrayIconStyle.MONO)
                "color" -> state.setTrayIconStyle(TrayIconStyle.COLOR)
            }
            when (System.getenv("LUCERNA_SMOKE_APPLY")?.lowercase()) {
                "video" -> state.items.firstOrNull { it.type == WallpaperType.VIDEO }?.let {
                    panelVisible = false
                    state.applyItem(it)
                }

                "image" -> state.items.firstOrNull { it.type == WallpaperType.IMAGE }?.let {
                    panelVisible = false
                    state.applyItem(it)
                }

                "first" -> state.items.firstOrNull()?.let {
                    panelVisible = false
                    state.applyItem(it)
                }
            }
            if (smoke) {
                delay(1.5.seconds)
                println("[Lucerna] SMOKE_PANEL_READY")
                if (System.getenv("LUCERNA_SMOKE_REOPEN") == "1") {
                    delay(1.2.seconds)
                    dismissGuard.markHidden()
                    hidePanel()
                    delay(1.4.seconds)
                    showPanel()
                    delay(0.6.seconds)
                    println("[Lucerna] SMOKE_REOPENED")
                }
            }
        }
    }
}
