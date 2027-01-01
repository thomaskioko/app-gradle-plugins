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
package io.github.thomaskioko.gradle.plugins.lint.color

import com.pinterest.ktlint.test.KtLintAssertThat.Companion.assertThatRule
import com.pinterest.ktlint.test.LintViolation
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class NoColorLiteralRuleTest {
    private val assertThat = assertThatRule { NoColorLiteralRule() }

    @Test
    fun `should report a hex number given a main source folder`() {
        assertThat(
            // language=kotlin
            """
            package test

            import androidx.compose.ui.graphics.Color

            val background = Color(0xFF_00_49_C7)
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH)
            .hasLintViolationWithoutAutoCorrect(line = 5, col = 18, detail = NoColorLiteralRule.errorMessage("Color(...)"))
    }

    @Test
    fun `should report each form of number given a Compose color call`() {
        assertThat(
            // language=kotlin
            """
            package test

            import androidx.compose.ui.graphics.Color

            val named = Color(red = 0, green = 73, blue = 199)
            val decimal = Color(0.5f, 0.5f, 0.5f)
            val converted = Color(0xFF0049C7.toInt())
            val negative = Color(-1)
            val mixed = Color(red = red, green = green, blue = blue, alpha = 0.5f)
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH)
            .hasLintViolationsWithoutAutoCorrect(
                LintViolation(5, 13, NoColorLiteralRule.errorMessage("Color(...)"), false),
                LintViolation(6, 15, NoColorLiteralRule.errorMessage("Color(...)"), false),
                LintViolation(7, 17, NoColorLiteralRule.errorMessage("Color(...)"), false),
                LintViolation(8, 16, NoColorLiteralRule.errorMessage("Color(...)"), false),
                LintViolation(9, 13, NoColorLiteralRule.errorMessage("Color(...)"), false),
            )
    }

    @Test
    fun `should report each named color given the Compose color`() {
        assertThat(
            // language=kotlin
            """
            package test

            import androidx.compose.ui.graphics.Color

            val color0 = Color.Black
            val color1 = Color.DarkGray
            val color2 = Color.Gray
            val color3 = Color.LightGray
            val color4 = Color.White
            val color5 = Color.Red
            val color6 = Color.Green
            val color7 = Color.Blue
            val color8 = Color.Yellow
            val color9 = Color.Cyan
            val color10 = Color.Magenta
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH)
            .hasLintViolationsWithoutAutoCorrect(
                LintViolation(5, 14, NoColorLiteralRule.errorMessage("Color.Black"), false),
                LintViolation(6, 14, NoColorLiteralRule.errorMessage("Color.DarkGray"), false),
                LintViolation(7, 14, NoColorLiteralRule.errorMessage("Color.Gray"), false),
                LintViolation(8, 14, NoColorLiteralRule.errorMessage("Color.LightGray"), false),
                LintViolation(9, 14, NoColorLiteralRule.errorMessage("Color.White"), false),
                LintViolation(10, 14, NoColorLiteralRule.errorMessage("Color.Red"), false),
                LintViolation(11, 14, NoColorLiteralRule.errorMessage("Color.Green"), false),
                LintViolation(12, 14, NoColorLiteralRule.errorMessage("Color.Blue"), false),
                LintViolation(13, 14, NoColorLiteralRule.errorMessage("Color.Yellow"), false),
                LintViolation(14, 14, NoColorLiteralRule.errorMessage("Color.Cyan"), false),
                LintViolation(15, 15, NoColorLiteralRule.errorMessage("Color.Magenta"), false),
            )
    }

    @Test
    fun `should report nothing given transparent or unspecified or a color from a name`() {
        assertThat(
            // language=kotlin
            """
            package test

            import androidx.compose.ui.graphics.Color

            val transparent = Color.Transparent
            val unspecified = Color.Unspecified
            val themed = Color(colors.primary)
            val picked = Color(value)
            val copied = primary.copy(alpha = 0.5f)
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH).hasNoLintViolations()
    }

    @ParameterizedTest
    @ValueSource(strings = ["test", "androidTest", "commonTest", "androidHostTest", "testFixtures", "debug"])
    fun `should report nothing given a source folder that is not main`(sourceSet: String) {
        assertThat(
            // language=kotlin
            """
            package test

            import androidx.compose.ui.graphics.Color

            val background = Color(0xFF0049C7)
            val content = Color.White
            """.trimIndent(),
        ).asFileWithPath("/repo/android-designsystem/src/$sourceSet/kotlin/test/Colors.kt").hasNoLintViolations()
    }

    @Test
    fun `should report nothing given a snippet without a path`() {
        assertThat(
            // language=kotlin
            """
            package test

            import androidx.compose.ui.graphics.Color

            val background = Color(0xFF0049C7)
            val content = Color.White
            """.trimIndent(),
        ).hasNoLintViolations()
    }

    @ParameterizedTest
    @ValueSource(strings = ["commonMain", "androidMain", "iosMain"])
    fun `should report a color value given a main source folder of a target`(sourceSet: String) {
        assertThat(
            // language=kotlin
            """
            package test

            import androidx.compose.ui.graphics.Color

            val background = Color(0xFF0049C7)
            val content = Color.White
            """.trimIndent(),
        ).asFileWithPath("/repo/core/base/src/$sourceSet/kotlin/test/Colors.kt")
            .hasLintViolationsWithoutAutoCorrect(
                LintViolation(5, 18, NoColorLiteralRule.errorMessage("Color(...)"), false),
                LintViolation(6, 15, NoColorLiteralRule.errorMessage("Color.White"), false),
            )
    }

    @Test
    fun `should report nothing given the Android color`() {
        assertThat(
            // language=kotlin
            """
            package test

            import android.graphics.Color

            val background = Color(0xFF0049C7)
            val content = Color.WHITE
            val dim = Color.Black
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH).hasNoLintViolations()
    }

    @Test
    fun `should report nothing given a short color name without the Compose import`() {
        assertThat(
            // language=kotlin
            """
            package test

            val background = Color(0xFF0049C7)
            val content = Color.White
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH).hasNoLintViolations()
    }

    @Test
    fun `should report nothing given an explicit import of another color beside the Compose star import`() {
        assertThat(
            // language=kotlin
            """
            package test

            import android.graphics.Color
            import androidx.compose.ui.graphics.*

            val background = Color(0xFF0049C7)
            val content = Color.White
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH).hasNoLintViolations()
    }

    @Test
    fun `should report a color value given a star import of Compose graphics`() {
        assertThat(
            // language=kotlin
            """
            package test

            import androidx.compose.ui.graphics.*

            val background = Color(0xFF0049C7)
            val content = Color.White
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH)
            .hasLintViolationsWithoutAutoCorrect(
                LintViolation(5, 18, NoColorLiteralRule.errorMessage("Color(...)"), false),
                LintViolation(6, 15, NoColorLiteralRule.errorMessage("Color.White"), false),
            )
    }

    @Test
    fun `should report a color value given an import alias`() {
        assertThat(
            // language=kotlin
            """
            package test

            import androidx.compose.ui.graphics.Color as ComposeColor

            val background = ComposeColor(0xFF0049C7)
            val content = ComposeColor.White
            val other = Color(0xFF0049C7)
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH)
            .hasLintViolationsWithoutAutoCorrect(
                LintViolation(5, 18, NoColorLiteralRule.errorMessage("ComposeColor(...)"), false),
                LintViolation(6, 15, NoColorLiteralRule.errorMessage("ComposeColor.White"), false),
            )
    }

    @Test
    fun `should report nothing given a color call on another receiver`() {
        assertThat(
            // language=kotlin
            """
            package test

            import androidx.compose.ui.graphics.Color

            val parsed = palette.Color(1)
            val optional = palette?.Color(1)
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH).hasNoLintViolations()
    }

    @Test
    fun `should report nothing given a test file in a package with a src folder`() {
        assertThat(
            // language=kotlin
            """
            package test

            import androidx.compose.ui.graphics.Color

            val content = Color.White
            """.trimIndent(),
        ).asFileWithPath("/repo/module/src/test/kotlin/com/example/src/main/Fixture.kt").hasNoLintViolations()
    }

    @Test
    fun `should report a color value given a main file in a package with a src folder`() {
        assertThat(
            // language=kotlin
            """
            package test

            import androidx.compose.ui.graphics.Color

            val content = Color.White
            """.trimIndent(),
        ).asFileWithPath("/repo/module/src/main/kotlin/com/example/src/util/Palette.kt")
            .hasLintViolationWithoutAutoCorrect(line = 5, col = 15, detail = NoColorLiteralRule.errorMessage("Color.White"))
    }

    @Test
    fun `should report a color value given a checkout folder named src`() {
        assertThat(
            // language=kotlin
            """
            package test

            import androidx.compose.ui.graphics.Color

            val content = Color.White
            """.trimIndent(),
        ).asFileWithPath("/home/src/repo/module/src/main/java/test/Colors.kt")
            .hasLintViolationWithoutAutoCorrect(line = 5, col = 15, detail = NoColorLiteralRule.errorMessage("Color.White"))
    }

    @Test
    fun `should report nothing given a test file in a checkout folder named src`() {
        assertThat(
            // language=kotlin
            """
            package test

            import androidx.compose.ui.graphics.Color

            val content = Color.White
            """.trimIndent(),
        ).asFileWithPath("/home/src/repo/module/src/test/kotlin/test/ColorsTest.kt").hasNoLintViolations()
    }

    @Test
    fun `should report a color value given a number in parentheses`() {
        assertThat(
            // language=kotlin
            """
            package test

            import androidx.compose.ui.graphics.Color

            val background = Color((0xFF0049C7))
            val converted = Color((-1).toLong())
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH)
            .hasLintViolationsWithoutAutoCorrect(
                LintViolation(5, 18, NoColorLiteralRule.errorMessage("Color(...)"), false),
                LintViolation(6, 17, NoColorLiteralRule.errorMessage("Color(...)"), false),
            )
    }

    @Test
    fun `should report nothing given a color picked through a call on a constant`() {
        assertThat(
            // language=kotlin
            """
            package test

            import androidx.compose.ui.graphics.Color

            val flagged = Color(false.let { colors.primary })
            val indexed = Color(1.let { palette[it] })
            val mapped = Color(0xFF.toThemeColor())
            val picked = Color(1 paletteEntry 2)
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH).hasNoLintViolations()
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "/repo/module/src/main/shared/Colors.kt",
            "/repo/module/src/main/Colors.kt",
            "/repo/module/src/commonMain/Colors.kt",
            "/home/src/repo/module/src/main/shared/Colors.kt",
            "/work/src/acme/kotlin/tv-maniac/app/src/main/kotlin/Colors.kt",
            "/work/src/acme/kotlin/src/main/kotlin/Colors.kt",
            "/repo/src/src/main/kotlin/Colors.kt",
            "C:\\repo\\module\\src\\main\\kotlin\\Colors.kt",
        ],
    )
    fun `should report a color value given a path in a main source folder`(path: String) {
        assertThat(
            // language=kotlin
            """
            package test

            import androidx.compose.ui.graphics.Color

            val content = Color.White
            """.trimIndent(),
        ).asFileWithPath(path)
            .hasLintViolationWithoutAutoCorrect(line = 5, col = 15, detail = NoColorLiteralRule.errorMessage("Color.White"))
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "/repo/module/src/test/shared/ColorsTest.kt",
            "/home/src/repo/module/src/test/shared/ColorsTest.kt",
            "/work/src/main/kotlin/tv-maniac/app/src/test/kotlin/ColorsTest.kt",
            "/repo/module/src/Colors.kt",
            "/repo/module/Colors.kt",
        ],
    )
    fun `should report nothing given a path outside the main source folders`(path: String) {
        assertThat(
            // language=kotlin
            """
            package test

            import androidx.compose.ui.graphics.Color

            val content = Color.White
            """.trimIndent(),
        ).asFileWithPath(path).hasNoLintViolations()
    }

    @Test
    fun `should report a color value given a calculation on numbers`() {
        assertThat(
            // language=kotlin
            """
            package test

            import androidx.compose.ui.graphics.Color

            val shares = Color(73 / 255f, 71 / 255f, 199 / 255f)
            val shifted = Color((0xFF shl 24) or 0x0049C7)
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH)
            .hasLintViolationsWithoutAutoCorrect(
                LintViolation(5, 14, NoColorLiteralRule.errorMessage("Color(...)"), false),
                LintViolation(6, 15, NoColorLiteralRule.errorMessage("Color(...)"), false),
            )
    }

    @Test
    fun `should report nothing given a calculation on a name`() {
        assertThat(
            // language=kotlin
            """
            package test

            import androidx.compose.ui.graphics.Color

            val share = Color(red / 255f, green / 255f, blue / 255f)
            val mixed = Color.hsl(hue, saturation, lightness)
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH).hasNoLintViolations()
    }

    @Test
    fun `should report a color value given a number in hsl or hsv`() {
        assertThat(
            // language=kotlin
            """
            package test

            import androidx.compose.ui.graphics.Color

            val light = Color.hsl(210f, 1f, 0.4f)
            val dark = Color.hsv(210f, 1f, 0.4f)
            val companion = Color.Companion.hsl(210f, 1f, 0.4f)
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH)
            .hasLintViolationsWithoutAutoCorrect(
                LintViolation(5, 13, NoColorLiteralRule.errorMessage("Color.hsl(...)"), false),
                LintViolation(6, 12, NoColorLiteralRule.errorMessage("Color.hsv(...)"), false),
                LintViolation(7, 17, NoColorLiteralRule.errorMessage("Color.Companion.hsl(...)"), false),
            )
    }

    @Test
    fun `should report a named color given the companion of the Compose color`() {
        assertThat(
            // language=kotlin
            """
            package test

            import androidx.compose.ui.graphics.Color

            val content = Color.Companion.White
            val wrapped = Color
                .Companion
                .Red
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH)
            .hasLintViolationsWithoutAutoCorrect(
                LintViolation(5, 15, NoColorLiteralRule.errorMessage("Color.Companion.White"), false),
                LintViolation(6, 15, NoColorLiteralRule.errorMessage("Color.Companion.Red"), false),
            )
    }

    @Test
    fun `should report a color value given the full name of the Compose color`() {
        assertThat(
            // language=kotlin
            """
            package test

            val background = androidx.compose.ui.graphics.Color(0xFF0049C7)
            val content = androidx.compose.ui.graphics.Color.White
            val scrim = androidx.compose.ui.graphics.Color.Transparent
            val themed = androidx.compose.ui.graphics.Color(colors.primary)
            val wrapped = androidx.compose.ui
                .graphics
                .Color(0xFF0049C7)
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH)
            .hasLintViolationsWithoutAutoCorrect(
                LintViolation(3, 18, NoColorLiteralRule.errorMessage("androidx.compose.ui.graphics.Color(...)"), false),
                LintViolation(4, 15, NoColorLiteralRule.errorMessage("androidx.compose.ui.graphics.Color.White"), false),
                LintViolation(7, 15, NoColorLiteralRule.errorMessage("androidx.compose.ui.graphics.Color(...)"), false),
            )
    }

    @Test
    fun `should report a named color given an import of its name`() {
        assertThat(
            // language=kotlin
            """
            package test

            import androidx.compose.ui.graphics.Color.Companion.White

            val content = White
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH)
            .hasLintViolationsWithoutAutoCorrect(
                LintViolation(3, 8, NoColorLiteralRule.errorMessage("androidx.compose.ui.graphics.Color.Companion.White"), false),
            )
    }

    @Test
    fun `should report only the named color given a copy with a fixed alpha`() {
        assertThat(
            // language=kotlin
            """
            package test

            import androidx.compose.ui.graphics.Color

            val scrim = Color.White.copy(alpha = 0.8f)
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH)
            .hasLintViolationsWithoutAutoCorrect(
                LintViolation(5, 13, NoColorLiteralRule.errorMessage("Color.White"), false),
            )
    }

    @Test
    fun `should report a color value given a number only in alpha`() {
        assertThat(
            // language=kotlin
            """
            package test

            import androidx.compose.ui.graphics.Color

            val scrim = Color(red, green, blue, alpha = 0.8f)
            """.trimIndent(),
        ).asFileWithPath(MAIN_PATH)
            .hasLintViolationsWithoutAutoCorrect(
                LintViolation(5, 13, NoColorLiteralRule.errorMessage("Color(...)"), false),
            )
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "/repo/module/src/test/resources/sample/src/main/kotlin/Colors.kt",
            "/repo/module/src/commonTest/resources/sample/src/commonMain/kotlin/Colors.kt",
            "/repo/module/src/androidTestDebug/resources/sample/src/main/kotlin/Colors.kt",
            "/repo/module/src/testFixtures/resources/sample/src/main/kotlin/Colors.kt",
            "/repo/module/src/functionalTest/resources/fixtures/app/src/main/java/Colors.kt",
        ],
    )
    fun `should report nothing given a sample project in test resources`(path: String) {
        assertThat(
            // language=kotlin
            """
            package test

            import androidx.compose.ui.graphics.Color

            val content = Color.White
            """.trimIndent(),
        ).asFileWithPath(path).hasNoLintViolations()
    }

    private companion object {
        const val MAIN_PATH = "/repo/android-designsystem/src/main/kotlin/test/Colors.kt"
    }
}
