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

import com.google.devtools.ksp.gradle.KspGradleSubplugin
import io.github.thomaskioko.gradle.plugins.utils.DependencyExtensions
import io.github.thomaskioko.gradle.plugins.utils.GradlePropertiesExtensions
import io.github.thomaskioko.gradle.plugins.utils.VersionCatalog
import org.gradle.api.Project
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.file.Directory
import org.gradle.api.file.FileTreeElement
import org.gradle.api.provider.Provider
import org.gradle.api.specs.Spec
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinSourceSet

/**
 * Wires the navigation codegen into a consumer module.
 */
final class CodegenSetup {

    private CodegenSetup() {
    }

    /**
     * Applies Metro when absent, applies KSP, adds the codegen annotations to the implementation
     * dependencies, and registers the navigation processor.
     *
     * @param project the project that receives the codegen.
     */
    static void setupCodegen(Project project) {
        // Codegen relies on Metro's annotation processing; ensure Metro is configured first.
        if (!project.plugins.hasPlugin('dev.zacsweers.metro')) {
            MetroSetup.setupMetro(project)
        }

        DependencyExtensions.addImplementationDependency(project, VersionCatalog.getDependency(project, 'codegen-annotations'))
        Provider<MinimalExternalModuleDependency> processor = VersionCatalog.getDependency(project, 'codegen-processor')
        String target = presenterCodegenTarget(project)
        if (target != null) {
            project.plugins.apply('com.google.devtools.ksp')
            project.dependencies.add(target == 'jvm' ? 'kspJvm' : 'kspAndroid', processor)

            // Shared presenter code references the generated navigation graphs.
            KotlinMultiplatformExtension kotlin = project.extensions.getByType(KotlinMultiplatformExtension)
            Provider<Directory> output = KspGradleSubplugin.getKspKotlinOutputDir(project, target + 'Main', target)
            kotlin.sourceSets.named('commonMain', (KotlinSourceSet sourceSet) -> {
                sourceSet.kotlin.srcDir(output)
            })
            if (target == 'jvm') {
                // Kotlin requires each file to belong to one source set. KSP registers this directory
                // in generatedKotlin with isolated projects and in kotlin otherwise.
                kotlin.sourceSets.named('jvmMain', (KotlinSourceSet jvm) -> {
                    Spec<FileTreeElement> generated = (FileTreeElement entry) -> entry.file.toPath().startsWith(output.get().asFile.toPath())
                    jvm.generatedKotlin.exclude(generated)
                    jvm.kotlin.exclude(generated)
                })
            }
        } else {
            KspSetup.setupKsp(project)
            DependencyExtensions.addKspDependencyForCommonMain(project, processor)
        }
    }

    private static String presenterCodegenTarget(Project project) {
        if (!project.path.endsWith(':presenter') || !project.plugins.hasPlugin('com.android.kotlin.multiplatform.library')) {
            return null
        }

        List<String> tasks = project.gradle.startParameter.taskNames
        if (tasks.size() != 1 || GradlePropertiesExtensions.isIosDebugBuildEnabled(project)) {
            return null
        }

        String task = tasks.get(0)
        if (task in [':app:assembleDebug', 'app:assembleDebug']) {
            return 'android'
        }
        // A presenter test can also compile other presenters on its JVM classpath.
        if (task.endsWith(':presenter:jvmTest') || task == 'presenter:jvmTest') {
            KotlinMultiplatformExtension kotlin = project.extensions.getByType(KotlinMultiplatformExtension)
            if (kotlin.targets.names.contains('jvm')) {
                return 'jvm'
            }
        }
        return null
    }
}
