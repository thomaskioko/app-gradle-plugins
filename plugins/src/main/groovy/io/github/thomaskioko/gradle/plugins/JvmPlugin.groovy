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

import io.github.thomaskioko.gradle.plugins.extensions.BaseExtension
import io.github.thomaskioko.gradle.plugins.extensions.JvmExtension
import io.github.thomaskioko.gradle.plugins.setup.TestSetupKt
import io.github.thomaskioko.gradle.plugins.utils.JvmDisableTasksKt
import io.github.thomaskioko.gradle.plugins.utils.VersionCatalogKt
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.api.tasks.testing.Test

/**
 * Configures a JVM-only Kotlin module with the project's defaults.
 *
 * <p>Apply this plugin on a pure JVM module such as a server, a CLI, or a JVM library that does
 * not need an Android target. The plugin applies {@code org.jetbrains.kotlin.jvm}, chains
 * {@link BasePlugin} for the shared Kotlin configuration, registers the {@code jvm} sub-DSL
 * ({@link io.github.thomaskioko.gradle.plugins.extensions.JvmExtension}) on {@code scaffold {}},
 * sets the Java source and target compatibility from the project's catalog, sets the
 * {@code --release} flag on every {@code JavaCompile} task, runs the project's test setup on every
 * {@code Test} task, and attaches the module's {@code test} task to the
 * {@link BasePlugin#LINUX_TEST} aggregate.</p>
 *
 * <h2>Usage</h2>
 * <pre>
 * plugins {
 *   id("io.github.thomaskioko.gradle.plugins.jvm")
 * }
 *
 * scaffold {
 *   useAndroidLint()
 * }
 * </pre>
 */
abstract class JvmPlugin implements Plugin<Project> {

    /**
     * Applies the Kotlin JVM plugin and adds the {@code jvm {}} block.
     *
     * @param target the JVM module the plugin is applied to.
     */
    @Override
    void apply(Project target) {
        target.plugins.apply('org.jetbrains.kotlin.jvm')
        target.plugins.apply(BasePlugin)

        target.extensions.getByType(BaseExtension).extensions.create('jvm', JvmExtension)

        target.extensions.configure(JavaPluginExtension, (JavaPluginExtension ext) -> {
            ext.sourceCompatibility = VersionCatalogKt.getJavaTargetVersion(target).get()
            ext.targetCompatibility = VersionCatalogKt.getJavaTargetVersion(target).get()
        })

        target.tasks.withType(JavaCompile).configureEach((JavaCompile task) -> {
            task.options.release.set(Integer.parseInt(VersionCatalogKt.getJavaTargetVersion(target).get().majorVersion))
        })

        target.tasks.withType(Test).configureEach((Test task) -> {
            TestSetupKt.setupTests(task)
        })

        target.tasks.named(BasePlugin.LINUX_TEST).configure((Task task) -> {
            task.dependsOn('test')
        })

        JvmDisableTasksKt.disableKotlinLibraryTasks(target)
    }
}
