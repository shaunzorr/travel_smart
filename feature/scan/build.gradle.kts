plugins { alias(libs.plugins.waypoint.android.feature) }

android { namespace = "dev.waypoint.feature.scan" }

dependencies {
    implementation(project(":core:bcbp"))
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.camera.mlkit)
    // Bundled model: works offline and without Play Services model downloads.
    implementation(libs.mlkit.barcode)
}
