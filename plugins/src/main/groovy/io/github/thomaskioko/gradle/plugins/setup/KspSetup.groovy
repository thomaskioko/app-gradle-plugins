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

import com.google.devtools.ksp.gradle.KspExtension
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.file.Directory
import org.gradle.api.file.FileTreeElement
import org.gradle.api.plugins.AppliedPlugin
import org.gradle.api.provider.Provider
import org.gradle.api.specs.Spec
import org.gradle.process.CommandLineArgumentProvider
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinSourceSet
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask

/**
 * Applies the KSP plugin and wires its {@code commonMain} metadata run.
 */
final class KspSetup {

    private KspSetup() {
    }

    /**
     * Applies the KSP plugin without processor arguments.
     *
     * @param project the project that receives the KSP plugin.
     * @see #setupKsp(Project, List)
     */
    static void setupKsp(Project project) {
        setupKsp(project, new ArrayList<CommandLineArgumentProvider>())
    }

    /**
     * Applies the KSP plugin and threads any caller-supplied processor arguments into
     * {@link KspExtension}.
     *
     * <p>For Kotlin Multiplatform projects, also registers {@code kspCommonMainKotlinMetadata} as
     * the canonical source of truth for code generated from {@code commonMain} annotations: its
     * output directory is added to the {@code commonMain} Kotlin source set, and every Kotlin
     * compilation task and per-target {@code ksp*} task gains an explicit dependency on it. Without
     * this wiring the IDE flags KSP-generated symbols referenced from {@code commonMain} as
     * unresolved even though Gradle compiles cleanly, and per-target compilations can race the
     * metadata task.</p>
     *
     * @param project the project that receives the KSP plugin.
     * @param arguments the processor arguments added to the KSP extension, in order.
     */
    static void setupKsp(Project project, List<CommandLineArgumentProvider> arguments) {
        project.plugins.apply('com.google.devtools.ksp')

        project.extensions.configure(KspExtension, (KspExtension extension) -> {
            for (CommandLineArgumentProvider argument : arguments) {
                extension.arg(argument)
            }
        })

        project.pluginManager.withPlugin('org.jetbrains.kotlin.multiplatform', (AppliedPlugin plugin) -> {
            registerCommonMainKspMetadataSource(project)
        })
    }

    /**
     * Wires {@code kspCommonMainKotlinMetadata} output into the {@code commonMain} source set and
     * orders every downstream task after it.
     *
     * <p>Adds {@code build/generated/ksp/metadata/commonMain/kotlin} as a generated
     * {@code commonMain} source directory so the IDE indexes generated symbols alongside hand-written
     * {@code commonMain} code. Configures every Kotlin compilation task and per-target {@code ksp*}
     * task (except the metadata task itself) to depend on {@code kspCommonMainKotlinMetadata} so
     * Gradle never reads the generated output before it is produced.</p>
     *
     * @param project the Kotlin Multiplatform project to wire.
     */
    private static void registerCommonMainKspMetadataSource(Project project) {
        Provider<Directory> metadataDir = project.layout.buildDirectory.dir('generated/ksp/metadata/commonMain/kotlin')

        project.extensions.configure(KotlinMultiplatformExtension, (KotlinMultiplatformExtension kotlin) -> {
            kotlin.sourceSets.named('commonMain', (KotlinSourceSet sourceSet) -> {
                // Target KSP tasks read kotlin.srcDirs, but metadata KSP reads kotlin.files.
                // Keep the root for downstream processors and compile its files as generated sources.
                sourceSet.kotlin.srcDir(metadataDir)
                Spec<FileTreeElement> generated = (FileTreeElement entry) -> entry.file.toPath().startsWith(metadataDir.get().asFile.toPath())
                sourceSet.kotlin.exclude(generated)
                sourceSet.generatedKotlin.srcDir(metadataDir)
            })
        })

        project.tasks.configureEach((Task task) -> {
            if (task.name == 'kspCommonMainKotlinMetadata') return
            if (task.name.startsWith('ksp') || task instanceof KotlinCompilationTask) {
                task.dependsOn('kspCommonMainKotlinMetadata')
            }
        })
    }
}
