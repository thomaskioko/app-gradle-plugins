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
package io.github.thomaskioko.gradle.tasks

import org.junit.Assert.assertTrue
import org.junit.Test

class DesignTokensKotlinWriterTest {

    @Test
    fun `should keep each color on one line given a long color name`() {
        val name = "labelWatchlistBackgroundGradientEndForTheHighContrastVariantOfTheScreen"
        val tokens = DesignTokensReader.read(
            """
            {
              "theme": { "light": { "${'$'}type": "color", "$name": { "${'$'}value": "#000000" } } },
              "color": { "${'$'}type": "color", "$name": { "${'$'}value": "#000000" } }
            }
            """.trimIndent(),
        )

        val files = DesignTokensKotlinWriter.files(tokens, "com.example.fixture")

        val constant = "    public const val ${DesignTokensReader.constantName(name)}: Long = 0xFF000000"
        assertTrue(files.getValue("ColorTokens.kt"), constant in files.getValue("ColorTokens.kt").lines())
        assertTrue(files.getValue("Themes.kt"), "            $name = 0xFF000000," in files.getValue("Themes.kt").lines())
        assertTrue(files.getValue("Themes.kt"), "    public val $name: Long," in files.getValue("Themes.kt").lines())
    }
}
