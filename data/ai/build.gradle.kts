plugins {
    alias(libs.plugins.waypoint.android.library)
    alias(libs.plugins.waypoint.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android { namespace = "dev.waypoint.data.ai" }

dependencies {
    api(project(":core:model"))
    implementation(project(":core:common"))
    implementation(libs.anthropic.java)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
    testImplementation(libs.truth)
}
