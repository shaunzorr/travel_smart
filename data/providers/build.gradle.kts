plugins {
    alias(libs.plugins.waypoint.android.library)
    alias(libs.plugins.waypoint.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android { namespace = "dev.waypoint.data.providers" }

dependencies {
    api(project(":core:model"))
    implementation(project(":core:common"))
    implementation(project(":core:domain"))
    implementation(project(":core:network"))
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.ktor.client.mock)
}
