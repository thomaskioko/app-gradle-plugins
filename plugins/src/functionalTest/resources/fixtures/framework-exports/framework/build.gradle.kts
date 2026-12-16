plugins {
    id("io.github.thomaskioko.gradle.plugins.multiplatform")
}

scaffold {
    addIosTargetsWithXcFramework("Fixture") { framework ->
        framework.export(projects.feature.presenter)
        framework.export(projects.feature.nav)
        framework.export(projects.core.api)
        framework.export(projects.core.testTags)
    }
    allowExport(projects.core.testTags, "Swift UI tests read the test tags")
}
