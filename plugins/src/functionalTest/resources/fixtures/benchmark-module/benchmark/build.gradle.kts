plugins {
    id("io.github.thomaskioko.gradle.plugins.baseline.profile")
}

scaffold {
    benchmark {
        useManagedDevices()
    }
}

val settings = listOf(
    "desugaringEnabled=${android.compileOptions.isCoreLibraryDesugaringEnabled}",
    "suppressErrors=${android.defaultConfig.testInstrumentationRunnerArguments["androidx.benchmark.suppressErrors"]}",
    "desugarDependencies=${configurations.getByName("coreLibraryDesugaring").dependencies.map { it.name }}",
)

tasks.register("printBenchmarkSettings") {
    val lines = settings
    doLast {
        lines.forEach { println(it) }
    }
}
