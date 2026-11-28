package dev.waypoint.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

internal fun Project.configureAndroidLibrary(ext: LibraryExtension) {
    ext.apply {
        compileSdk = libs.int("compileSdk")
        compileSdkMinor = libs.int("compileSdkMinor")
        defaultConfig {
            minSdk = libs.int("minSdk")
            testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
            consumerProguardFiles("consumer-rules.pro")
        }
        compileOptions {
            sourceCompatibility = WAYPOINT_JAVA_VERSION
            targetCompatibility = WAYPOINT_JAVA_VERSION
        }
        testOptions {
            unitTests.isReturnDefaultValues = true
            unitTests.isIncludeAndroidResources = true
        }
    }
    configureKotlinCompile()
    addUnitTestDependencies()
}

internal fun Project.configureAndroidApplication(ext: ApplicationExtension) {
    ext.apply {
        compileSdk = libs.int("compileSdk")
        compileSdkMinor = libs.int("compileSdkMinor")
        defaultConfig {
            minSdk = libs.int("minSdk")
            targetSdk = libs.int("targetSdk")
            testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }
        compileOptions {
            sourceCompatibility = WAYPOINT_JAVA_VERSION
            targetCompatibility = WAYPOINT_JAVA_VERSION
        }
        testOptions { unitTests.isReturnDefaultValues = true }
    }
    configureKotlinCompile()
    addUnitTestDependencies()
}

internal fun Project.addUnitTestDependencies() {
    // Hilt generates test-source stubs in modules without tests; that's not a misconfiguration.
    tasks.withType(org.gradle.api.tasks.testing.Test::class.java).configureEach { failOnNoDiscoveredTests.set(false) }
    dependencies {
        add("testImplementation", libs.lib("junit"))
        add("testImplementation", libs.lib("truth"))
        add("testImplementation", libs.lib("kotlinx-coroutines-test"))
        add("testImplementation", libs.lib("turbine"))
    }
}
