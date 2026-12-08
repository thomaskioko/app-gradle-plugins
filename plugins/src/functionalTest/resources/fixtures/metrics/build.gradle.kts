plugins {
    id("io.github.thomaskioko.gradle.plugins.metrics")
}

metrics {
    seriesDir.set(layout.projectDirectory.dir("metrics-branch"))
}
