// NOT BUILT. See README.md in this folder.
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
// Gradle's own wrapper jar is deliberately not committed: a binary blob in a
// repository whose whole argument is that you should be able to check what you
// are running. The version is pinned in gradle/wrapper/gradle-wrapper.properties
// instead, so generating the jar with a Gradle you trust gives the same build:
//
//   gradle wrapper
//
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "FiguraMunda"
include(":app")
