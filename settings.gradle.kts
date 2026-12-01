pluginManagement {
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

rootProject.name = "BetterGuests"
include(":app")
include(":betterguests-ui")
include(":coetmap")
project(":coetmap").projectDir = file("vendor/COETMap/android/coetmap")
project(":betterguests-ui").projectDir = file("../../systems/brand/components/kotlin")
