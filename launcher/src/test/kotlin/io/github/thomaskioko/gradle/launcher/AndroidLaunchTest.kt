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

internal class AndroidLaunchTest {
    private val launch = Launch()

    @Test
    fun `should cold start the activity with quoted extras given flags and a scenario`() {
        launch.host.logs = listOf(
            """
            01-01 12:00:00.100  10  10 W LaunchArguments: Launch arguments: applied flag overrides first_flag, second_flag
            01-01 12:00:01.200  20  20 W LaunchArguments: Launch arguments: scenario search
            """.trimIndent(),
        )

        launch.run("--device", "emulator-5554", "--flag", "first_flag=true", "--flag", "second_flag=false", "--scenario", "search")

        assertEquals(
            listOf(
                "adb -s emulator-5554 shell pm list packages com.thomaskioko.tvmaniac",
                "adb -s emulator-5554 shell am force-stop com.thomaskioko.tvmaniac",
                "adb -s emulator-5554 shell date +%s",
                "adb -s emulator-5554 shell am start -W -n com.thomaskioko.tvmaniac/.app.MainActivity " +
                    """--es TVMANIAC_FLAG_OVERRIDES '{"first_flag":true,"second_flag":false}' """ +
                    "--es TVMANIAC_STUB_SCENARIO 'search'",
                "adb -s emulator-5554 logcat -d -T 1798804800.000",
            ),
            launch.host.commands,
        )
        assertTrue("Launch arguments: applied flag overrides first_flag, second_flag\n" in launch.output)
        assertTrue("Launch arguments: scenario search\n" in launch.output)
    }

    @Test
    fun `should start without waiting given no argument that gets a log line`() {
        launch.run("--device", "emulator-5554")

        assertEquals(
            "adb -s emulator-5554 shell am start -W -n com.thomaskioko.tvmaniac/.app.MainActivity",
            launch.host.commands.last(),
        )
        assertTrue(launch.host.commands.none { "logcat" in it })
    }

    @Test
    fun `should clear the app data before the start given clear`() {
        launch.run("--device", "emulator-5554", "--clear")

        val commands = launch.host.commands
        val clear = commands.indexOf("adb -s emulator-5554 shell pm clear com.thomaskioko.tvmaniac")
        assertTrue(clear > commands.indexOf("adb -s emulator-5554 shell am force-stop com.thomaskioko.tvmaniac"))
        assertTrue(clear < commands.indexOfFirst { "am start" in it })
    }

    @ParameterizedTest
    @ValueSource(strings = ["first_flag", "first_flag=yes", "first_flag=TRUE", "=true", "first flag=true", "a'b=true"])
    fun `should reject the flag given a value that is not key equals true or false`(flag: String) {
        assertThrows(UsageError::class.java) { launch.run("--device", "emulator-5554", "--flag", flag) }

        assertEquals(emptyList<String>(), launch.host.commands)
    }

    @ParameterizedTest
    @ValueSource(strings = ["R5CT20ABCDE", "192.168.1.20:5555"])
    fun `should refuse a physical device given no permission for it`(serial: String) {
        val error = assertThrows(CliktError::class.java) { launch.run("--device", serial, "--clear") }

        assertTrue("--allow-physical" in error.message.orEmpty())
        assertEquals(emptyList<String>(), launch.host.commands)
    }

    @Test
    fun `should start on a physical device given allow physical`() {
        launch.run("--device", "R5CT20ABCDE", "--allow-physical")

        assertTrue(launch.host.commands.any { it.startsWith("adb -s R5CT20ABCDE shell am start") })
    }

    @Test
    fun `should fail before any change given an app that is not installed`() {
        launch.host.installedPackages = "package:com.thomaskioko.tvmaniac.test\n"

        val error = assertThrows(CliktError::class.java) { launch.run("--device", "emulator-5554", "--clear") }

        assertEquals("com.thomaskioko.tvmaniac is not installed on emulator-5554. Install the debug app first.", error.message)
        assertEquals(1, launch.host.commands.size)
    }

    @Test
    fun `should fail with the command and its error output given a command that fails`() {
        launch.host.failures = mapOf("force-stop" to CommandResult(exitCode = 1, error = "adb: device offline\n"))

        val error = assertThrows(CliktError::class.java) { launch.run("--device", "emulator-5554") }

        assertEquals(
            "Command failed with exit code 1: adb -s emulator-5554 shell am force-stop com.thomaskioko.tvmaniac\n" +
                "adb: device offline",
            error.message,
        )
    }
}
