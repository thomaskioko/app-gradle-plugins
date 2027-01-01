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

import com.github.ajalt.clikt.core.CliktError
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Duration

internal class ProcessHostTest {
    private val host = ProcessHost()

    @Test
    fun `should return the exit code and both outputs given a command that fails`() {
        val result = host.run(listOf("sh", "-c", "echo out; echo \$NAME >&2; exit 3"), mapOf("NAME" to "value"))

        assertEquals(CommandResult(exitCode = 3, output = "out\n", error = "value\n"), result)
    }

    @Test
    fun `should return all output given more than a pipe holds and bytes that are not text`() {
        val result = host.run(listOf("sh", "-c", "head -c 1000000 /dev/zero; head -c 1000000 /dev/zero >&2; printf '\\377'"))

        assertEquals(1_000_001, result.output.length)
        assertEquals(1_000_000, result.error.length)
    }

    @Test
    fun `should fail with the command and its error output given a command that runs too long`() {
        val error = assertThrows(CommandTimeout::class.java) {
            host.run(listOf("sh", "-c", "echo partial >&2; exec sleep 30"), timeLimit = Duration.ofSeconds(2))
        }

        assertEquals("Command did not finish in 2 seconds: sh -c echo partial >&2; exec sleep 30\npartial", error.message)
    }

    @Test
    fun `should pass on only its own launch variables given a parent shell that exports them`() {
        val inherited = mapOf(
            "SIMCTL_CHILD_TVMANIAC_FLAG_OVERRIDES" to "inherited",
            "SIMCTL_CHILD_TVMANIAC_STUB_SCENARIO" to "inherited",
            "SIMCTL_CHILD_TVMANIAC_FIXTURE_DIR" to "inherited",
            "SIMCTL_CHILD_TVMANIAC_CLEAR_STATE" to "1",
            "KEPT" to "yes",
        )

        val result = ProcessHost(inherited).run(listOf("env"), mapOf("SIMCTL_CHILD_TVMANIAC_STUB_SCENARIO" to "search"))

        assertEquals(
            listOf("KEPT=yes", "SIMCTL_CHILD_TVMANIAC_STUB_SCENARIO=search"),
            result.output.lines().filter { it.isNotEmpty() }.sorted(),
        )
    }

    @Test
    fun `should name the program given a program that does not exist`() {
        val error = assertThrows(CliktError::class.java) { host.run(listOf("no-such-program", "--flag")) }

        assertTrue(error.message.orEmpty().startsWith("Could not run no-such-program --flag"))
    }
}
