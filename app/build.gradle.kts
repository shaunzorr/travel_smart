plugins {
    alias(libs.plugins.waypoint.android.application)
    alias(libs.plugins.waypoint.android.compose)
    alias(libs.plugins.waypoint.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "dev.waypoint.app"
    defaultConfig {
        applicationId = "dev.waypoint"
        // CI passes the run number so each build is a newer version than the last.
        versionCode = (project.findProperty("versionCode") as String?)?.toInt() ?: 1
        versionName = "0.1." + versionCode
    }
    signingConfigs {
        // Committed on purpose: a fixed key means every CI build installs over the previous one
        // (Android rejects updates signed by a different key, which would force an uninstall and
        // wipe local data). It only signs debug builds of a sideloaded personal app — never use it
        // for anything distributed.
        getByName("debug") {
            storeFile = file("waypoint-debug.keystore")
            storePassword = "android"
            keyAlias = "waypoint-debug"
            keyPassword = "android"
        }
    }
    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    buildFeatures { buildConfig = true }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:common"))
    implementation(project(":core:domain"))
    implementation(project(":core:database"))
    implementation(project(":core:datastore"))
    implementation(project(":core:network"))
    implementation(project(":core:data"))
    implementation(project(":core:designsystem"))
    implementation(project(":data:providers"))
    implementation(project(":tracking"))
    implementation(project(":feature:flights"))
    implementation(project(":feature:addflight"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:stats"))
    implementation(project(":feature:trips"))
    implementation(project(":feature:importer"))
    implementation(project(":feature:scan"))
    implementation(project(":feature:widget"))
    implementation(project(":core:bcbp"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.hilt.work)
    implementation(libs.work.runtime)
    implementation(libs.kotlinx.serialization.json)
}
