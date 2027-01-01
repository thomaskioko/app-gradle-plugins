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
private val POLL = Duration.ofMillis(500)
private val COMMAND_LIMIT = Duration.ofSeconds(60)
private val LAST_READ_LIMIT = Duration.ofSeconds(5)

internal class LaunchReportTest {
    private val launch = Launch()

    private fun start(vararg arguments: String) {
        launch.run("--device", "emulator-5554", *arguments)
    }

    private fun failure(vararg arguments: String): String =
        assertThrows(CliktError::class.java) { start(*arguments) }.message.orEmpty()

    private fun logReadLimits(): List<Duration> =
        launch.host.commands.zip(launch.host.timeLimits).filter { "logcat" in it.first }.map { it.second }

    @Test
    fun `should wait until the lines arrive given an app that is slow to log`() {
        launch.host.setLogs("", "", APPLIED_FIRST)

        start("--flag", "first_flag=true")

        assertEquals(listOf(POLL, POLL), launch.host.pauses)
        assertTrue("Launch arguments: applied flag overrides first_flag\n" in launch.output)
    }

    @Test
    fun `should name what is missing and print what arrived given the timeout ends`() {
        launch.host.setLogs(APPLIED_FIRST)

        val error = failure("--flag", "first_flag=true", "--flag", "first=true", "--scenario", "search", "--timeout", "5")

        assertEquals("Timed out after 5 seconds. No log line for flag first, scenario search.", error)
        assertEquals(Duration.ofSeconds(5), launch.host.pauses.fold(Duration.ZERO, Duration::plus))
        assertTrue("Launch arguments: applied flag overrides first_flag\n" in launch.output)
    }

    @Test
    fun `should use a line that is logged late in the last second given a short timeout`() {
        launch.host.setLogs("", "", APPLIED_FIRST)

        start("--flag", "first_flag=true", "--timeout", "1")

        assertEquals(listOf(POLL, Duration.ofMillis(250)), launch.host.pauses)
    }

    @Test
    fun `should use a line that is logged 5 ms before the timeout given a pause that ends at the timeout`() {
        launch.host.setLogAfterFirstRead(Duration.ofMillis(995), APPLIED_FIRST)

        start("--flag", "first_flag=true", "--timeout", "1")

        assertEquals(Duration.ofSeconds(1), launch.host.pauses.fold(Duration.ZERO, Duration::plus))
        assertTrue("Launch arguments: applied flag overrides first_flag\n" in launch.output)
    }

    @Test
    fun `should end with the timeout message given a deadline that passes while the log is checked`() {
        launch.host.setLogs(APPLIED_FIRST)
        launch.host.setTimePerClockRead(Duration.ofMillis(300))

        val error = failure("--flag", "first_flag=true", "--scenario", "search", "--timeout", "1")

        assertEquals("Timed out after 1 seconds. No log line for scenario search.", error)
        assertTrue(launch.host.pauses.none { it.isNegative })
        assertTrue("Launch arguments: applied flag overrides first_flag\n" in launch.output)
    }

    @Test
    fun `should not use a line that arrives after the timeout given a slow log read`() {
        launch.host.setLogs(APPLIED_FIRST)
        launch.host.setLogReadDuration(Duration.ofSeconds(10))

        val error = failure("--flag", "first_flag=true", "--timeout", "5")

        assertEquals("Timed out after 5 seconds. No log line for flag first_flag.", error)
        assertEquals(listOf(Duration.ofSeconds(5)), logReadLimits())
        assertTrue("applied" !in launch.output)
    }

    @Test
    fun `should limit each log read and pause to the time left and the last read to 5 seconds given a short timeout`() {
        launch.host.setLogReadDuration(Duration.ofMillis(320))

        failure("--flag", "first_flag=true", "--timeout", "1")

        assertEquals(listOf(Duration.ofMillis(1000), Duration.ofMillis(340), LAST_READ_LIMIT), logReadLimits())
        assertEquals(listOf(Duration.ofMillis(340), Duration.ofMillis(20)), launch.host.pauses)
    }

    @Test
    fun `should name what is missing given a log read that is stopped at the timeout`() {
        launch.host.setLogReadDuration(Duration.ofSeconds(5))
        launch.host.setLogReadTimingOut()

        val error = failure("--flag", "first_flag=true", "--timeout", "5")

        assertEquals("Timed out after 5 seconds. No log line for flag first_flag.", error)
    }

    @Test
    fun `should report the command given a log read that hangs with time left`() {
        launch.host.setLogReadDuration(COMMAND_LIMIT)
        launch.host.setLogReadTimingOut()

        val error = failure("--flag", "first_flag=true", "--timeout", "90")

        assertEquals("Command did not finish: adb", error)
    }

    @Test
    fun `should keep the limit of a command given a timeout that is shorter`() {
        launch.host.setLogs(APPLIED_FIRST)

        start("--flag", "first_flag=true", "--timeout", "90")
        start("--flag", "first_flag=true", "--timeout", "1")

        val limits = launch.host.commands.zip(launch.host.timeLimits).filterNot { "logcat" in it.first }
        assertTrue(limits.all { it.second == COMMAND_LIMIT })
        assertEquals(listOf(COMMAND_LIMIT, Duration.ofSeconds(1)), logReadLimits())
    }

    @Test
    fun `should fail without waiting given a flag that the app ignored`() {
        launch.host.setLogs("Launch arguments: ignored flag no_such_flag\n$APPLIED_FIRST")

        val error = failure("--flag", "first_flag=true", "--flag", "no_such_flag=true")

        assertEquals("The app ignored flag no_such_flag.", error)
        assertEquals(emptyList<Duration>(), launch.host.pauses)
        assertTrue("Launch arguments: ignored flag no_such_flag\n" in launch.output)
    }

    @Test
    fun `should fail given a scenario that the app ignored`() {
        launch.host.setLogs("Launch arguments: ignored scenario authenticatedTrakt")

        val error = failure("--scenario", "authenticatedTrakt")

        assertEquals("The app ignored scenario authenticatedTrakt.", error)
        assertEquals(
            listOf("--es", "TVMANIAC_STUB_SCENARIO", "'authenticatedTrakt'"),
            launch.host.commands.single { "start" in it }.takeLast(3),
        )
        assertEquals(emptyList<Duration>(), launch.host.pauses)
    }

    @Test
    fun `should name both given one ignored argument and one missing argument`() {
        launch.host.setLogs("Launch arguments: ignored flag no_such_flag")

        val error = failure("--flag", "no_such_flag=true", "--scenario", "search", "--timeout", "1")

        assertEquals(
            "Timed out after 1 seconds. No log line for scenario search.\nThe app ignored flag no_such_flag.",
            error,
        )
    }

    @Test
    fun `should count every flag as ignored given overrides that the app could not read`() {
        launch.host.setLogs("Launch arguments: ignored TVMANIAC_FLAG_OVERRIDES, not a JSON object")

        val error = failure("--flag", "first_flag=true", "--flag", "second_flag=false")

        assertEquals("The app ignored flag first_flag, flag second_flag.", error)
    }

    @Test
    fun `should reject the timeout given less than 1 second`() {
        assertThrows(UsageError::class.java) { start("--timeout", "0") }
    }
}
