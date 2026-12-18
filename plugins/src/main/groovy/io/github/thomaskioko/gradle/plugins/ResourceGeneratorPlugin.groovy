/*
 * Copyright 2026 Thomas Kioko
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.github.thomaskioko.gradle.plugins

import io.github.thomaskioko.gradle.plugins.extensions.ResourceGeneratorExtension
import io.github.thomaskioko.gradle.tasks.GenerateSwiftStringKeysTask
import io.github.thomaskioko.gradle.tasks.MokoResourceGeneratorTask
import io.github.thomaskioko.gradle.tasks.SwiftStringKeys
import java.util.concurrent.Callable
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.file.RegularFile
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.plugins.AppliedPlugin
import org.gradle.api.provider.Provider
import org.gradle.api.specs.Spec
import org.gradle.api.tasks.TaskProvider
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation
import org.jetbrains.kotlin.gradle.plugin.KotlinSourceSet
import org.jetbrains.kotlin.gradle.plugin.KotlinTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask

/**
 * Generates Kotlin sources from Moko Resources strings and wires them into {@code commonMain}.
 *
 * <p>Apply this plugin on a Kotlin Multiplatform module that uses Moko Resources for localization.
 * The plugin registers the {@code generateMokoStrings} task, which produces a sealed class
 * enumerating every string key. When {@code dev.icerock.mobile.multiplatform-resources} is also
 * applied, the task runs after {@code generateMRcommonMain} so the keys it scans are up to date.
 * Generated sources are added to the {@code commonMain} source set, and every Kotlin compile task
 * that includes {@code commonMain} depends on the generation task. If Moko Resources is applied but
 * registers no {@code generateMRcommonMain}, a build that runs {@code generateMokoStrings}, or
 * {@code generateSwiftStringKeys} with its file set, fails and names the missing task. Other builds,
 * such as {@code help}, still succeed.</p>
 *
 * <p>The plugin also registers {@code generateSwiftStringKeys}, which writes the Swift
 * {@code StringKey} and {@code PluralKey} enums from the same keys. The plugin skips the task until
 * its own {@code swiftKeysFile} is set, which defaults to {@code resourceGenerator.swiftKeysFile}. Then
 * it runs after {@code generateMRcommonMain}, and {@code generateMRcommonMain} is finalized by it, so
 * any build that generates the Moko strings writes the Swift file. The Swift file is not wired into
 * compilation: it stays in the repository because Swift packages compile before the Gradle build
 * phase of an app.</p>
 *
 * <h2>Usage</h2>
 * <pre>
 * plugins {
 *   id("dev.icerock.mobile.multiplatform-resources")
 *   id("io.github.thomaskioko.gradle.plugins.resource.generator")
 * }
 * </pre>
 */
final class ResourceGeneratorPlugin implements Plugin<Project> {

    /**
     * Creates {@code resourceGenerator {}}, registers {@code generateMokoStrings} and adds its output
     * to {@code commonMain}, and registers {@code generateSwiftStringKeys}.
     *
     * @param target the Kotlin Multiplatform module the plugin is applied to.
     */
    @Override
    void apply(Project target) {
        ResourceGeneratorExtension extension = target.extensions.create('resourceGenerator', ResourceGeneratorExtension)

        TaskProvider<MokoResourceGeneratorTask> generateStringsTask = target.tasks.register(
            'generateMokoStrings',
            MokoResourceGeneratorTask,
            (MokoResourceGeneratorTask task) -> {
                task.group = 'build'
                task.description = 'Generates resource sealed class from Moko resources'
            },
        )

        TaskProvider<GenerateSwiftStringKeysTask> generateSwiftKeysTask = target.tasks.register(
            SwiftStringKeys.GENERATE_TASK_NAME,
            GenerateSwiftStringKeysTask,
            (GenerateSwiftStringKeysTask task) -> {
                task.mokoGeneratedDir.set(generateStringsTask.flatMap((MokoResourceGeneratorTask generate) -> generate.mokoGeneratedDir))
                task.swiftKeysFile.set(extension.swiftKeysFile)
                Provider<Boolean> hasFile = isSet(task.swiftKeysFile)
                task.onlyIf((Spec<Task>) { Task ignored -> hasFile.get() })
            },
        )

        String mokoGeneration = 'generateMRcommonMain'
        target.pluginManager.withPlugin('dev.icerock.mobile.multiplatform-resources', (AppliedPlugin plugin) -> {
            generateStringsTask.configure((MokoResourceGeneratorTask task) -> {
                task.dependsOn(taskNamed(target, mokoGeneration))
            })
            generateSwiftKeysTask.configure((GenerateSwiftStringKeysTask task) -> {
                task.dependsOn(taskNamedWhenSet(target, mokoGeneration, task.swiftKeysFile))
            })
            target.tasks.configureEach((Task task) -> {
                if (task.name == mokoGeneration) {
                    task.finalizedBy(swiftKeysWhenSet(generateSwiftKeysTask))
                }
            })
        })

        target.pluginManager.withPlugin('org.jetbrains.kotlin.multiplatform', (AppliedPlugin plugin) -> {
            target.extensions.configure(KotlinMultiplatformExtension, (KotlinMultiplatformExtension kotlin) -> {
                kotlin.sourceSets.named('commonMain', (KotlinSourceSet sourceSet) -> {
                    sourceSet.kotlin.srcDir(generateStringsTask.map((MokoResourceGeneratorTask task) -> task.commonMainOutput))
                })

                kotlin.targets.configureEach((KotlinTarget kmpTarget) -> {
                    kmpTarget.compilations.configureEach((KotlinCompilation compilation) -> {
                        KotlinSourceSet defaultSourceSet = compilation.defaultSourceSet
                        boolean includesCommonMain = defaultSourceSet.name == 'commonMain' ||
                            defaultSourceSet.dependsOn.any { KotlinSourceSet parent -> parent.name == 'commonMain' }
                        if (includesCommonMain) {
                            compilation.compileTaskProvider.configure((KotlinCompilationTask task) -> {
                                task.dependsOn(generateStringsTask)
                            })
                        }
                    })
                })
            })
        })
    }

    private static Provider<Boolean> isSet(RegularFileProperty file) {
        file.locationOnly.map((RegularFile ignored) -> true).orElse(false)
    }

    private static Callable<List<TaskProvider<Task>>> taskNamed(Project target, String name) {
        return (Callable<List<TaskProvider<Task>>>) () -> {
            if (!target.tasks.names.contains(name)) {
                throw new GradleException(
                    "Moko Resources is applied to ${target.path} but registered no ${name} task, so the generator has no Moko sources to read".toString(),
                )
            }
            [target.tasks.named(name)]
        }
    }

    private static Callable<List<TaskProvider<Task>>> taskNamedWhenSet(Project target, String name, RegularFileProperty file) {
        Provider<Boolean> fileIsSet = isSet(file)
        Callable<List<TaskProvider<Task>>> named = taskNamed(target, name)
        return (Callable<List<TaskProvider<Task>>>) () -> fileIsSet.get() ? named.call() : []
    }

    private static Callable<List<TaskProvider<Task>>> swiftKeysWhenSet(TaskProvider<GenerateSwiftStringKeysTask> generateSwiftKeysTask) {
        Provider<Boolean> fileIsSet = generateSwiftKeysTask.flatMap((GenerateSwiftStringKeysTask task) -> isSet(task.swiftKeysFile))
        return (Callable<List<TaskProvider<Task>>>) () -> fileIsSet.get() ? [generateSwiftKeysTask] : []
    }
}
