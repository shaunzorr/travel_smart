plugins {
    alias(libs.plugins.waypoint.android.library)
    alias(libs.plugins.waypoint.hilt)
    alias(libs.plugins.waypoint.room)
}

android {
    namespace = "dev.waypoint.core.database"
    // Exported schemas feed MigrationTestHelper in unit (Robolectric) tests.
    sourceSets.getByName("test").assets.directories.add("$projectDir/schemas")
}

dependencies {
    api(project(":core:model"))
    implementation(project(":core:common"))
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.room.testing)
}
