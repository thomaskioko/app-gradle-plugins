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
package io.github.thomaskioko.gradle.plugins.utils

import org.gradle.api.Project
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.provider.Provider
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinProjectExtensionKt

/**
 * Adds dependencies to the configurations of a project, and picks the configuration by the Kotlin
 * plugin that the project applies.
 */
final class DependencyExtensions {

    private DependencyExtensions() {
    }

    /**
     * Adds a dependency to the {@code implementation} configuration, or to
     * {@code commonMainImplementation} when the project is Kotlin Multiplatform.
     *
     * <p>Accepts both a single dependency and a bundle.</p>
     *
     * @param project the project that receives the dependency.
     * @param dependency the dependency to add, ignored when {@code null}.
     */
    static void addImplementationDependency(Project project, Provider<?> dependency) {
        if (dependency == null) return

        String configuration = KotlinProjectExtensionKt.getKotlinExtension(project) instanceof KotlinMultiplatformExtension
            ? 'commonMainImplementation'
            : 'implementation'
        project.dependencies.add(configuration, dependency)
    }

    /**
     * Registers a KSP processor against every target of the project.
     *
     * <p>For Kotlin Multiplatform projects, attaches the dependency to the per-target
     * {@code ksp<Target>} configurations. Single-platform projects fall back to the default
     * {@code ksp} configuration.</p>
     *
     * @param project the project that receives the processor.
     * @param dependency the KSP processor to add.
     */
    static void addKspDependencyForAllTargets(Project project, Provider<MinimalExternalModuleDependency> dependency) {
        if (!isKmpProject(project)) {
            project.dependencies.add('ksp', dependency)
            return
        }

        for (String name : project.extensions.getByType(KotlinMultiplatformExtension).targets.names) {
            String target = name.isEmpty() ? name : String.valueOf(Character.toUpperCase(name.charAt(0))) + name.substring(1)
            String targetConfigSuffix = 'Metadata' == target ? 'CommonMainMetadata' : target
            project.dependencies.add('ksp' + targetConfigSuffix, dependency)
        }
    }

    /**
     * Registers a KSP processor that should run only against {@code commonMain} sources.
     *
     * <p>For Kotlin Multiplatform projects, attaches the dependency to the
     * {@code kspCommonMainMetadata} configuration so the processor runs once on shared sources and
     * downstream targets pick the generated symbols up through the {@code commonMain} source set
     * wired by {@code setupKsp}. Single-platform projects fall back to the default {@code ksp}
     * configuration.</p>
     *
     * <p>Prefer this over {@link #addKspDependencyForAllTargets} for processors whose annotations
     * live in {@code commonMain}, since attaching the same processor to per-target configurations
     * would generate the same classes again from each target compilation and trigger redeclaration
     * errors.</p>
     *
     * @param project the project that receives the processor.
     * @param dependency the KSP processor to add.
     */
    static void addKspDependencyForCommonMain(Project project, Provider<MinimalExternalModuleDependency> dependency) {
        if (isKmpProject(project)) {
            project.dependencies.add('kspCommonMainMetadata', dependency)
        } else {
            project.dependencies.add('ksp', dependency)
        }
    }

    private static boolean isKmpProject(Project project) {
        return project.extensions.findByType(KotlinMultiplatformExtension) != null
    }
}
