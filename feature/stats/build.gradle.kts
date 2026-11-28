plugins { alias(libs.plugins.waypoint.android.feature) }

android { namespace = "dev.waypoint.feature.stats" }

dependencies {
    implementation(libs.androidx.core.ktx) // FileProvider for sharing the recap image
}
