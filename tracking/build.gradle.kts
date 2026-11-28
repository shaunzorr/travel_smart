plugins {
    alias(libs.plugins.waypoint.android.library)
    alias(libs.plugins.waypoint.hilt)
}

android { namespace = "dev.waypoint.tracking" }

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:common"))
    implementation(project(":core:domain"))
    implementation(project(":core:data"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.work.runtime)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
}
