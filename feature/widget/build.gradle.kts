plugins {
    alias(libs.plugins.waypoint.android.library)
    alias(libs.plugins.waypoint.android.compose)
    alias(libs.plugins.waypoint.hilt)
}

android { namespace = "dev.waypoint.feature.widget" }

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:common"))
    implementation(project(":core:domain"))
    implementation(project(":core:data"))
    implementation(libs.glance.appwidget)
    implementation(libs.glance.material3)
}
