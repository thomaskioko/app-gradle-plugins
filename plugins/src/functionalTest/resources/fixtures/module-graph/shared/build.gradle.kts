plugins {
    id("io.github.thomaskioko.gradle.plugins.multiplatform")
}

scaffold {
    addAndroidTarget()
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(project(":data:api"))
            }
        }
    }
}
