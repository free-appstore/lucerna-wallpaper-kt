import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

dependencies {
    implementation(projects.lucernaCore)
    implementation(projects.lucernaDb)
    implementation(projects.lucernaMedia)
    implementation(projects.lucernaUi)
    implementation(libs.bundles.lucerna.app)
    runtimeOnly(libs.bundles.lucerna.media.runtime)

    testImplementation(libs.bundles.lucerna.test)
}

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

tasks.withType<JavaExec>().configureEach {
    jvmArgs(
        "--add-opens=java.desktop/java.awt=ALL-UNNAMED",
        "--add-opens=java.desktop/sun.lwawt=ALL-UNNAMED",
        "--add-opens=java.desktop/sun.lwawt.macosx=ALL-UNNAMED",
        "--add-opens=java.desktop/com.apple.eawt.event=ALL-UNNAMED",
    )
}

compose.desktop {
    application {
        mainClass = "com.lucerna.app.MainKt"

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
            packageVersion = "1.0.0"
            description = "灵萤 · 桌面壁纸"
            vendor = "Lucerna"

            modules("java.desktop", "java.naming", "jdk.unsupported")

            macOS {
                bundleID = "app.lucerna.wallpaper"
                dockName = "Lucerna"
                iconFile.set(project.file("icons/lucerna.icns"))

                infoPlist {
                    extraKeysRawXml = """
                        <key>LSUIElement</key>
                        <string>1</string>
                        <key>NSHighResolutionCapable</key>
                        <true/>
                    """.trimIndent()
                }
            }
            windows {
                iconFile.set(project.file("icons/lucerna.ico"))
            }
            linux {
                iconFile.set(project.file("icons/lucerna.png"))
            }
        }
    }
}
