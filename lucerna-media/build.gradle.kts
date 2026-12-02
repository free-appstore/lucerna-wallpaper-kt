plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

dependencies {
    api(projects.lucernaCore)
    implementation(libs.bundles.lucerna.media)

    runtimeOnly(libs.bundles.lucerna.media.runtime)

    testImplementation(libs.bundles.lucerna.test)
}

// src/main/kotlin/org/openani/mediamp/mpv/utils 下是覆盖 MediaMP 内部类的兼容垫片
// （skiko 0.156 / CMP 1.13 适配，原因见文件头注释），SkiaCompatShimTest 校验它确实
// 压过了 mediamp jar 里的同名实现。
tasks.test {
    useJUnit()
    // 两个冒烟测试都要真实图形会话（会短暂弹窗），默认跳过：
    //   -Dlucerna.skia.smoke=true  只验证 Skiko 渲染器/MTLDevice/DirectContext 的反射链路
    //   -Dlucerna.video.smoke=true 再用真窗口播一段 mpv 视频并截图确认画面
    systemProperty("lucerna.skia.smoke", providers.systemProperty("lucerna.skia.smoke").orElse("false").get())
    systemProperty("lucerna.video.smoke", providers.systemProperty("lucerna.video.smoke").orElse("false").get())
    testLogging {
        events("passed", "failed", "skipped")
    }
}
