plugins { alias(libs.plugins.waypoint.jvm.library) }

dependencies {
    api(libs.kotlinx.coroutines.core)
    api(libs.javax.inject)
}
