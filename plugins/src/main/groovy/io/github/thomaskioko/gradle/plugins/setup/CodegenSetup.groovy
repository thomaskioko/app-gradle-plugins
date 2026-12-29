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
import org.gradle.api.provider.Provider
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
        if (isAndroidPresenterBuild(project)) {
            project.plugins.apply('com.google.devtools.ksp')
            project.dependencies.add('kspAndroid', processor)

            // Common presenter code references the graphs. Android sources alone are invisible to it.
            KotlinMultiplatformExtension kotlin = project.extensions.getByType(KotlinMultiplatformExtension)
            kotlin.sourceSets.named('commonMain', (KotlinSourceSet sourceSet) -> {
                sourceSet.kotlin.srcDir(KspGradleSubplugin.getKspKotlinOutputDir(project, 'androidMain', 'android'))
            })
        } else {
            KspSetup.setupKsp(project)
            DependencyExtensions.addKspDependencyForCommonMain(project, processor)
        }
    }

    private static boolean isAndroidPresenterBuild(Project project) {
        if (!project.path.endsWith(':presenter') || !project.plugins.hasPlugin('com.android.kotlin.multiplatform.library')) {
            return false
        }

        // A debug-only project can still run JVM tests or build the iOS framework.
        List<String> tasks = project.gradle.startParameter.taskNames
        return tasks.size() == 1 && tasks.get(0) in [':app:assembleDebug', 'app:assembleDebug'] &&
            !GradlePropertiesExtensions.isIosDebugBuildEnabled(project)
    }
}
