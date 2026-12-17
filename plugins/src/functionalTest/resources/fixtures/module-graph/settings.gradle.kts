pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        google()
    }
}

rootProject.name = "fixture-module-graph"

include(":base", ":core", ":core:testing", ":feature", ":shared", ":data:api")
