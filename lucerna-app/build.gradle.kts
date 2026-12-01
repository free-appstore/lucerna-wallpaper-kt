import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

dependencies {
    implementation(project(":lucerna-core"))
    implementation(project(":lucerna-db"))
    implementation(project(":lucerna-media"))
    implementation(project(":lucerna-ui"))
    implementation(libs.bundles.lucerna.app)
    implementation(compose.desktop.currentOs)
    runtimeOnly(libs.bundles.lucerna.media.runtime)

    testImplementation(libs.bundles.lucerna.test)
}

// MediaMP 的 mpv 原生库按平台拆成 5 个 artifact，umbrella 会把它们全部拉进 classpath。
// macOS arm64 / x64 两个 jar 里的 dylib 文件名完全一样（libmediampv.dylib 等），
// 而 mediamp 运行时是按「文件名」从 classpath 取资源（ClassLoader.getResourceAsStream），
// 先命中的 jar 决定架构：ProGuard / 打包顺序一变，arm64 机器上就可能解压出 x86_64 的
// libmediampv.dylib，报 “incompatible architecture (have 'x86_64', need 'arm64')”，视频无法预览。
// Compose 桌面本来也只打当前系统，这里只保留当前平台的运行时。
val mediaRuntimePlatforms = listOf("linux-x64", "macos-arm64", "macos-x64", "windows-arm64", "windows-x64")
val hostOsName = System.getProperty("os.name").orEmpty().lowercase()
val hostArch = System.getProperty("os.arch").orEmpty().lowercase()
val hostMediaRuntime = when {
    hostOsName.contains("win") -> if (hostArch.contains("aarch64")) "windows-arm64" else "windows-x64"
    hostOsName.contains("mac") -> if (hostArch.contains("aarch64")) "macos-arm64" else "macos-x64"
    else -> "linux-x64"
}
configurations.configureEach {
    mediaRuntimePlatforms
        .filter { it != hostMediaRuntime }
        .forEach { suffix ->
            exclude(group = "org.openani.mediamp", module = "mediamp-mpv-runtime-$suffix")
        }
}

// 桌面包和热重载用的是 JavaExec（hotRun/run），同样需要能改 NSWindow 层级
tasks.withType<JavaExec>().configureEach {
    jvmArgs(
        "--add-opens=java.desktop/java.awt=ALL-UNNAMED",
        "--add-opens=java.desktop/sun.lwawt=ALL-UNNAMED",
        "--add-opens=java.desktop/sun.lwawt.macosx=ALL-UNNAMED",
        // 预览窗口的双指捏合缩放走 JDK 的 eAWT 手势（反射调用）
        "--add-opens=java.desktop/com.apple.eawt.event=ALL-UNNAMED",
    )
}

compose.desktop {
    application {
        mainClass = "com.lucerna.app.MainKt"

        // release 包开启 ProGuard：压缩 + 优化 + 混淆。
        //
        // 规则见 proguard-rules.pro。里面按项目实际用到的动态能力逐条 keep：
        // JNA（libjnidispatch / Structure 字段）、Room 的 *_Impl 反射查找、
        // sqlite-bundled 与 MediaMP 的 JNI、ServiceLoader 工厂、按 Enum.name
        // 持久化的枚举、@Serializable 模型等。少一条都可能让 release 只在
        // 真实运行时才炸（例如壁纸层退化成普通全屏窗口盖住所有 App）。
        buildTypes.release.proguard {
            isEnabled.set(true)
            optimize.set(true)
            obfuscate.set(true)
            configurationFiles.from(project.file("proguard-rules.pro"))
        }

        // macOS 菜单栏常驻程序需要隐藏 Dock 图标，并允许调整原生窗口层级。
        // --add-opens 是壁纸层拿 NSWindow 指针改窗口层级（桌面层）用的。
        //
        // 内存参数对 debug（run）和 release（打包后的 App）同时生效：
        // 堆上限 512 MB，初始只占 64 MB；G1 在空闲时定期回收，并把空闲的堆尽快还给系统。
        jvmArgs += listOf(
            "-Xms64m",
            "-Xmx512m",
            "-XX:+UseG1GC",
            // 空闲堆占比超过 40% 就收缩，最低留 10%；一次收缩到位，不用分多次
            "-XX:MinHeapFreeRatio=10",
            "-XX:MaxHeapFreeRatio=40",
            "-XX:-ShrinkHeapInSteps",
            // 空闲 60 秒做一次并发 GC，把用不到的堆还给操作系统
            "-XX:G1PeriodicGCInterval=60000",
            // 应用主动请求 GC 时走并发回收，避免卡住界面
            "-XX:+ExplicitGCInvokesConcurrent",
            "-Dapple.awt.UIElement=true",
            "-Dapple.awt.enableTemplateImages=false",
            "--add-opens=java.desktop/java.awt=ALL-UNNAMED",
            "--add-opens=java.desktop/sun.lwawt=ALL-UNNAMED",
            "--add-opens=java.desktop/sun.lwawt.macosx=ALL-UNNAMED",
            "--add-opens=java.desktop/com.apple.eawt.event=ALL-UNNAMED",
        )

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "Lucerna"
            // 与设置页顶部展示的版本号保持一致：com.lucerna.core.AppInfo.VERSION
            packageVersion = "1.0.0"
            description = "灵萤 · 桌面壁纸"
            vendor = "Lucerna"

            modules("java.desktop", "java.naming", "jdk.unsupported")
            macOS {
                bundleID = "app.lucerna.wallpaper"
                dockName = "Lucerna"
                // 打包后必须是「菜单栏附件 App」：LSUIElement 让它启动时不出现在 Dock、
                // 也不会被 LaunchServices 激活。否则启动的一瞬间系统会切到它所在的桌面 Space，
                // 正在全屏的 app（IDE / 浏览器 / 微信）看起来就像被壁纸「侵占」了。
                infoPlist {
                    extraKeysRawXml = """
                        <key>LSUIElement</key>
                        <string>1</string>
                        <key>NSHighResolutionCapable</key>
                        <true/>
                    """.trimIndent()
                }
            }
        }
    }
}
