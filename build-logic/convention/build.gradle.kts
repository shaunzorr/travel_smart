plugins {
    `kotlin-dsl`
}

group = "dev.waypoint.buildlogic"

java {
    toolchain { languageVersion = JavaLanguageVersion.of(21) }
}

dependencies {
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
    compileOnly(libs.ksp.gradlePlugin)
    compileOnly(libs.compose.gradlePlugin)
    compileOnly(libs.room.gradlePlugin)
    compileOnly(libs.hilt.gradlePlugin)
}

gradlePlugin {
    plugins {
        register("androidApplication") {
            id = "waypoint.android.application"
            implementationClass = "dev.waypoint.buildlogic.AndroidApplicationConventionPlugin"
        }
        register("androidLibrary") {
            id = "waypoint.android.library"
            implementationClass = "dev.waypoint.buildlogic.AndroidLibraryConventionPlugin"
        }
        register("androidCompose") {
            id = "waypoint.android.compose"
            implementationClass = "dev.waypoint.buildlogic.AndroidComposeConventionPlugin"
        }
        register("androidFeature") {
            id = "waypoint.android.feature"
            implementationClass = "dev.waypoint.buildlogic.AndroidFeatureConventionPlugin"
        }
        register("jvmLibrary") {
            id = "waypoint.jvm.library"
            implementationClass = "dev.waypoint.buildlogic.JvmLibraryConventionPlugin"
        }
        register("hilt") {
            id = "waypoint.hilt"
            implementationClass = "dev.waypoint.buildlogic.HiltConventionPlugin"
        }
        register("room") {
            id = "waypoint.room"
            implementationClass = "dev.waypoint.buildlogic.RoomConventionPlugin"
        }
    }
}
