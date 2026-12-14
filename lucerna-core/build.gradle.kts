plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    implementation(libs.bundles.lucerna.core)
    testImplementation(libs.bundles.lucerna.test)
}

tasks.test {
    testLogging {
        events("passed", "failed", "skipped")
    }
}
