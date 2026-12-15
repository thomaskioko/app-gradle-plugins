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
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.artifacts.ConfigurationContainer
import org.gradle.api.artifacts.ProjectDependency
import org.gradle.api.tasks.TaskProvider
import org.gradle.language.base.plugins.LifecycleBasePlugin
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.mpp.Framework
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

/**
 * Registers the {@code checkFrameworkExports} task in a module that builds an iOS framework.
 */
final class FrameworkExportsSetup {

    static final String TASK_NAME = 'checkFrameworkExports'

    private FrameworkExportsSetup() {
    }

    /**
     * Registers the task once, gives it the project modules that the frameworks of the module export,
     * and makes {@code check} depend on it.
     *
     * @param project the module that builds the framework.
     * @return the task.
     */
    static TaskProvider<CheckFrameworkExportsTask> checkFrameworkExports(Project project) {
        if (project.tasks.names.contains(TASK_NAME)) {
            return project.tasks.named(TASK_NAME, CheckFrameworkExportsTask)
        }

        ConfigurationContainer configurations = project.configurations
        TaskProvider<CheckFrameworkExportsTask> task = project.tasks.register(TASK_NAME, CheckFrameworkExportsTask, (CheckFrameworkExportsTask check) -> {
            check.frameworkProject.set(project.path)
            check.exportedProjects.set(project.provider(() -> exportedProjects(project, configurations)))
        })
        project.plugins.withType(LifecycleBasePlugin).configureEach((LifecycleBasePlugin ignored) -> {
            project.tasks.named(LifecycleBasePlugin.CHECK_TASK_NAME).configure((Task check) -> check.dependsOn(task))
        })
        return task
    }

    private static List<String> exportedProjects(Project project, ConfigurationContainer configurations) {
        KotlinMultiplatformExtension multiplatform = project.extensions.findByType(KotlinMultiplatformExtension)
        if (multiplatform == null) {
            return new ArrayList<String>()
        }
        SortedSet<String> paths = new TreeSet<>()
        multiplatform.targets.withType(KotlinNativeTarget).each { KotlinNativeTarget target ->
            target.binaries.withType(Framework).each { Framework framework ->
                configurations.getByName(framework.exportConfigurationName).allDependencies.withType(ProjectDependency).each { ProjectDependency dependency ->
                    paths.add(dependency.path)
                }
            }
        }
        return new ArrayList<String>(paths)
    }
}
