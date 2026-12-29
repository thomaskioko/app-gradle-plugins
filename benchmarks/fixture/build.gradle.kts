buildscript {
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google()
    }
    dependencies {
        classpath(libs.spotless.gradle.plugin)
        classpath(libs.metro.gradle.plugin)
    }
}

plugins {
    id("io.github.thomaskioko.gradle.plugins.root") version "0.0.0-benchmark-SNAPSHOT"
}

// Profiler runs cleanup tasks outside the measured interval. A different return
// value on every iteration prevents an up-to-date build masquerading as an edit.
tasks.register("editBody") {
    val source = layout.projectDirectory.file("data/api/src/commonMain/kotlin/Answer.kt").asFile
    doLast {
        val text = source.readText()
        val value = text.substringAfterLast("= ").trim().toInt()
        source.writeText(text.substringBeforeLast("= ") + "= ${value + 1}\n")
    }
}
