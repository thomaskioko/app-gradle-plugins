import org.gradle.build.event.BuildEventsListenerRegistry
import org.gradle.tooling.events.FinishEvent
import org.gradle.tooling.events.OperationCompletionListener
import org.gradle.tooling.events.task.TaskFinishEvent
import org.gradle.tooling.events.task.TaskSuccessResult

pluginManagement {
    repositories {
        exclusiveContent {
            forRepository { maven { url = uri("../repository") } }
            filter {
                includeGroup("io.github.thomaskioko.gradle.plugins.root")
                includeGroup("io.github.thomaskioko.gradle.plugins")
            }
        }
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
        exclusiveContent {
            forRepository { maven { url = uri("../repository") } }
            filter { includeGroup("io.github.thomaskioko.gradle.plugins") }
        }
        mavenCentral()
        google()
    }
}

rootProject.name = "build-benchmark"

// The profiler's "task start" also includes startup and task graph preparation.
// Measure project evaluation separately and record task outcomes after the build.
abstract class TaskLog : BuildService<TaskLog.Params>, OperationCompletionListener, AutoCloseable {
    interface Params : BuildServiceParameters {
        val output: RegularFileProperty
        val configurationMs: Property<Long>
    }

    private val rows = mutableListOf<String>()

    override fun onFinish(event: FinishEvent) {
        if (event !is TaskFinishEvent) return
        val result = event.result
        val status = when {
            result !is TaskSuccessResult -> "SKIPPED"
            result.isFromCache -> "FROM-CACHE"
            result.isUpToDate -> "UP-TO-DATE"
            else -> "EXECUTED"
        }
        rows += "${event.descriptor.taskPath}\t$status\t${result.endTime - result.startTime}"
    }

    override fun close() {
        parameters.output.get().asFile.appendText(
            "configuration\t${parameters.configurationMs.get()}\n" + rows.joinToString("\n") + "\n",
        )
    }
}

interface Services {
    @get:Inject val events: BuildEventsListenerRegistry
}

val logFile = rootDir.resolve("tasks.tsv")
gradle.projectsLoaded {
    val start = System.nanoTime()
    projectsEvaluated {
        val elapsed = (System.nanoTime() - start) / 1_000_000
        // Ignore the profiler's model inspection and cleanup builds.
        if (startParameter.taskNames.any { it == ":app:assembleDebug" || it == ":framework:linkDebugFrameworkIosSimulatorArm64" }) {
            val log = sharedServices.registerIfAbsent("benchmarkTasks", TaskLog::class) {
                parameters.output.set(logFile)
                parameters.configurationMs.set(elapsed)
            }
            rootProject.objects.newInstance<Services>().events.onTaskCompletion(log)
        }
    }
}
