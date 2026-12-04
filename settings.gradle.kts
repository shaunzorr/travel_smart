pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Waypoint"

include(":app")
include(":core:model")
include(":core:common")
include(":core:domain")
include(":core:bcbp")
include(":core:database")
include(":core:datastore")
include(":core:network")
include(":core:data")
include(":core:designsystem")
include(":core:ui")
include(":data:providers")
include(":data:weather")
include(":data:ai")
include(":tracking")
include(":feature:flights")
include(":feature:addflight")
include(":feature:settings")
include(":feature:stats")
include(":feature:trips")
include(":feature:importer")
include(":feature:scan")
include(":feature:widget")
