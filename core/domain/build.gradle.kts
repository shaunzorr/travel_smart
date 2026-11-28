plugins { alias(libs.plugins.waypoint.jvm.library) }

dependencies {
    api(project(":core:model"))
    implementation(project(":core:common"))
    implementation(libs.javax.inject)
}
