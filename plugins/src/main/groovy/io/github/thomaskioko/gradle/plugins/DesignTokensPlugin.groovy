/*
 * Copyright 2027 Thomas Kioko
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

import io.github.thomaskioko.gradle.plugins.properties.ScaffoldProperties
import io.github.thomaskioko.gradle.plugins.utils.Extensions
import io.github.thomaskioko.gradle.tasks.GenerateDesignTokensTask
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.tasks.TaskProvider

/**
 * Generates Kotlin, Swift and Android XML values from the {@code tokens.json} file of a module.
 *
 * <p>Apply this plugin on a module of its own that holds {@code tokens.json}. The plugin applies
 * {@link AndroidPlugin}, so the module is an Android library without Compose, and registers
 * {@code generateDesignTokens}. The Android build, Spotless and the dependency analysis of the module
 * run that task first. The Swift files go to the folder that the
 * {@code scaffold.designTokens.swiftDir} Gradle property names, from the root project folder. Without
 * the property the task writes no Swift file.</p>
 *
 * <h2>Usage</h2>
 * <pre>
 * plugins {
 *   id("io.github.thomaskioko.gradle.plugins.design.tokens")
 * }
 * </pre>
 */
final class DesignTokensPlugin implements Plugin<Project> {

    /**
     * Sets the module up as an Android library and registers {@code generateDesignTokens}.
     *
     * @param target the module that holds {@code tokens.json}.
     */
    @Override
    void apply(Project target) {
        target.plugins.apply(AndroidPlugin)
        ScaffoldProperties properties = ScaffoldProperties.scaffoldProperties(target)

        TaskProvider<GenerateDesignTokensTask> generate = target.tasks.register('generateDesignTokens', GenerateDesignTokensTask, (GenerateDesignTokensTask task) -> {
            task.tokensFile.set(target.layout.projectDirectory.file('tokens.json'))
            task.packageName.set(Extensions.pathBasedAndroidNamespace(target))
            task.swiftPath.set(properties.designTokensSwiftDir.filter((String path) -> !path.isEmpty()))
            task.rootDirectory.set(target.isolated.rootProject.projectDirectory)
            task.kotlinDirectory.set(target.layout.projectDirectory.dir('src/main/kotlin'))
            task.resourceDirectory.set(target.layout.projectDirectory.dir('src/main/res'))
        })

        target.tasks.configureEach((Task task) -> {
            if (readsSources(task.name)) {
                task.dependsOn(generate)
            }
        })
    }

    private static boolean readsSources(String taskName) {
        return taskName == 'preBuild' || taskName.startsWith('spotless') || taskName.startsWith('explode')
    }
}
