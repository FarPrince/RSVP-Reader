pluginManagement {
    repositories {
        google()
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "rsvp-reader"

// The RSVP engine is a plain Kotlin/JVM project with no Android dependency, built
// as a separate composite build so it (and only it) can be compiled and unit
// tested without the Android Gradle Plugin / AndroidX artifacts.
includeBuild("engine")

include(":app")
