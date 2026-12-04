plugins {
    alias(libs.plugins.waypoint.android.library)
    alias(libs.plugins.waypoint.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android { namespace = "dev.waypoint.core.data" }

dependencies {
    api(project(":core:model"))
    implementation(project(":core:common"))
    implementation(project(":core:domain"))
    implementation(project(":core:database"))
    implementation(project(":core:datastore"))
    implementation(project(":data:providers"))
    implementation(project(":data:weather"))
    api(project(":data:ai"))
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.room.runtime) // withTransaction for atomic restore
    implementation(libs.room.ktx)

    testImplementation(project(":core:domain"))
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
