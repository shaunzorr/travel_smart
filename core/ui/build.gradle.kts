plugins {
    alias(libs.plugins.waypoint.android.library)
    alias(libs.plugins.waypoint.android.compose)
}

android { namespace = "dev.waypoint.core.ui" }

dependencies {
    api(project(":core:designsystem"))
    api(project(":core:model"))
    api(project(":core:common"))
    api(project(":core:domain"))
    implementation(libs.coil.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.coil.network)
}
