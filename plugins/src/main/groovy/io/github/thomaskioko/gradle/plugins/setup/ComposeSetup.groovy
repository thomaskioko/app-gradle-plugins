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

import io.github.thomaskioko.gradle.plugins.properties.ScaffoldPropertiesKt
import org.gradle.api.Project
import org.gradle.api.file.Directory
import org.gradle.api.file.RegularFile
import org.gradle.api.provider.Provider
import org.jetbrains.kotlin.compose.compiler.gradle.ComposeCompilerGradlePluginExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType

/**
 * Sets up the Compose compiler plugin.
 */
final class ComposeSetup {

    private ComposeSetup() {
    }

    /**
     * Applies the Compose compiler plugin and configures its extension: source information, the
     * optional compose reports, the stability configuration file of the root project, and the
     * Kotlin platforms the compiler runs on.
     *
     * @param project the project that receives the Compose compiler plugin.
     */
    static void setupCompose(Project project) {
        project.plugins.apply('org.jetbrains.kotlin.plugin.compose')

        ComposeCompilerGradlePluginExtension compiler = project.extensions.getByType(ComposeCompilerGradlePluginExtension)

        // Needed for Layout Inspector to be able to see all of the nodes in the component tree:
        // https://issuetracker.google.com/issues/338842143
        compiler.includeSourceInformation.set(true)

        if (ScaffoldPropertiesKt.scaffoldProperties(project).composeReports.get()) {
            Provider<Directory> destination = project.layout.buildDirectory.map((Directory buildDirectory) -> buildDirectory.dir('reports').dir('compose'))
            compiler.metricsDestination.set(destination)
            compiler.reportsDestination.set(destination)
        }

        RegularFile stabilityFile = project.layout.projectDirectory.file(new File(project.rootDir, 'compose-stability.conf').absolutePath)
        compiler.stabilityConfigurationFiles.add(stabilityFile)

        List<KotlinPlatformType> platforms = new ArrayList<>()
        for (KotlinPlatformType platform : KotlinPlatformType.values()) {
            if (platform != KotlinPlatformType.native && platform != KotlinPlatformType.jvm && platform != KotlinPlatformType.wasm) {
                platforms.add(platform)
            }
        }
        compiler.targetKotlinPlatforms.set(platforms)
    }
}
