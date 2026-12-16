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

rootProject.name = "fixture-module-rules"

include(":features:home:presenter")
include(":features:home:more:presenter")
include(":features:home:nav")
include(":features:home:ui")
include(":features:settings:presenter")
include(":features:settings:ui")
include(":data:shows:api")
include(":data:shows:implementation")
include(":data:shows:testing")
include(":data:other:testing")
include(":domain:theme")
include(":i18n:api")
include(":navigation:api")
include(":navigation:ui")
include(":core:kit")
include(":core:integration:infra")
include(":bom:implementation")
