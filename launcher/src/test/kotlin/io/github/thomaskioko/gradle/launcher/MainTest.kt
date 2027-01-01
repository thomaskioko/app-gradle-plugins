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
package io.github.thomaskioko.gradle.launcher

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.file.Path

internal class MainTest {
    private fun launcher(vararg arguments: String): CommandResult {
        val java = Path.of(System.getProperty("java.home"), "bin", "java").toString()
        val classPath = System.getProperty("java.class.path")
        val main = "io.github.thomaskioko.gradle.launcher.MainKt"
        return ProcessHost().run(listOf(java, "-cp", classPath, main) + arguments)
    }

    @Test
    fun `should exit with 1 and say why given a device that it refuses`() {
        val result = launcher("--device", "R5CT20ABCDE")

        assertEquals(1, result.exitCode)
        assertTrue("--allow-physical" in result.error)
    }

    @Test
    fun `should exit with 1 given a wrong option`() {
        val result = launcher("--device", "R5CT20ABCDE", "--timeout", "0")

        assertEquals(1, result.exitCode)
        assertTrue("--timeout" in result.error, result.error)
    }

    @Test
    fun `should exit with 0 and list the options given help`() {
        val result = launcher("--help")

        assertEquals(0, result.exitCode)
        val options = listOf(
            "--device",
            "--flag",
            "--scenario",
            "--clear",
            "--timeout",
            "--allow-physical",
            "--fixture-dir",
        )
        options.forEach { assertTrue("  $it" in result.output, it) }
    }
}
