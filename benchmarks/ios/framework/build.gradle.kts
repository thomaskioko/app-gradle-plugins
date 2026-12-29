plugins { id("io.github.thomaskioko.gradle.plugins.multiplatform") }

val presenters = listOf("one", "two", "three", "four", "five", "six")
    .map { project(":features:$it:presenter") }

scaffold {
    addIosTargetsWithXcFramework("Probe", false, { it.target.name == "iosSimulatorArm64" && it.buildType.name == "DEBUG" }) { binary ->
        presenters.forEach { binary.export(it) }
    }
}

kotlin {
    sourceSets.commonMain.dependencies {
        presenters.forEach { api(it) }
    }
}
