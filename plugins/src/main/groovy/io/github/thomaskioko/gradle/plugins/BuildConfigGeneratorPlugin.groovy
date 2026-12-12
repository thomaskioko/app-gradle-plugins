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

import io.github.thomaskioko.gradle.plugins.extensions.BuildConfigExtension
import io.github.thomaskioko.gradle.tasks.BuildConfigGeneratorTask
import kotlin.text.StringsKt
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.AppliedPlugin
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.TaskProvider
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinSourceSet
import org.jetbrains.kotlin.gradle.tasks.KotlinJvmCompile

/**
 * Generates a Kotlin {@code BuildConfig} object with compile-time constants.
 *
 * <p>Apply this plugin on a Kotlin Multiplatform module that needs build-time constants without
 * storing secrets in source control. The plugin registers the {@code buildConfig {}} extension
 * ({@link BuildConfigExtension}), the {@code generateBuildConfig} task, makes every Kotlin compile
 * task depend on the generator, and adds the generated sources to {@code commonMain}. Constants
 * can be declared as literal values or read at configuration time from {@code local.properties}
 * or environment variables.</p>
 *
 * <h2>Usage</h2>
 * <pre>
 * plugins {
 *   id("io.github.thomaskioko.gradle.plugins.buildconfig")
 * }
 *
 * buildConfig {
 *   packageName.set("com.thomaskioko.tvmaniac.core.base")
 *   buildConfigField("TMDB_API_KEY")
 * }
 * </pre>
 */
final class BuildConfigGeneratorPlugin implements Plugin<Project> {

    /**
     * Creates {@code buildConfig {}}, registers {@code generateBuildConfig} and makes every Kotlin
     * compilation wait for it.
     *
     * @param target the Kotlin Multiplatform module the plugin is applied to.
     */
    @Override
    void apply(Project target) {
        BuildConfigExtension extension = target.extensions.create('buildConfig', BuildConfigExtension, target)
        ListProperty<String> missingKeys = extension.'getMissingKeys$io_github_thomaskioko_gradle_plugins_plugins'()

        TaskProvider<BuildConfigGeneratorTask> generateBuildConfigTask = target.tasks.register(
            'generateBuildConfig',
            BuildConfigGeneratorTask,
            (BuildConfigGeneratorTask task) -> {
                task.group = 'build'
                task.description = 'Generates BuildConfig with compile-time constants'

                task.packageName.set(extension.packageName)
                task.stringFields.set(extension.stringFields)
                task.booleanFields.set(extension.booleanFields)
                task.intFields.set(extension.intFields)
                task.missingKeys.set(missingKeys)
            },
        )

        target.tasks.withType(KotlinJvmCompile).configureEach((KotlinJvmCompile compileTask) -> {
            compileTask.dependsOn(generateBuildConfigTask)
        })

        target.pluginManager.withPlugin('org.jetbrains.kotlin.multiplatform', (AppliedPlugin plugin) -> {
            target.extensions.configure(KotlinMultiplatformExtension, (KotlinMultiplatformExtension kotlin) -> {
                kotlin.sourceSets.named('commonMain', (KotlinSourceSet sourceSet) -> {
                    sourceSet.kotlin.srcDir(generateBuildConfigTask.map((BuildConfigGeneratorTask task) -> task.outputDirectory))
                })
            })
        })

        target.afterEvaluate { Project project ->
            String pkg = extension.packageName.orNull
            if (pkg == null || StringsKt.isBlank(pkg)) {
                project.logger.warn(
                    [
                        '⚠️  BuildConfig plugin: packageName is not set!',
                        '   Please configure in build.gradle.kts:',
                        '   buildConfig {',
                        '       packageName.set("your.package.name")',
                        '   }',
                    ].join('\n'),
                )
            } else {
                project.logger.info("BuildConfig plugin configured for package: ${pkg}")
            }
        }
    }
}
