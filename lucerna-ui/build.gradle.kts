plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

dependencies {
    api(projects.lucernaCore)
    implementation(projects.lucernaMedia)
    implementation(libs.bundles.lucerna.ui)

    testImplementation(projects.lucernaDb)
    testImplementation(libs.kotlinx.serialization.json)
    testImplementation(libs.bundles.lucerna.test)
    testImplementation(libs.bundles.lucerna.ui.test)
}

tasks.test {
    useJUnit()
    systemProperty("java.awt.headless", "true")
    testLogging {
        events("passed", "failed", "skipped")
    }
}
