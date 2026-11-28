plugins {
    alias(libs.plugins.waypoint.android.library)
    alias(libs.plugins.waypoint.hilt)
}

android { namespace = "dev.waypoint.core.network" }

dependencies {
    api(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.json)
    api(libs.kotlinx.serialization.json)
}
