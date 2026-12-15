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
package io.github.thomaskioko.gradle.plugins.functional

import org.gradle.testkit.runner.TaskOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FrameworkExportsFunctionalTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `should pass and print each allowed module given presenter nav api and allowed exports`() {
        val project = fixture()

        val build = project.runner(":framework:checkFrameworkExports").build()

        assertEquals(TaskOutcome.SUCCESS, build.task(":framework:checkFrameworkExports")?.outcome)
        assertOutputContains(build.output, "Allowed export :core:test-tags: Swift UI tests read the test tags")
    }

    @Test
    fun `should run the export check given the check task`() {
        val project = fixture()

        val build = project.runner(":framework:check", "--dry-run").build()

        assertOutputContains(build.output, ":framework:checkFrameworkExports SKIPPED")
    }

    @Test
    fun `should fail and name the module and both fixes given an implementation module export`() {
        val project = fixture(
            exports = DEFAULT_EXPORTS + ":data:implementation",
        )

        val build = project.runner(":framework:checkFrameworkExports").buildAndFail()

        assertOutputContains(build.output, "exports modules that are not presenter, nav or api modules:\n  :data:implementation")
        assertOutputContains(build.output, "Export the presenter, nav or api module that Swift needs instead")
        assertOutputContains(build.output, "allowExport(\":data:implementation\", \"<reason>\")")
    }

    @Test
    fun `should fail the build given an allowed module with a blank reason`() {
        val project = fixture(allowed = mapOf(":core:test-tags" to " "))

        val build = project.runner(":framework:help").buildAndFail()

        assertOutputContains(build.output, "allowExport(\":core:test-tags\") needs a reason that says why Swift needs the module.")
    }

    @Test
    fun `should fail and name the entry given an allowed module that is not exported`() {
        val project = fixture(
            allowed = mapOf(
                ":core:test-tags" to "Swift UI tests read the test tags",
                ":data:implementation" to "No longer exported",
            ),
        )

        val build = project.runner(":framework:checkFrameworkExports").buildAndFail()

        assertOutputContains(build.output, "allowExport names modules that the iOS framework of :framework does not export:\n  :data:implementation")
        assertOutputContains(build.output, "Remove these allowExport calls.")
    }

    @Test
    fun `should pass given a library export`() {
        val project = fixture(
            libraries = listOf("com.arkivanov.essenty:lifecycle:2.5.0"),
        )

        val build = project.runner(":framework:checkFrameworkExports").build()

        assertEquals(TaskOutcome.SUCCESS, build.task(":framework:checkFrameworkExports")?.outcome)
    }

    @Test
    fun `should print each allowed module given a reused configuration cache`() {
        val project = fixture()

        project.runner(":framework:checkFrameworkExports", "--configuration-cache").build()
        val build = project.runner(":framework:checkFrameworkExports", "--configuration-cache").build()

        assertOutputContains(build.output, "Reusing configuration cache.")
        assertEquals(TaskOutcome.SUCCESS, build.task(":framework:checkFrameworkExports")?.outcome)
        assertOutputContains(build.output, "Allowed export :core:test-tags: Swift UI tests read the test tags")
    }

    private fun fixture(
        exports: List<String> = DEFAULT_EXPORTS,
        libraries: List<String> = emptyList(),
        allowed: Map<String, String> = mapOf(":core:test-tags" to "Swift UI tests read the test tags"),
    ): FixtureProject {
        val project = Fixtures.extract("framework-exports", tempFolder.newFolder("project"))
        val exportLines = exports.map { "        framework.export(project(\"$it\"))" } +
            libraries.map { "        framework.export(\"$it\")" }
        val allowLines = allowed.map { (path, reason) -> "    allowExport(\"$path\", \"$reason\")" }
        File(project.rootDir, "framework/build.gradle.kts").writeText(
            buildString {
                appendLine("plugins {")
                appendLine("    id(\"io.github.thomaskioko.gradle.plugins.multiplatform\")")
                appendLine("}")
                appendLine()
                appendLine("scaffold {")
                appendLine("    addIosTargetsWithXcFramework(\"Fixture\") { framework ->")
                exportLines.forEach(::appendLine)
                appendLine("    }")
                allowLines.forEach(::appendLine)
                appendLine("}")
            },
        )
        return project
    }

    private fun assertOutputContains(output: String, expected: String) {
        assertTrue("Expected '$expected' in the build output, got:\n$output", output.contains(expected))
    }

    private companion object {
        val DEFAULT_EXPORTS = listOf(":feature:presenter", ":feature:nav", ":core:api", ":core:test-tags")
    }
}
