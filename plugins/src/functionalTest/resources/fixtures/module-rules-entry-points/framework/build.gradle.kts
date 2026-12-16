plugins {
    id("io.github.thomaskioko.gradle.plugins.multiplatform")
}

scaffold {
    addIosTargetsWithXcFramework("Fixture")
}

kotlin {
    sourceSets.commonMain.dependencies {
        implementation(project(":data:other:implementation"))
        implementation(project(":data:other:testing"))
    }
}
