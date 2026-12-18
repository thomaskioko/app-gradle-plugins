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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SwiftStringKeysFunctionalTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `should fail and name the generate task given a stale Swift file`() {
        val project = fixture()
        File(project.rootDir, SWIFT_FILE).apply {
            parentFile.mkdirs()
            writeText("public enum StringKey: String {\n}\n")
        }

        val build = project.runner(":checkSwiftStringKeys").buildAndFail()

        assertEquals(TaskOutcome.FAILED, build.task(":checkSwiftStringKeys")?.outcome)
        assertTrue(build.output.contains("generateSwiftStringKeys"))
        assertTrue(build.output.contains(SWIFT_FILE))
    }

    @Test
    fun `should fail given no Swift file`() {
        val project = fixture()

        val build = project.runner(":checkSwiftStringKeys").buildAndFail()

        assertTrue(build.output.contains("generateSwiftStringKeys"))
    }

    @Test
    fun `should write the exact file and pass the check given the generate task ran`() {
        val project = fixture()

        val generate = project.runner(":generateSwiftStringKeys").build()
        val check = project.runner(":checkSwiftStringKeys").build()

        assertEquals(TaskOutcome.SUCCESS, generate.task(":generateSwiftStringKeys")?.outcome)
        assertEquals(TaskOutcome.SUCCESS, check.task(":checkSwiftStringKeys")?.outcome)
        assertEquals(EXPECTED, File(project.rootDir, SWIFT_FILE).readText())
    }

    @Test
    fun `should fail the check again given a Swift file edited after a passing check`() {
        val project = fixture()
        project.runner(":generateSwiftStringKeys").build()
        project.runner(":checkSwiftStringKeys").build()
        File(project.rootDir, SWIFT_FILE).appendText("\n")

        val build = project.runner(":checkSwiftStringKeys").buildAndFail()

        assertEquals(TaskOutcome.FAILED, build.task(":checkSwiftStringKeys")?.outcome)
    }

    @Test
    fun `should skip the second check given nothing changed`() {
        val project = fixture()
        project.runner(":generateSwiftStringKeys").build()
        project.runner(":checkSwiftStringKeys").build()

        val build = project.runner(":checkSwiftStringKeys").build()

        assertEquals(TaskOutcome.UP_TO_DATE, build.task(":checkSwiftStringKeys")?.outcome)
    }

    @Test
    fun `should run checkSwiftStringKeys given the check task`() {
        val project = fixture()
        project.runner(":generateSwiftStringKeys").build()

        val build = project.runner(":check").build()

        assertEquals(TaskOutcome.SUCCESS, build.task(":checkSwiftStringKeys")?.outcome)
    }

    @Test
    fun `should fail the check task given a stale Swift file`() {
        val project = fixture()
        File(project.rootDir, SWIFT_FILE).apply {
            parentFile.mkdirs()
            writeText("public enum StringKey: String {\n}\n")
        }

        val build = project.runner(":check").buildAndFail()

        assertEquals(TaskOutcome.FAILED, build.task(":checkSwiftStringKeys")?.outcome)
    }

    @Test
    fun `should write no file and succeed given no Swift file setting`() {
        val project = fixture(swiftKeysFile = null)

        val build = project.runner(":generateSwiftStringKeys", ":checkSwiftStringKeys", ":check").build()

        assertEquals(TaskOutcome.SKIPPED, build.task(":generateSwiftStringKeys")?.outcome)
        assertEquals(TaskOutcome.SKIPPED, build.task(":checkSwiftStringKeys")?.outcome)
        assertFalse(File(project.rootDir, SWIFT_FILE).exists())
    }

    @Test
    fun `should write the file given the task property set and no extension setting`() {
        val project = fixture(swiftKeysFile = null)
        File(project.rootDir, "build.gradle.kts").appendText(
            "\ntasks.named<io.github.thomaskioko.gradle.tasks.GenerateSwiftStringKeysTask>(\"generateSwiftStringKeys\") {\n" +
                "    swiftKeysFile.set(layout.projectDirectory.file(\"$SWIFT_FILE\"))\n}\n",
        )

        val build = project.runner(":generateSwiftStringKeys").build()

        assertEquals(TaskOutcome.SUCCESS, build.task(":generateSwiftStringKeys")?.outcome)
        assertEquals(EXPECTED, File(project.rootDir, SWIFT_FILE).readText())
    }

    @Test
    fun `should fail the check given a Swift file set after a run with no setting`() {
        val project = fixture(swiftKeysFile = null)
        project.runner(":checkSwiftStringKeys").build()
        setSwiftKeysFile(project)

        val build = project.runner(":checkSwiftStringKeys").buildAndFail()

        assertEquals(TaskOutcome.FAILED, build.task(":checkSwiftStringKeys")?.outcome)
        assertTrue(build.output.contains("generateSwiftStringKeys"))
    }

    @Test
    fun `should run the Moko generation before both tasks given a Swift file setting`() {
        val project = fixture(name = MOKO_FIXTURE)

        val build = project.runner(":generateSwiftStringKeys", ":checkSwiftStringKeys").build()

        val order = build.tasks.map { it.path }
        assertTrue(order.indexOf(":generateMRcommonMain") in 0 until order.indexOf(":generateSwiftStringKeys"))
        assertTrue(order.indexOf(":generateSwiftStringKeys") < order.indexOf(":checkSwiftStringKeys"))
        assertEquals(TaskOutcome.SUCCESS, build.task(":generateMRcommonMain")?.outcome)
    }

    @Test
    fun `should run the Moko generation before the check given a Swift file setting`() {
        val project = fixture(name = MOKO_FIXTURE)
        project.runner(":generateSwiftStringKeys").build()

        val build = project.runner(":checkSwiftStringKeys").build()

        assertEquals(TaskOutcome.SUCCESS, build.task(":generateMRcommonMain")?.outcome)
        assertEquals(TaskOutcome.SUCCESS, build.task(":checkSwiftStringKeys")?.outcome)
    }

    @Test
    fun `should run the Moko generation before the generate task given the task property set and no extension setting`() {
        val project = fixture(swiftKeysFile = null, name = MOKO_FIXTURE)
        setTaskSwiftKeysFile(project, "GenerateSwiftStringKeysTask", "generateSwiftStringKeys")

        val build = project.runner(":generateSwiftStringKeys").build()

        val order = build.tasks.map { it.path }
        assertTrue(order.indexOf(":generateMRcommonMain") in 0 until order.indexOf(":generateSwiftStringKeys"))
        assertEquals(TaskOutcome.SUCCESS, build.task(":generateSwiftStringKeys")?.outcome)
    }

    @Test
    fun `should run the Moko generation before the check given the task property set and no extension setting`() {
        val project = fixture(swiftKeysFile = null, name = MOKO_FIXTURE)
        File(project.rootDir, SWIFT_FILE).apply {
            parentFile.mkdirs()
            writeText(EXPECTED)
        }
        setTaskSwiftKeysFile(project, "CheckSwiftStringKeysTask", "checkSwiftStringKeys")

        val build = project.runner(":checkSwiftStringKeys").build()

        val order = build.tasks.map { it.path }
        assertTrue(order.indexOf(":generateMRcommonMain") in 0 until order.indexOf(":checkSwiftStringKeys"))
        assertEquals(TaskOutcome.SUCCESS, build.task(":checkSwiftStringKeys")?.outcome)
    }

    @Test
    fun `should leave the Moko generation out of the check given no Swift file setting`() {
        val project = fixture(swiftKeysFile = null, name = MOKO_FIXTURE)

        val build = project.runner(":check", "--dry-run").build()

        assertFalse(build.output.contains("generateMRcommonMain"))
    }

    @Test
    fun `should reuse the configuration cache given the generate and check tasks`() {
        val project = fixture()

        val first = project.runner(":generateSwiftStringKeys", ":checkSwiftStringKeys", "--configuration-cache").build()
        val second = project.runner(":generateSwiftStringKeys", ":checkSwiftStringKeys", "--configuration-cache").build()

        assertEquals(TaskOutcome.SUCCESS, first.task(":checkSwiftStringKeys")?.outcome)
        assertTrue(second.output.contains("Reusing configuration cache."))
    }

    private fun setTaskSwiftKeysFile(project: FixtureProject, taskType: String, taskName: String) {
        File(project.rootDir, "build.gradle.kts").appendText(
            "\ntasks.named<io.github.thomaskioko.gradle.tasks.$taskType>(\"$taskName\") {\n" +
                "    swiftKeysFile.set(layout.projectDirectory.file(\"$SWIFT_FILE\"))\n}\n",
        )
    }

    private fun setSwiftKeysFile(project: FixtureProject) {
        File(project.rootDir, "build.gradle.kts").appendText(
            "\nresourceGenerator {\n" +
                "    swiftKeysFile.set(layout.projectDirectory.file(\"$SWIFT_FILE\"))\n}\n",
        )
    }

    private fun fixture(swiftKeysFile: String? = SWIFT_FILE, name: String = "swift-string-keys"): FixtureProject {
        val project = Fixtures.extract(name, tempFolder.newFolder("project"))
        val mrDir = File(project.rootDir, "build/generated/moko-resources/commonMain/src/com/thomaskioko/tvmaniac/i18n")
        mrDir.mkdirs()
        File(mrDir, "CommonMainStrings0.commonMain.kt").writeText(
            """
            package com.thomaskioko.tvmaniac.i18n

            import dev.icerock.moko.resources.StringResource

            public expect val MR.strings.account_limit_banner_message: StringResource

            public expect val MR.strings.default: StringResource
            """.trimIndent(),
        )
        File(mrDir, "CommonMainPlurals0.commonMain.kt").writeText(
            """
            package com.thomaskioko.tvmaniac.i18n

            import dev.icerock.moko.resources.PluralsResource

            public expect val MR.plurals.aired_count: PluralsResource
            """.trimIndent(),
        )
        if (swiftKeysFile != null) {
            setSwiftKeysFile(project)
        }
        return project
    }

    private companion object {
        const val SWIFT_FILE = "ios/StringKeys.swift"
        const val MOKO_FIXTURE = "swift-string-keys-moko"

        val EXPECTED = """
            // Generated by the generateSwiftStringKeys task of the resource generator plugin. Run it again after changing strings.xml or plurals.xml.

            public enum StringKey: String {
                case account_limit_banner_message
                case `default`
            }

            public enum PluralKey: String {
                case aired_count
            }

        """.trimIndent()
    }
}
