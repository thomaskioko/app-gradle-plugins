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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FrameworkExportsFunctionalTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `should pass and print each allowed module given presenter nav api and allowed exports`() {
        val project = fixture(exports = DEFAULT_EXPORTS + ":data:implementation", allowed = TWO_ALLOWED)

        val build = project.runner(":framework:checkFrameworkExports", "--info").build()

        assertEquals(TaskOutcome.SUCCESS, build.task(":framework:checkFrameworkExports")?.outcome)
        assertFalse(build.output.contains("Keeping Kotlin/Native cache defaults for Fixture"))
        assertOutputContains(build.output, "Allowed export :core:test-tags: Swift UI tests read the test tags")
        assertOutputContains(build.output, "Allowed export :data:implementation: Swift reads the cached shows")
    }

    @Test
    fun `should fail the check task given an implementation module export and no allowed module`() {
        val project = fixture(exports = listOf(":feature:presenter", ":data:implementation"), allowed = emptyMap())

        val build = project.runner(":framework:check").buildAndFail()

        assertEquals(TaskOutcome.FAILED, build.task(":framework:checkFrameworkExports")?.outcome)
        assertOutputContains(build.output, "exports modules that are not presenter, nav or api modules:\n  :data:implementation")
    }

    @Test
    fun `should fail and name the module and both fixes given an implementation module export`() {
        val project = fixture(exports = DEFAULT_EXPORTS + ":data:implementation")

        val build = project.runner(":framework:checkFrameworkExports").buildAndFail()

        assertOutputContains(build.output, "exports modules that are not presenter, nav or api modules:\n  :data:implementation")
        assertOutputContains(build.output, "Export the presenter, nav or api module that Swift needs instead")
        assertOutputContains(build.output, "allowExport(projects.data.implementation, \"<reason>\")")
    }

    @Test
    fun `should fail the build given an allowed module with a blank reason`() {
        val project = fixture(allowed = mapOf(":core:test-tags" to " "))

        val build = project.runner(":framework:help").buildAndFail()

        assertOutputContains(build.output, "allowExport(projects.core.testTags) needs a reason that says why Swift needs the module.")
    }

    @Test
    fun `should fail the build given an allowed module with a reason of only invisible characters`() {
        listOf("\\u2003", "\\u00A0", "\\u202F", "\\u200B").forEachIndexed { index, reason ->
            val project = fixture(allowed = mapOf(":core:test-tags" to reason), folder = "project-$index")

            val build = project.runner(":framework:help").buildAndFail()

            assertOutputContains(build.output, "allowExport(projects.core.testTags) needs a reason that says why Swift needs the module.")
        }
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
    fun `should fail the check task given an allowed module in a module with no framework`() {
        val project = fixture(exports = emptyList(), withFramework = false)

        val build = project.runner(":framework:check").buildAndFail()

        assertEquals(TaskOutcome.FAILED, build.task(":framework:checkFrameworkExports")?.outcome)
        assertOutputContains(build.output, "allowExport names modules that the iOS framework of :framework does not export:\n  :core:test-tags")
    }

    @Test
    fun `should pass and print the allowed module given an allowExport call before the framework`() {
        val project = fixture(allowFirst = true)

        val build = project.runner(":framework:checkFrameworkExports").build()

        assertEquals(TaskOutcome.SUCCESS, build.task(":framework:checkFrameworkExports")?.outcome)
        assertOutputContains(build.output, "Allowed export :core:test-tags: Swift UI tests read the test tags")
    }

    @Test
    fun `should pass given a library export`() {
        val project = fixture(libraries = listOf("com.arkivanov.essenty:lifecycle:2.5.0"))

        val build = project.runner(":framework:checkFrameworkExports").build()

        assertEquals(TaskOutcome.SUCCESS, build.task(":framework:checkFrameworkExports")?.outcome)
    }

    @Test
    fun `should fail and name the module given an implementation module that a transitive export adds`() {
        val project = fixture(transitiveExport = true, presenterApi = listOf(":data:implementation"))

        val build = project.runner(":framework:checkFrameworkExports").buildAndFail()

        assertOutputContains(build.output, "exports modules that are not presenter, nav or api modules:\n  :data:implementation")
    }

    @Test
    fun `should pass given an exported module with an implementation dependency and no transitive export`() {
        val project = fixture(presenterApi = listOf(":data:implementation"))

        val build = project.runner(":framework:checkFrameworkExports").build()

        assertEquals(TaskOutcome.SUCCESS, build.task(":framework:checkFrameworkExports")?.outcome)
    }

    @Test
    fun `should print each allowed module given a reused configuration cache`() {
        val project = fixture(exports = DEFAULT_EXPORTS + ":data:implementation", allowed = TWO_ALLOWED)

        val first = project.runner(":framework:checkFrameworkExports", "--configuration-cache").build()
        val second = project.runner(":framework:checkFrameworkExports", "--configuration-cache").build()

        listOf(first, second).forEach { build ->
            assertEquals(TaskOutcome.SUCCESS, build.task(":framework:checkFrameworkExports")?.outcome)
            assertOutputContains(build.output, "Allowed export :core:test-tags: Swift UI tests read the test tags")
            assertOutputContains(build.output, "Allowed export :data:implementation: Swift reads the cached shows")
        }
        assertOutputContains(second.output, "Reusing configuration cache.")
    }

    @Test
    fun `should build the simulator framework before the task that links it for Xcode`() {
        assumeTrue("The Kotlin Gradle plugin registers the link task only on macOS", System.getProperty("os.name").startsWith("Mac"))
        val project = fixture()
        val products = File(tempFolder.root, "app-abcdef/Build/Products/Debug-iphonesimulator")
        val xcode = mapOf(
            "CONFIGURATION" to "Debug",
            "SDK_NAME" to "iphonesimulator",
            "ARCHS" to "arm64",
            "BUILT_PRODUCTS_DIR" to products.path,
            "TARGET_BUILD_DIR" to products.path,
            "FRAMEWORKS_FOLDER_PATH" to "App.app/Frameworks",
        )

        val output = project.runnerWithEnvironment(xcode, ":framework:$LINK_TASK", "--dry-run").build().output

        val build = output.indexOf(":framework:assembleDebugAppleFrameworkForXcodeIosSimulatorArm64 SKIPPED")
        assertTrue(output, build >= 0)
        assertTrue(output, output.indexOf(":framework:$LINK_TASK SKIPPED") > build)
    }

    @Test
    fun `should keep the compiler cache default only for the selected simulator framework given an opt in`() {
        val project = fixture(
            frameworkArguments = """"Fixture", false, { it.target.name == "iosSimulatorArm64" && it.buildType.name == "DEBUG" }""",
        )

        val first = project.runner(":framework:checkFrameworkExports", "--configuration-cache", "--info").build()
        val second = project.runner(":framework:checkFrameworkExports", "--configuration-cache", "--info").build()

        assertEquals(
            listOf("Keeping Kotlin/Native cache defaults for Fixture on iosSimulatorArm64 DEBUG"),
            first.output.lines().filter { it.startsWith("Keeping Kotlin/Native cache defaults for Fixture") },
        )
        listOf(first, second).forEach { build ->
            assertEquals(TaskOutcome.SUCCESS, build.task(":framework:checkFrameworkExports")?.outcome)
            assertOutputContains(build.output, "Allowed export :core:test-tags: Swift UI tests read the test tags")
        }
        assertOutputContains(second.output, "Reusing configuration cache.")
    }

    private fun fixture(
        exports: List<String> = DEFAULT_EXPORTS,
        presenterApi: List<String> = emptyList(),
        transitiveExport: Boolean = false,
        libraries: List<String> = emptyList(),
        allowed: Map<String, String> = mapOf(":core:test-tags" to "Swift UI tests read the test tags"),
        allowFirst: Boolean = false,
        withFramework: Boolean = true,
        frameworkArguments: String = "\"Fixture\"",
        folder: String = "project",
    ): FixtureProject {
        val project = Fixtures.extract("framework-exports", tempFolder.newFolder(folder))
        val exportLines = exports.map { "        framework.export(${accessor(it)})" } +
            libraries.map { "        framework.export(\"$it\")" }
        val allowLines = allowed.map { (path, reason) -> "    allowExport(${accessor(path)}, \"$reason\")" }
        val transitiveLines = if (transitiveExport) listOf("        framework.transitiveExport = true") else emptyList()
        val frameworkLines = if (withFramework) {
            listOf("    addIosTargetsWithXcFramework($frameworkArguments) { framework ->") + transitiveLines + exportLines + "    }"
        } else {
            listOf("    addIosTargets()")
        }
        File(project.rootDir, "framework/build.gradle.kts").writeText(
            buildString {
                appendLine("plugins {")
                appendLine("    id(\"io.github.thomaskioko.gradle.plugins.multiplatform\")")
                appendLine("}")
                appendLine()
                appendLine("scaffold {")
                if (allowFirst) {
                    (allowLines + frameworkLines).forEach(::appendLine)
                } else {
                    (frameworkLines + allowLines).forEach(::appendLine)
                }
                appendLine("}")
            },
        )
        if (presenterApi.isNotEmpty()) {
            File(project.rootDir, "feature/presenter/build.gradle.kts").appendText(
                buildString {
                    appendLine()
                    appendLine("kotlin {")
                    appendLine("    sourceSets.commonMain.dependencies {")
                    presenterApi.forEach { path -> appendLine("        api(${accessor(path)})") }
                    appendLine("    }")
                    appendLine("}")
                },
            )
        }
        return project
    }

    private fun accessor(path: String): String =
        "projects." + path.removePrefix(":").split(":").joinToString(".") { segment ->
            segment.split("-").mapIndexed { index, word -> if (index == 0) word else word.replaceFirstChar(Char::uppercase) }.joinToString("")
        }

    private fun assertOutputContains(output: String, expected: String) {
        assertTrue("Expected '$expected' in the build output, got:\n$output", output.contains(expected))
    }

    private companion object {
        const val LINK_TASK = "symbolicLinkToAssembleDebugAppleFrameworkForXcodeIosSimulatorArm64"
        val DEFAULT_EXPORTS = listOf(":feature:presenter", ":feature:nav", ":core:api", ":core:test-tags")
        val TWO_ALLOWED = mapOf(
            ":core:test-tags" to "Swift UI tests read the test tags",
            ":data:implementation" to "Swift reads the cached shows",
        )
    }
}
