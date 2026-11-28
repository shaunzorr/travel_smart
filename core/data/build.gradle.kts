plugins {
    alias(libs.plugins.waypoint.android.library)
    alias(libs.plugins.waypoint.hilt)
}

android { namespace = "dev.waypoint.core.data" }

dependencies {
    api(project(":core:model"))
    implementation(project(":core:common"))
    implementation(project(":core:domain"))
    implementation(project(":core:database"))
    implementation(project(":core:datastore"))
    implementation(project(":data:providers"))

    testImplementation(project(":core:domain"))
}
