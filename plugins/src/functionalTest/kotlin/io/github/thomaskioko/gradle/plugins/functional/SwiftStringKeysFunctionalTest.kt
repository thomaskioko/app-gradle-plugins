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
    fun `should write the exact file given the generate task ran`() {
        val project = fixture()

        val build = project.runner(":generateSwiftStringKeys").build()

        assertEquals(TaskOutcome.SUCCESS, build.task(":generateSwiftStringKeys")?.outcome)
        assertEquals(EXPECTED, File(project.rootDir, SWIFT_FILE).readText())
    }

    @Test
    fun `should write no file and skip the task given no Swift file setting`() {
        val project = fixture(swiftKeysFile = null)

        val build = project.runner(":generateSwiftStringKeys").build()

        assertEquals(TaskOutcome.SKIPPED, build.task(":generateSwiftStringKeys")?.outcome)
        assertFalse(File(project.rootDir, SWIFT_FILE).exists())
    }

    @Test
    fun `should write the file given the task property set and no extension setting`() {
        val project = fixture(swiftKeysFile = null)
        setTaskSwiftKeysFile(project)

        val build = project.runner(":generateSwiftStringKeys").build()

        assertEquals(TaskOutcome.SUCCESS, build.task(":generateSwiftStringKeys")?.outcome)
        assertEquals(EXPECTED, File(project.rootDir, SWIFT_FILE).readText())
    }

    @Test
    fun `should write the exact file given only the Moko generation ran`() {
        val project = fixture(name = MOKO_FIXTURE)

        val build = project.runner(":generateMRcommonMain").build()

        val order = build.tasks.map { it.path }
        assertTrue(order.indexOf(":generateMRcommonMain") < order.indexOf(":generateSwiftStringKeys"))
        assertEquals(TaskOutcome.SUCCESS, build.task(":generateSwiftStringKeys")?.outcome)
        assertEquals(EXPECTED, File(project.rootDir, SWIFT_FILE).readText())
    }

    @Test
    fun `should leave the Swift task up to date given a second Moko generation with nothing changed`() {
        val project = fixture(name = MOKO_FIXTURE)
        project.runner(":generateMRcommonMain").build()

        val build = project.runner(":generateMRcommonMain").build()

        assertEquals(TaskOutcome.UP_TO_DATE, build.task(":generateSwiftStringKeys")?.outcome)
    }

    @Test
    fun `should write the file again given a Swift file edited by hand and the Moko generation`() {
        val project = fixture(name = MOKO_FIXTURE)
        project.runner(":generateMRcommonMain").build()
        File(project.rootDir, SWIFT_FILE).appendText("\n")

        val build = project.runner(":generateMRcommonMain").build()

        assertEquals(TaskOutcome.SUCCESS, build.task(":generateSwiftStringKeys")?.outcome)
        assertEquals(EXPECTED, File(project.rootDir, SWIFT_FILE).readText())
    }

    @Test
    fun `should write the file again given a key added after a Moko generation`() {
        val project = fixture(name = MOKO_FIXTURE)
        project.runner(":generateMRcommonMain").build()
        File(project.rootDir, "$MR_DIR/CommonMainStrings0.commonMain.kt").appendText(
            "\n\npublic expect val MR.strings.`2fa_enabled`: StringResource\n",
        )

        val build = project.runner(":generateMRcommonMain").build()

        assertEquals(TaskOutcome.SUCCESS, build.task(":generateSwiftStringKeys")?.outcome)
        assertTrue(File(project.rootDir, SWIFT_FILE).readText().contains("    case `2fa_enabled`\n"))
    }

    @Test
    fun `should write no file and not run the Swift task given only the Moko generation and no setting`() {
        val project = fixture(swiftKeysFile = null, name = MOKO_FIXTURE)

        val build = project.runner(":generateMRcommonMain").build()

        assertEquals(TaskOutcome.SUCCESS, build.task(":generateMRcommonMain")?.outcome)
        assertFalse(build.tasks.any { it.path == ":generateSwiftStringKeys" })
        assertFalse(File(project.rootDir, SWIFT_FILE).exists())
    }

    @Test
    fun `should leave the Swift task out of the plan given only the Moko generation and no setting`() {
        val project = fixture(swiftKeysFile = null, name = MOKO_FIXTURE)

        val build = project.runner(":generateMRcommonMain", "--dry-run").build()

        assertFalse(build.output.contains("generateSwiftStringKeys"))
    }

    @Test
    fun `should run the Moko generation before the Swift task given a Swift file setting`() {
        val project = fixture(name = MOKO_FIXTURE)

        val build = project.runner(":generateSwiftStringKeys").build()

        val order = build.tasks.map { it.path }
        assertTrue(order.indexOf(":generateMRcommonMain") in 0 until order.indexOf(":generateSwiftStringKeys"))
        assertEquals(TaskOutcome.SUCCESS, build.task(":generateMRcommonMain")?.outcome)
    }

    @Test
    fun `should write the file given only the Moko generation and the task property set with no extension setting`() {
        val project = fixture(swiftKeysFile = null, name = MOKO_FIXTURE)
        setTaskSwiftKeysFile(project)

        val build = project.runner(":generateMRcommonMain").build()

        val order = build.tasks.map { it.path }
        assertTrue(order.indexOf(":generateMRcommonMain") < order.indexOf(":generateSwiftStringKeys"))
        assertEquals(TaskOutcome.SUCCESS, build.task(":generateSwiftStringKeys")?.outcome)
        assertEquals(EXPECTED, File(project.rootDir, SWIFT_FILE).readText())
    }

    @Test
    fun `should reuse the configuration cache given the Moko generation and a Swift file setting`() {
        val project = fixture(name = MOKO_FIXTURE)

        val first = project.runner(":generateMRcommonMain", "--configuration-cache").build()
        File(project.rootDir, SWIFT_FILE).appendText("\n")
        val second = project.runner(":generateMRcommonMain", "--configuration-cache").build()

        assertEquals(TaskOutcome.SUCCESS, first.task(":generateSwiftStringKeys")?.outcome)
        assertTrue(second.output.contains("Reusing configuration cache."))
        assertEquals(TaskOutcome.SUCCESS, second.task(":generateSwiftStringKeys")?.outcome)
        assertEquals(EXPECTED, File(project.rootDir, SWIFT_FILE).readText())
    }

    @Test
    fun `should write the exact file given the Moko plugin registers its task after the generator plugin and a Swift file setting`() {
        val project = fixture(name = LATE_MOKO_FIXTURE)

        val build = project.runner(":generateMRcommonMain").build()

        val order = build.tasks.map { it.path }
        assertTrue(order.indexOf(":generateMRcommonMain") < order.indexOf(":generateSwiftStringKeys"))
        assertEquals(TaskOutcome.SUCCESS, build.task(":generateSwiftStringKeys")?.outcome)
        assertEquals(EXPECTED, File(project.rootDir, SWIFT_FILE).readText())
    }

    @Test
    fun `should configure and write no file given the Moko plugin registers its task after the generator plugin and no setting`() {
        val project = fixture(swiftKeysFile = null, name = LATE_MOKO_FIXTURE)

        val build = project.runner(":generateMRcommonMain").build()

        assertEquals(TaskOutcome.SUCCESS, build.task(":generateMRcommonMain")?.outcome)
        assertFalse(build.tasks.any { it.path == ":generateSwiftStringKeys" })
        assertFalse(File(project.rootDir, SWIFT_FILE).exists())
    }

    @Test
    fun `should run the Moko generation before the Swift task given the Moko plugin registers its task after the generator plugin`() {
        val project = fixture(name = LATE_MOKO_FIXTURE)

        val build = project.runner(":generateSwiftStringKeys").build()

        val order = build.tasks.map { it.path }
        assertTrue(order.indexOf(":generateMRcommonMain") in 0 until order.indexOf(":generateSwiftStringKeys"))
    }

    @Test
    fun `should run the Moko generation before the string sources given the Moko plugin registers its task after the generator plugin`() {
        val project = fixture(swiftKeysFile = null, name = LATE_MOKO_FIXTURE)

        val build = project.runner(":generateMokoStrings").build()

        val order = build.tasks.map { it.path }
        assertTrue(order.indexOf(":generateMRcommonMain") in 0 until order.indexOf(":generateMokoStrings"))
    }

    @Test
    fun `should fail naming the missing task given Moko applied with no Moko generation task`() {
        val project = fixture(swiftKeysFile = null, name = NO_GENERATION_FIXTURE)

        val build = project.runner(":generateMokoStrings").buildAndFail()

        assertTrue(build.output, build.output.contains("generateMRcommonMain"))
    }

    @Test
    fun `should fail naming the missing task given Moko applied with no Moko generation task and a Swift file setting`() {
        val project = fixture(name = NO_GENERATION_FIXTURE)

        val build = project.runner(":generateSwiftStringKeys").buildAndFail()

        assertTrue(build.output, build.output.contains("generateMRcommonMain"))
    }

    private fun setTaskSwiftKeysFile(project: FixtureProject) {
        File(project.rootDir, "build.gradle.kts").appendText(
            "\ntasks.named<io.github.thomaskioko.gradle.tasks.GenerateSwiftStringKeysTask>(\"generateSwiftStringKeys\") {\n" +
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
        val mrDir = File(project.rootDir, MR_DIR)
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
        const val LATE_MOKO_FIXTURE = "swift-string-keys-moko-late"
        const val NO_GENERATION_FIXTURE = "swift-string-keys-moko-none"
        const val MR_DIR = "build/generated/moko-resources/commonMain/src/com/thomaskioko/tvmaniac/i18n"

        val EXPECTED = """
            // Generated by the generateSwiftStringKeys task of the resource generator plugin. Each build that generates the Moko strings writes it again; commit the changes.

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
