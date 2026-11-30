plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

dependencies {
    api(project(":lucerna-core"))
    implementation(libs.bundles.lucerna.media)
    // macOS 上用 AVFoundation 精确抽帧（MediaMP 的 FramePreview 只能按关键帧取）
    implementation(libs.jna)
    implementation(compose.desktop.currentOs)
    // MediaMP 的原生 mpv 运行时不会随 mediamp-all 传递，需要显式声明
    runtimeOnly(libs.bundles.lucerna.media.runtime)
}
