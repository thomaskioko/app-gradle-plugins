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

import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.provider.Provider
import org.gradle.testfixtures.ProjectBuilder
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.junit.Assert.assertEquals
import org.junit.Test

class DependencyExtensionsTest {
    @Test
    fun `should add the processor to the uppercase configuration given a first letter with its own title case`() {
        val project = ProjectBuilder.builder().build()
        project.plugins.apply("org.jetbrains.kotlin.multiplatform")
        project.extensions.getByType(KotlinMultiplatformExtension::class.java).jvm("\u01C6vm")
        listOf("kspCommonMainMetadata", "ksp\u01C4vm", "ksp\u01C5vm").forEach { project.configurations.maybeCreate(it) }
        @Suppress("UNCHECKED_CAST")
        val processor = project.provider { project.dependencies.create("com.example:processor:1.0") } as Provider<MinimalExternalModuleDependency>

        DependencyExtensions.addKspDependencyForAllTargets(project, processor)

        assertEquals(listOf("processor"), project.configurations.getByName("ksp\u01C4vm").dependencies.map { it.name })
        assertEquals(emptyList<String>(), project.configurations.getByName("ksp\u01C5vm").dependencies.map { it.name })
    }
}
