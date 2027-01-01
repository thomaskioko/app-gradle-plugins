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
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.nio.file.Path
import java.time.Duration
import kotlin.io.path.createDirectories

private const val SIMULATOR = "6F1C2B3A-1D2E-4F50-9A8B-7C6D5E4F3A2B"
private const val APP_ID = DEBUG_APP_ID

private const val LOG_SHOW_LINE_ABOUT_ITSELF =
    "Df log[1:2] args: 'log' 'show' '--predicate' 'eventMessage CONTAINS \"Launch arguments:\"'"

internal class IosLaunchTest {
    @TempDir
    lateinit var repository: Path

    private val launch = Launch()
    private val fixtures: Path by lazy { repository.resolve("core/integration/stubs/src/commonMain/resources") }

    @BeforeEach
    fun setUp() {
        repository.resolve(".git").createDirectories()
        fixtures.createDirectories()
        launch.host.setWorkingDirectory(repository.resolve("scripts").createDirectories())
    }

    private fun start(vararg arguments: String, device: String = SIMULATOR) {
        launch.run("--device", device, *arguments)
    }

    private fun launchEnvironment(): Map<String, String> =
        launch.host.environments[launch.host.commands.indexOfFirst { "launch" in it }]

    private fun simctl(vararg arguments: String): List<String> = listOf("xcrun", "simctl", *arguments)

    private fun logShow(processId: Int): List<String> = simctl(
        "spawn", SIMULATOR, "log", "show", "--start", "2027-01-01 12:00:00+0000", "--info", "--debug",
        "--predicate", "processIdentifier == $processId AND eventMessage CONTAINS \"Launch arguments:\"",
    )

    @Test
    fun `should restart the app with the arguments as child variables given flags and a scenario`() {
        launch.host.setLogs(
            """
            $LOG_SHOW_LINE_ABOUT_ITSELF
            W TvManiac[5:6] (LaunchArguments) Launch arguments: applied flag overrides first_flag
            W TvManiac[5:6] (LaunchArguments) Launch arguments: scenario search
            """.trimIndent(),
        )

        start("--flag", "first_flag=true", "--scenario", "search", "--clear")

        assertEquals(
            listOf(
                simctl("get_app_container", SIMULATOR, APP_ID),
                simctl("launch", "--terminate-running-process", SIMULATOR, APP_ID),
                logShow(processId = 4242),
            ),
            launch.host.commands,
        )
        assertEquals(
            mapOf(
                "SIMCTL_CHILD_TVMANIAC_FLAG_OVERRIDES" to """{"first_flag":true}""",
                "SIMCTL_CHILD_TVMANIAC_STUB_SCENARIO" to "search",
                "SIMCTL_CHILD_TVMANIAC_FIXTURE_DIR" to fixtures.toString(),
                "SIMCTL_CHILD_TVMANIAC_CLEAR_STATE" to "1",
            ),
            launchEnvironment(),
        )
        assertTrue("args:" !in launch.output)
    }

    @Test
    fun `should pass the given fixture folder given the fixture dir option`() {
        val other = repository.resolve("other").createDirectories()
        launch.host.setLogs("Launch arguments: scenario search")

        start("--scenario", "search", "--fixture-dir", other.toString())

        assertEquals(other.toString(), launchEnvironment()["SIMCTL_CHILD_TVMANIAC_FIXTURE_DIR"])
    }

    @Test
    fun `should fail before the start given a fixture folder that does not exist`() {
        val missing = repository.resolve("missing")

        val error = assertThrows(CliktError::class.java) {
            start("--scenario", "search", "--fixture-dir", missing.toString())
        }

        assertEquals("Fixture folder $missing does not exist. Run from tv-maniac or pass --fixture-dir.", error.message)
        assertEquals(emptyList<List<String>>(), launch.host.commands)
    }

    @Test
    fun `should pass an absolute and normalized folder given a relative fixture dir`() {
        val other = repository.resolve("other").createDirectories()
        launch.host.setLogs("Launch arguments: scenario search")

        start("--scenario", "search", "--fixture-dir", "../other/./")

        assertEquals(other.toString(), launchEnvironment()["SIMCTL_CHILD_TVMANIAC_FIXTURE_DIR"])
    }

    @Test
    fun `should read only the log of its own process given two launches within one second`() {
        launch.host.setLaunchOutputs("$APP_ID: 100\n", "$APP_ID: 200\n")
        launch.host.setLogs("Launch arguments: applied flag overrides first_flag")

        start("--flag", "first_flag=true")
        start("--flag", "first_flag=true")

        assertEquals(
            listOf(logShow(processId = 100), logShow(processId = 200)),
            launch.host.commands.filter { "show" in it },
        )
    }

    @Test
    fun `should give the log read only the time that is left given a short timeout`() {
        launch.host.setLogs("Launch arguments: applied flag overrides first_flag")

        start("--flag", "first_flag=true", "--timeout", "1")

        val limits = launch.host.commands.zip(launch.host.timeLimits).filter { "show" in it.first }.map { it.second }
        assertEquals(listOf(Duration.ofSeconds(1)), limits)
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "$APP_ID: unknown\n", "com.example.other: 12\n"])
    fun `should fail given a launch that prints no process id`(output: String) {
        launch.host.setLaunchOutputs(output)

        val error = assertThrows(CliktError::class.java) { start("--flag", "first_flag=true") }

        assertEquals("Could not read the process id from simctl launch, which printed '${output.trim()}'.", error.message)
        assertTrue(launch.host.commands.none { "show" in it })
    }

    @Test
    fun `should ask for the fixture dir given a folder outside a git repository`(@TempDir outside: Path) {
        launch.host.setWorkingDirectory(outside)

        val error = assertThrows(CliktError::class.java) { start("--scenario", "search") }

        assertEquals("$outside is not in a git repository. Run from tv-maniac or pass --fixture-dir.", error.message)
    }

    @Test
    fun `should pass no scenario and not wait given the scenario none`() {
        start("--scenario", "none")

        assertEquals(emptyMap<String, String>(), launchEnvironment())
        assertTrue(launch.host.commands.none { "show" in it })
    }

    @Test
    fun `should start the booted simulator given the device booted`() {
        start(device = "booted")

        assertEquals(simctl("launch", "--terminate-running-process", "booted", APP_ID), launch.host.commands.last())
    }

    @ParameterizedTest
    @ValueSource(strings = ["00008110-001A2C3E0123801E", "0123456789abcdef0123456789abcdef01234567"])
    fun `should refuse a physical iOS device even given allow physical`(udid: String) {
        val error = assertThrows(CliktError::class.java) { start("--allow-physical", device = udid) }

        assertEquals("$udid is a physical iOS device. The launcher starts iOS apps on simulators only.", error.message)
        assertEquals(emptyList<List<String>>(), launch.host.commands)
    }

    @Test
    fun `should fail before the start given an app that is not installed`() {
        launch.host.setResultForCommandsWith("get_app_container", CommandResult(exitCode = 2, error = "No such file or directory\n"))

        val error = assertThrows(CliktError::class.java) { start() }

        assertEquals(
            "$APP_ID was not found on $SIMULATOR. Boot the simulator and install the debug app first.\n" +
                "Command failed with exit code 2: xcrun simctl get_app_container $SIMULATOR $APP_ID\n" +
                "No such file or directory",
            error.message,
        )
        assertEquals(1, launch.host.commands.size)
    }
}
