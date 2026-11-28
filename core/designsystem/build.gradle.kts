plugins {
    alias(libs.plugins.waypoint.android.library)
    alias(libs.plugins.waypoint.android.compose)
}

android { namespace = "dev.waypoint.core.designsystem" }

dependencies {
    api(project(":core:model"))
    api(project(":core:domain"))
    implementation(project(":core:common"))
    implementation(libs.androidx.core.ktx)
}
