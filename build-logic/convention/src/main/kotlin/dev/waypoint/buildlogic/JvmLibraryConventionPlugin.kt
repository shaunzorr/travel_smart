package dev.waypoint.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.kotlin.dsl.configure

/** Pure Kotlin/JVM module: no Android dependency, fastest tests. */
class JvmLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("org.jetbrains.kotlin.jvm")
        extensions.configure<JavaPluginExtension> {
            sourceCompatibility = WAYPOINT_JAVA_VERSION
            targetCompatibility = WAYPOINT_JAVA_VERSION
        }
        configureKotlinCompile()
        addUnitTestDependencies()
    }
}
