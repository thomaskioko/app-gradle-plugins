enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        google()
    }
}

rootProject.name = "fixture-module-rules-entry-points"

include(":app")
include(":framework")
include(":data:shows:implementation")
include(":data:shows:testing")
include(":data:other:implementation")
include(":data:other:testing")
