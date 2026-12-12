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

import io.github.thomaskioko.gradle.tasks.MokoResourceGeneratorTask
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.AppliedPlugin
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
 * that includes {@code commonMain} depends on the generation task.</p>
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
     * Registers {@code generateMokoStrings} and adds its output to {@code commonMain}.
     *
     * @param target the Kotlin Multiplatform module the plugin is applied to.
     */
    @Override
    void apply(Project target) {
        TaskProvider<MokoResourceGeneratorTask> generateStringsTask = target.tasks.register(
            'generateMokoStrings',
            MokoResourceGeneratorTask,
            (MokoResourceGeneratorTask task) -> {
                task.group = 'build'
                task.description = 'Generates resource sealed class from Moko resources'
            },
        )

        target.pluginManager.withPlugin('dev.icerock.mobile.multiplatform-resources', (AppliedPlugin plugin) -> {
            generateStringsTask.configure((MokoResourceGeneratorTask task) -> {
                task.dependsOn(target.tasks.named('generateMRcommonMain'))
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
}
