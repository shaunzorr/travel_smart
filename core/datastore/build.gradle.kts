plugins {
    alias(libs.plugins.waypoint.android.library)
    alias(libs.plugins.waypoint.hilt)
}

android { namespace = "dev.waypoint.core.datastore" }

dependencies {
    api(project(":core:model"))
    implementation(project(":core:common"))
    implementation(libs.datastore.preferences)
    implementation(libs.tink.android)
    implementation(libs.androidx.core.ktx)
}

dependencies {
    testImplementation(libs.junit)
    testImplementation(libs.truth)
}
