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

rootProject.name = "fixture-module-types"

include(":features:home:nav")
include(":features:x:presenter")
include(":features:home:ui")
include(":navigation:api")
include(":core:base")
include(":core:extra")
include(":domain:foo")
include(":features:home:domain")
include(":data:foo:api")
include(":data:foo:implementation")
include(":data:foo:testing")
include(":data:bar:implementation")
include(":data:bar:testing")
