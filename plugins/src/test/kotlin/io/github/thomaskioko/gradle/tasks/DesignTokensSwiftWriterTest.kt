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

import org.junit.Assert.assertEquals
import org.junit.Test

class DesignTokensSwiftWriterTest {

    @Test
    fun `should use backticks only where Swift needs them given keyword color names`() {
        val tokens = DesignTokensReader.read(
            """{ "theme": { "light": { "${'$'}type": "color", "in": { "${'$'}value": "#000000" }, "let": { "${'$'}value": "#000000" } } } }""",
        )

        val themes = DesignTokensSwiftWriter.files(tokens).getValue("Themes.generated.swift")

        assertEquals(
            listOf("    let `in`: UInt32", "    let `let`: UInt32", "        in: 0xFF00_0000,", "        `let`: 0xFF00_0000"),
            themes.lines().filter { it.trim().removePrefix("let ").removePrefix("`").startsWith("in") || it.contains("`let`") },
        )
    }
}
