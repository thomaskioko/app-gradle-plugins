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
package io.github.thomaskioko.gradle.plugins.setup

import io.github.thomaskioko.gradle.tasks.CheckFrameworkExportsTask
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.artifacts.Configuration
import org.gradle.api.artifacts.ConfigurationContainer
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.TaskProvider
import org.gradle.language.base.plugins.LifecycleBasePlugin
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.Framework
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

/**
 * Registers the {@code checkFrameworkExports} task in a module that builds an iOS framework. A call
 * to {@code allowExport} registers the task too, so the task also runs in a module with no framework.
 */
final class FrameworkExportsSetup {

    static final String TASK_NAME = 'checkFrameworkExports'

    private FrameworkExportsSetup() {
    }

    /**
     * Registers the task once, gives it the resolved graph of each framework export configuration of
     * the module, and makes {@code check} depend on it.
     *
     * @param project the module that builds the framework or calls {@code allowExport}.
     * @return the task.
     */
    static TaskProvider<CheckFrameworkExportsTask> checkFrameworkExports(Project project) {
        if (project.tasks.names.contains(TASK_NAME)) {
            return project.tasks.named(TASK_NAME, CheckFrameworkExportsTask)
        }

        TaskProvider<CheckFrameworkExportsTask> task = project.tasks.register(TASK_NAME, CheckFrameworkExportsTask, (CheckFrameworkExportsTask check) -> {
            check.frameworkProject.set(project.path)
        })
        project.plugins.withId('org.jetbrains.kotlin.multiplatform', (Plugin ignored) -> addExportGraphs(project, task))
        project.plugins.withType(LifecycleBasePlugin).configureEach((LifecycleBasePlugin ignored) -> {
            project.tasks.named(LifecycleBasePlugin.CHECK_TASK_NAME).configure((Task check) -> check.dependsOn(task))
        })
        return task
    }

    private static void addExportGraphs(Project project, TaskProvider<CheckFrameworkExportsTask> task) {
        ConfigurationContainer configurations = project.configurations
        KotlinMultiplatformExtension multiplatform = project.extensions.getByType(KotlinMultiplatformExtension)
        multiplatform.targets.withType(KotlinNativeTarget).configureEach((KotlinNativeTarget target) -> {
            target.binaries.withType(Framework).configureEach((Framework framework) -> {
                Provider<ResolvedComponentResult> graph = configurations.named(framework.exportConfigurationName)
                    .flatMap((Configuration configuration) -> configuration.incoming.resolutionResult.rootComponent)
                task.configure((CheckFrameworkExportsTask check) -> check.exportGraphs.add(graph))
            })
        })
    }
}
