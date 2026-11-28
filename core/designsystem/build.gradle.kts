plugins {
    alias(libs.plugins.waypoint.android.library)
    alias(libs.plugins.waypoint.android.compose)
}

android { namespace = "dev.waypoint.core.designsystem" }

dependencies {
    implementation(project(":core:model"))
    implementation(libs.androidx.core.ktx)
}
