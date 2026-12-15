plugins {
    id("io.github.thomaskioko.gradle.plugins.android")
}

scaffold {
    android {
        libraryConfiguration {
            println("fixture-library-block:${this.namespace}")
        }
    }
}
