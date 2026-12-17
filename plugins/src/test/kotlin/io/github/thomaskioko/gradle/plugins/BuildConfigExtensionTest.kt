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
import org.gradle.api.Project
import org.gradle.testfixtures.ProjectBuilder
import org.junit.Assert.assertEquals
import org.junit.Test

class BuildConfigExtensionTest {

    private fun buildConfig(project: Project): BuildConfigExtension =
        project.extensions.create("buildConfig", BuildConfigExtension::class.java, project)

    @Test
    fun `should read the key from local properties`() {
        val project = ProjectBuilder.builder().build()
        project.rootDir.resolve("local.properties").writeText("TVMANIAC_TEST_KEY=abc123\n")
        val extension = buildConfig(project)

        extension.buildConfigField("TVMANIAC_TEST_KEY")

        assertEquals(mapOf("TVMANIAC_TEST_KEY" to "abc123"), extension.stringFields.get())
    }

    @Test
    fun `should list the key as missing given no local properties or environment value`() {
        val project = ProjectBuilder.builder().build()
        val extension = buildConfig(project)

        extension.buildConfigField("TVMANIAC_MISSING_KEY")

        assertEquals(listOf("TVMANIAC_MISSING_KEY"), extension.missingKeys.get())
        assertEquals(mapOf("TVMANIAC_MISSING_KEY" to ""), extension.stringFields.get())
    }

    @Test
    fun `should list the secret field name given a value in local properties`() {
        val project = ProjectBuilder.builder().build()
        project.rootDir.resolve("local.properties").writeText("TVMANIAC_TEST_KEY=abc123\n")
        val extension = buildConfig(project)

        extension.buildConfigField("TVMANIAC_TEST_KEY")

        assertEquals(setOf("TVMANIAC_TEST_KEY"), extension.secretFieldNames.get())
    }

    @Test
    fun `should list the secret field name given no local properties or environment value`() {
        val project = ProjectBuilder.builder().build()
        val extension = buildConfig(project)

        extension.buildConfigField("TVMANIAC_MISSING_KEY")

        assertEquals(setOf("TVMANIAC_MISSING_KEY"), extension.secretFieldNames.get())
    }

    @Test
    fun `should list each secret field name and no string field given an environment variable with the string field name`() {
        val project = ProjectBuilder.builder().build()
        project.rootDir.resolve("local.properties").writeText("TVMANIAC_TEST_KEY=abc123\n")
        val extension = buildConfig(project)
        val environmentName = System.getenv().keys.first()

        extension.buildConfigField("TVMANIAC_TEST_KEY")
        extension.stringField(environmentName, "literal")
        extension.buildConfigField("TVMANIAC_MISSING_KEY")

        assertEquals(setOf("TVMANIAC_TEST_KEY", "TVMANIAC_MISSING_KEY"), extension.secretFieldNames.get())
    }
}
