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
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.time.Duration

private const val EMULATOR = "emulator-5554"
private const val RELEASE_APP_ID = "com.thomaskioko.tvmaniac"
private const val ACTIVITY = "$DEBUG_APP_ID/com.thomaskioko.tvmaniac.app.MainActivity"

private fun shell(vararg arguments: String): List<String> = listOf("adb", "-s", EMULATOR, "shell", *arguments)

private fun logcatSince(time: String): List<String> = listOf("adb", "-s", EMULATOR, "logcat", "-d", "-T", time)

internal class AndroidLaunchTest {
    private val launch = Launch()

    private fun start(vararg arguments: String) {
        launch.run("--device", EMULATOR, *arguments)
    }

    private fun failure(vararg arguments: String): String =
        assertThrows(CliktError::class.java) { start(*arguments) }.message.orEmpty()

    private fun amStart(): List<String> = launch.host.commands.single { "start" in it }

    @Test
    fun `should cold start the activity with quoted extras given flags and a scenario`() {
        launch.host.setDeviceTimes("1798804800.123456789\n")
        launch.host.setLogs(
            """
            01-01 12:00:00.100  10  10 W LaunchArguments: Launch arguments: applied flag overrides first_flag, second_flag
            01-01 12:00:01.200  20  20 W LaunchArguments: Launch arguments: scenario search
            """.trimIndent(),
        )

        start("--flag", "first_flag=true", "--flag", "second_flag=false", "--scenario", "search")

        assertEquals(
            listOf(
                shell("pm", "list", "packages", DEBUG_APP_ID),
                shell("date", "+%s.%N"),
                shell("am", "force-stop", DEBUG_APP_ID),
                shell("date", "+%s.%N"),
                shell(
                    "am", "start", "-W", "-n", ACTIVITY,
                    "--es", "TVMANIAC_FLAG_OVERRIDES", """'{"first_flag":true,"second_flag":false}'""",
                    "--es", "TVMANIAC_STUB_SCENARIO", "'search'",
                ),
                logcatSince("1798804800.123"),
            ),
            launch.host.commands,
        )
        assertTrue("Launch arguments: applied flag overrides first_flag, second_flag\n" in launch.output)
        assertTrue("Launch arguments: scenario search\n" in launch.output)
    }

    @Test
    fun `should start without waiting given no argument that gets a log line`() {
        start()

        assertEquals(shell("am", "start", "-W", "-n", ACTIVITY), launch.host.commands.last())
        assertTrue(launch.host.commands.none { "logcat" in it })
    }

    @Test
    fun `should send none and wait for its line given the scenario none`() {
        launch.host.setLogs("", "Launch arguments: scenario none")

        start("--scenario", "none")

        assertEquals(listOf("--es", "TVMANIAC_STUB_SCENARIO", "'none'"), amStart().takeLast(3))
        assertEquals(listOf(Duration.ofMillis(500)), launch.host.pauses)
        assertTrue("Launch arguments: scenario none\n" in launch.output)
    }

    @ParameterizedTest
    @ValueSource(strings = ["unauthenticated", "unairedSeason"])
    fun `should send the scenario given a name that the app has`(name: String) {
        launch.host.setLogs("Launch arguments: scenario $name")

        start("--scenario", name)

        assertEquals(listOf("--es", "TVMANIAC_STUB_SCENARIO", "'$name'"), amStart().takeLast(3))
    }

    @Test
    fun `should send the last value and wait for one line given the same flag two times`() {
        launch.host.setLogs("Launch arguments: applied flag overrides first_flag")

        start("--flag", "first_flag=true", "--flag", "first_flag=false")

        assertEquals("""'{"first_flag":false}'""", amStart().last())
        assertEquals(emptyList<Duration>(), launch.host.pauses)
    }

    @Test
    fun `should time out given a line that only the previous process logged`() {
        launch.host.setDeviceTimes("1798804800.100000000\n", "1798804800.900000000\n")
        launch.host.setLogsByStart(
            "1798804800.100" to "01-01 12:00:00.500  10  10 W LaunchArguments: Launch arguments: scenario search",
            "1798804800.900" to "",
        )

        val error = failure("--scenario", "search", "--timeout", "1")

        assertEquals("Timed out after 1 seconds. No log line for scenario search.", error)
    }

    @Test
    fun `should read the start of the log after the clear given clear and a scenario`() {
        launch.host.setLogs("Launch arguments: scenario search")

        start("--scenario", "search", "--clear")

        val commands = launch.host.commands
        assertTrue(commands.lastIndexOf(shell("date", "+%s.%N")) > commands.indexOf(shell("pm", "clear", DEBUG_APP_ID)))
    }

    @Test
    fun `should read only from its own start given two launches within one second`() {
        launch.host.setDeviceTimes(
            "1798804800.000000000\n",
            "1798804800.100000000\n",
            "1798804800.500000000\n",
            "1798804800.600000000\n",
        )
        launch.host.setLogs("Launch arguments: applied flag overrides first_flag")

        start("--flag", "first_flag=true")
        start("--flag", "first_flag=true")

        assertEquals(
            listOf(logcatSince("1798804800.100"), logcatSince("1798804800.600")),
            launch.host.commands.filter { "logcat" in it },
        )
    }

    @ParameterizedTest
    @ValueSource(strings = ["1798804800.N\n", "1798804800\n", ""])
    fun `should fail before any change given a device time without milliseconds`(time: String) {
        launch.host.setDeviceTimes(time)

        val error = failure("--clear", "--flag", "first_flag=true")

        assertEquals("Could not read the time of $EMULATOR from date +%s.%N, which gave '${time.trim()}'.", error)
        assertEquals(
            listOf(shell("pm", "list", "packages", DEBUG_APP_ID), shell("date", "+%s.%N")),
            launch.host.commands,
        )
    }

    @Test
    fun `should fail given an activity that does not start although am exits with 0`() {
        launch.host.setResultForCommandsWith(
            "start",
            CommandResult(
                exitCode = 0,
                output = "Starting: Intent\nError type 3\n",
                error = "Error: Activity class does not exist.\n",
            ),
        )

        val error = failure("--flag", "first_flag=true")

        assertEquals("am start failed on $EMULATOR:\nError type 3\nError: Activity class does not exist.", error)
        assertTrue(launch.host.commands.none { "logcat" in it })
    }

    @Test
    fun `should clear the app data before the start given clear`() {
        start("--clear")

        val commands = launch.host.commands
        val clear = commands.indexOf(shell("pm", "clear", DEBUG_APP_ID))
        assertTrue(clear > commands.indexOf(shell("am", "force-stop", DEBUG_APP_ID)))
        assertTrue(clear < commands.indexOfFirst { "start" in it })
    }

    @Test
    fun `should clear and start without the device time given no argument that gets a log line`() {
        launch.host.setDeviceTimes("1798804800\n")

        start("--clear")

        assertEquals(
            listOf(
                shell("pm", "list", "packages", DEBUG_APP_ID),
                shell("am", "force-stop", DEBUG_APP_ID),
                shell("pm", "clear", DEBUG_APP_ID),
                shell("am", "start", "-W", "-n", ACTIVITY),
            ),
            launch.host.commands,
        )
    }

    @Test
    fun `should check and change only the debug app given that the release app is installed too`() {
        launch.host.setInstalledPackages("package:$RELEASE_APP_ID\npackage:$DEBUG_APP_ID\n")

        start("--clear")

        assertTrue(launch.host.commands.none { RELEASE_APP_ID in it })
        assertTrue(shell("pm", "clear", DEBUG_APP_ID) in launch.host.commands)
        assertEquals(ACTIVITY, amStart().last())
    }

    @ParameterizedTest
    @ValueSource(strings = ["package:com.thomaskioko.tvmaniac\n", "package:com.thomaskioko.tvmaniac.debug.test\n", ""])
    fun `should fail before any change given that the debug app is not installed`(packages: String) {
        launch.host.setInstalledPackages(packages)

        val error = failure("--clear")

        assertEquals("$DEBUG_APP_ID is not installed on $EMULATOR. Install the debug app first.", error)
        assertEquals(listOf(shell("pm", "list", "packages", DEBUG_APP_ID)), launch.host.commands)
    }

    @ParameterizedTest
    @ValueSource(strings = ["first_flag", "first_flag=yes", "first_flag=TRUE", "=true", "first flag=true", "a'b=true"])
    fun `should reject the flag given a value that is not key equals true or false`(flag: String) {
        assertThrows(UsageError::class.java) { start("--flag", flag) }

        assertEquals(emptyList<List<String>>(), launch.host.commands)
    }

    @ParameterizedTest
    @ValueSource(strings = ["R5CT20ABCDE", "192.168.1.20:5555"])
    fun `should refuse a physical device given no permission for it`(serial: String) {
        val error = assertThrows(CliktError::class.java) { launch.run("--device", serial, "--clear") }

        assertTrue("--allow-physical" in error.message.orEmpty())
        assertEquals(emptyList<List<String>>(), launch.host.commands)
    }

    @Test
    fun `should start on a physical device given allow physical`() {
        launch.run("--device", "R5CT20ABCDE", "--allow-physical")

        assertEquals(
            listOf("adb", "-s", "R5CT20ABCDE", "shell", "am", "start", "-W", "-n", ACTIVITY),
            launch.host.commands.last(),
        )
    }

    @Test
    fun `should fail with the command and its error output given a command that fails`() {
        launch.host.setResultForCommandsWith("force-stop", CommandResult(exitCode = 1, error = "adb: device offline\n"))

        val error = failure()

        assertEquals(
            "Command failed with exit code 1: adb -s $EMULATOR shell am force-stop $DEBUG_APP_ID\nadb: device offline",
            error,
        )
    }
}
