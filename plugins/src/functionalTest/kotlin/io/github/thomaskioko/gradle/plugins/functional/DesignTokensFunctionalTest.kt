/*
 * Copyright 2027 Thomas Kioko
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

class DesignTokensFunctionalTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `should write the exact Kotlin Swift and XML files given a module with only the plugin line`() {
        val project = fixture()

        val build = project.runner(GENERATE).build()

        assertEquals(TaskOutcome.SUCCESS, build.task(GENERATE)?.outcome)
        assertEquals(
            mapOf(
                "$KOTLIN_DIR/ColorTokens.kt" to KOTLIN_COLORS,
                "$KOTLIN_DIR/Themes.kt" to KOTLIN_THEMES,
                "$RES_DIR/values/design_tokens.xml" to xml("#FF0049C7"),
                "$RES_DIR/values-night/design_tokens.xml" to xml("#FFB4C5FF"),
                "$SWIFT_DIR/ColorTokens.generated.swift" to SWIFT_COLORS,
                "$SWIFT_DIR/Themes.generated.swift" to SWIFT_THEMES,
            ),
            generated(project),
        )
    }

    @Test
    fun `should change the Kotlin and Swift files given one color changed`() {
        val project = fixture()
        project.runner(GENERATE).build()
        project.replaceInTokens("#0049C7", "#102030")

        project.runner(GENERATE).build()

        val files = generated(project)
        assertEquals(KOTLIN_THEMES.replace("0xFF0049C7", "0xFF102030"), files["$KOTLIN_DIR/Themes.kt"])
        assertEquals(SWIFT_THEMES.replace("0xFF00_49C7", "0xFF10_2030"), files["$SWIFT_DIR/Themes.generated.swift"])
    }

    @Test
    fun `should be up to date given a second run with no change`() {
        val project = fixture()
        project.runner(GENERATE).build()

        val build = project.runner(GENERATE).build()

        assertEquals(TaskOutcome.UP_TO_DATE, build.task(GENERATE)?.outcome)
        assertTrue(build.output.contains("Configuration cache entry reused"))
    }

    @Test
    fun `should replace each hand edit given the next run`() {
        val project = fixture()
        project.runner(GENERATE).build()
        val before = generated(project)
        before.keys.forEach { File(project.rootDir, it).appendText("edited\n") }

        project.runner(GENERATE).build()

        assertEquals(before, generated(project))
    }

    @Test
    fun `should write a deleted generated file again given the next run`() {
        val project = fixture()
        project.runner(GENERATE).build()
        val before = generated(project)
        File(project.rootDir, "$SWIFT_DIR/Themes.generated.swift").delete()

        project.runner(GENERATE).build()

        assertEquals(before, generated(project))
    }

    @Test
    fun `should write no Swift file given no Swift folder setting`() {
        val project = fixture()
        val properties = File(project.rootDir, "gradle.properties")
        properties.writeText(properties.readText().replace("scaffold.designTokens.swiftDir=ios/Generated\n", ""))

        project.runner(GENERATE).build()

        assertEquals(
            setOf(
                "$KOTLIN_DIR/ColorTokens.kt",
                "$KOTLIN_DIR/Themes.kt",
                "$RES_DIR/values/design_tokens.xml",
                "$RES_DIR/values-night/design_tokens.xml",
            ),
            generated(project).keys,
        )
        assertTrue(project.rootDir.walk().none { it.extension == "swift" })
    }

    @Test
    fun `should delete only the files it wrote given groups removed from the token file`() {
        val project = fixture()
        project.runner(GENERATE).build()
        val handWritten = mapOf(
            "$KOTLIN_DIR/Handwritten.kt" to "package com.example.fixture.design.tokens\n",
            "$RES_DIR/values/colors.xml" to "<resources />\n",
            "$SWIFT_DIR/Handwritten.swift" to "enum Handwritten {}\n",
        )
        handWritten.forEach { (path, text) -> File(project.rootDir, path).writeText(text) }
        File(project.rootDir, TOKENS).writeText(
            """{ "theme": { "light": { "${'$'}type": "color", "primary": { "${'$'}value": "#0049C7" } } } }""",
        )

        project.runner(GENERATE).build()

        assertEquals(
            handWritten.keys + "$KOTLIN_DIR/Themes.kt" + "$SWIFT_DIR/Themes.generated.swift",
            generated(project).keys,
        )
    }

    @Test
    fun `should pass the format check and compile given one build that also generates the files`() {
        val project = fixture()

        val build = project.runner(
            ":design-tokens:spotlessCheck",
            ":design-tokens:compileDebugKotlin",
            ":design-tokens:packageDebugResources",
            "-Dorg.gradle.java.installations.auto-detect=false",
        ).build()

        assertEquals(TaskOutcome.SUCCESS, build.task(GENERATE)?.outcome)
        assertEquals(TaskOutcome.SUCCESS, build.task(":design-tokens:spotlessKotlinCheck")?.outcome)
        assertEquals(TaskOutcome.SUCCESS, build.task(":design-tokens:compileDebugKotlin")?.outcome)
        assertEquals(TaskOutcome.SUCCESS, build.task(":design-tokens:packageDebugResources")?.outcome)
    }

    @Test
    fun `should pass the checks and the dependency analysis given one build that also generates the files`() {
        val project = fixture()

        val build = project.runner(
            ":design-tokens:check",
            ":design-tokens:projectHealth",
            ":design-tokens:lintVitalAnalyzeRelease",
            "-Dorg.gradle.java.installations.auto-detect=false",
        ).build()

        assertEquals(TaskOutcome.SUCCESS, build.task(GENERATE)?.outcome)
    }

    private fun FixtureProject.replaceInTokens(old: String, new: String) {
        val tokens = File(rootDir, TOKENS)
        tokens.writeText(tokens.readText().replace(old, new))
    }

    private fun fixture(): FixtureProject {
        val project = Fixtures.extract("design-tokens", tempFolder.newFolder("project"))
        val catalog = File(project.rootDir, "gradle/libs.versions.toml")
        catalog.writeText(
            catalog.readText().replace("java-toolchain = \"25\"", "java-toolchain = \"${Runtime.version().feature()}\""),
        )
        return project
    }

    private fun generated(project: FixtureProject): Map<String, String> =
        listOf(KOTLIN_DIR, RES_DIR, SWIFT_DIR)
            .flatMap { File(project.rootDir, it).walk().filter(File::isFile).toList() }
            .associate { it.relativeTo(project.rootDir).invariantSeparatorsPath to it.readText() }

    private fun xml(splash: String): String =
        """
        <?xml version="1.0" encoding="utf-8"?>
        <!-- Generated by generateDesignTokens. Do not edit. -->
        <resources>
            <color name="splash_background">$splash</color>
        </resources>

        """.trimIndent()

    private companion object {
        const val GENERATE = ":design-tokens:generateDesignTokens"
        const val KOTLIN_DIR = "design-tokens/src/main/kotlin/com/example/fixture/design/tokens"
        const val RES_DIR = "design-tokens/src/main/res"
        const val SWIFT_DIR = "ios/Generated"
        const val TOKENS = "design-tokens/tokens.json"

        val KOTLIN_COLORS = """
            // Generated by generateDesignTokens. Do not edit.
            package com.example.fixture.design.tokens

            public object ColorTokens {
                public const val SUCCESS: Long = 0xFF00B300

                public const val DEFAULT: Long = 0x80112233
            }

        """.trimIndent()

        val KOTLIN_THEMES = """
            // Generated by generateDesignTokens. Do not edit.
            package com.example.fixture.design.tokens

            public data class ThemeColors(
                public val primary: Long,
                public val secondary: Long,
                public val buttonBackground: Long,
            )

            public object Themes {
                public val light: ThemeColors =
                    ThemeColors(
                        primary = 0xFF0049C7,
                        secondary = 0xFF3947EA,
                        buttonBackground = 0xFF3947EA,
                    )

                public val dark: ThemeColors =
                    ThemeColors(
                        primary = 0xFFB4C5FF,
                        secondary = 0xFFBEC2FF,
                        buttonBackground = 0xFFB4C5FF,
                    )
            }

        """.trimIndent()

        val SWIFT_COLORS = """
            // Generated by generateDesignTokens. Do not edit.

            enum ColorTokens {
                static let success: UInt32 = 0xFF00_B300
                static let `default`: UInt32 = 0x8011_2233
            }

        """.trimIndent()

        val SWIFT_THEMES = """
            // Generated by generateDesignTokens. Do not edit.

            struct ThemeColors {
                let primary: UInt32
                let secondary: UInt32
                let buttonBackground: UInt32
            }

            enum Themes {
                static let light = ThemeColors(
                    primary: 0xFF00_49C7,
                    secondary: 0xFF39_47EA,
                    buttonBackground: 0xFF39_47EA
                )
                static let dark = ThemeColors(
                    primary: 0xFFB4_C5FF,
                    secondary: 0xFFBE_C2FF,
                    buttonBackground: 0xFFB4_C5FF
                )
            }

        """.trimIndent()
    }
}
