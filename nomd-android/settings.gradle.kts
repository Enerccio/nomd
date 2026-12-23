// The Android app of nomd (see DESIGN.md, manual/developer/android-app.md). Three modules, as the iOS app's Swift packages:
// protocol (generated from the JSON Schemas by KotlinGenerator in nomd-protocol), client (the server's API, no Android) and app.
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

rootProject.name = "nomd-android"
include(":protocol", ":client", ":app")
