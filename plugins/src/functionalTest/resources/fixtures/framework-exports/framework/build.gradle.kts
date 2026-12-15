plugins {
    id("io.github.thomaskioko.gradle.plugins.multiplatform")
}

scaffold {
    addIosTargetsWithXcFramework("Fixture") { framework ->
        framework.export(project(":feature:presenter"))
        framework.export(project(":feature:nav"))
        framework.export(project(":core:api"))
        framework.export(project(":core:test-tags"))
    }
    allowExport(":core:test-tags", "Swift UI tests read the test tags")
}
