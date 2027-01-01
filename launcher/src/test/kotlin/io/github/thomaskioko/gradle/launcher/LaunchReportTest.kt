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
import com.github.ajalt.clikt.core.UsageError
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Duration

private const val APPLIED_FIRST = "W LaunchArguments: Launch arguments: applied flag overrides first_flag"

internal class LaunchReportTest {
    private val launch = Launch()

    private fun start(vararg arguments: String) {
        launch.run("--device", "emulator-5554", *arguments)
    }

    private fun failure(vararg arguments: String): String =
        assertThrows(CliktError::class.java) { start(*arguments) }.message.orEmpty()

    @Test
    fun `should wait until the lines arrive given an app that is slow to log`() {
        launch.host.logs = listOf("", "", APPLIED_FIRST)

        start("--flag", "first_flag=true")

        assertEquals(listOf(Duration.ofMillis(500), Duration.ofMillis(500)), launch.host.pauses)
        assertTrue("Launch arguments: applied flag overrides first_flag\n" in launch.output)
    }

    @Test
    fun `should name what is missing and print what arrived given the timeout ends`() {
        launch.host.logs = listOf(APPLIED_FIRST)

        val error = failure("--flag", "first_flag=true", "--flag", "first=true", "--scenario", "search", "--timeout", "5")

        assertEquals("Timed out after 5 seconds. No log line for flag first, scenario search.", error)
        assertEquals(Duration.ofSeconds(5), launch.host.pauses.fold(Duration.ZERO, Duration::plus))
        assertTrue("Launch arguments: applied flag overrides first_flag\n" in launch.output)
    }

    @Test
    fun `should fail without waiting given a flag that the app ignored`() {
        launch.host.logs = listOf("Launch arguments: ignored flag no_such_flag\n$APPLIED_FIRST")

        val error = failure("--flag", "first_flag=true", "--flag", "no_such_flag=true")

        assertEquals("The app ignored flag no_such_flag.", error)
        assertEquals(emptyList<Duration>(), launch.host.pauses)
        assertTrue("Launch arguments: ignored flag no_such_flag\n" in launch.output)
    }

    @Test
    fun `should fail given a scenario that the app ignored`() {
        launch.host.logs = listOf(
            "Launch arguments: scenario authenticatedTrakt\nLaunch arguments: ignored scenario authenticatedTrakt",
        )

        val error = failure("--scenario", "authenticatedTrakt")

        assertEquals("The app ignored scenario authenticatedTrakt.", error)
    }

    @Test
    fun `should count every flag as ignored given overrides that the app could not read`() {
        launch.host.logs = listOf("Launch arguments: ignored TVMANIAC_FLAG_OVERRIDES, not a JSON object")

        val error = failure("--flag", "first_flag=true", "--flag", "second_flag=false")

        assertEquals("The app ignored flag first_flag, flag second_flag.", error)
    }

    @Test
    fun `should reject the timeout given less than 1 second`() {
        assertThrows(UsageError::class.java) { start("--timeout", "0") }
    }
}
