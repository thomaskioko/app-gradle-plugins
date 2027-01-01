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
import com.github.ajalt.clikt.core.Context
import com.github.ajalt.clikt.core.CoreCliktCommand
import com.github.ajalt.clikt.parameters.options.convert
import com.github.ajalt.clikt.parameters.options.default
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.multiple
import com.github.ajalt.clikt.parameters.options.option
import com.github.ajalt.clikt.parameters.options.required
import com.github.ajalt.clikt.parameters.types.choice
import com.github.ajalt.clikt.parameters.types.int
import com.github.ajalt.clikt.parameters.types.restrictTo
import java.nio.file.Path
import java.time.Duration
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.io.path.exists
import kotlin.io.path.isDirectory

private const val APP_ID = "com.thomaskioko.tvmaniac.debug"
private const val ANDROID_ACTIVITY = "$APP_ID/com.thomaskioko.tvmaniac.app.MainActivity"

private const val FLAG_OVERRIDES = "TVMANIAC_FLAG_OVERRIDES"
private const val STUB_SCENARIO = "TVMANIAC_STUB_SCENARIO"
private const val FIXTURE_DIR = "TVMANIAC_FIXTURE_DIR"
private const val CLEAR_STATE = "TVMANIAC_CLEAR_STATE"
private const val SIMCTL_CHILD = "SIMCTL_CHILD_"

private const val DEFAULT_FIXTURE_DIR = "core/integration/stubs/src/commonMain/resources"
private const val LOG_PREDICATE = "eventMessage CONTAINS \"Launch arguments:\""

internal val SIMCTL_CHILD_VARIABLES =
    listOf(FLAG_OVERRIDES, STUB_SCENARIO, FIXTURE_DIR, CLEAR_STATE).map { SIMCTL_CHILD + it }

private val DEVICE_TIME = Regex("(\\d+\\.\\d{3})\\d*")
private val FLAG_ARGUMENT = Regex("([A-Za-z_][A-Za-z0-9_]*)=(true|false)")
private val ANDROID_EMULATOR = Regex("emulator-\\d+")
private val IOS_SIMULATOR = Regex("booted|[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}", RegexOption.IGNORE_CASE)
private val IOS_DEVICE = Regex("[0-9a-f]{8}-[0-9a-f]{16}|[0-9a-f]{40}", RegexOption.IGNORE_CASE)

private val SHORTEST_LOG_PAUSE = Duration.ofMillis(50)
private val LONGEST_LOG_PAUSE = Duration.ofMillis(500)
private val LAST_LOG_READ_LIMIT = Duration.ofSeconds(5)
private val LOG_START = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ssZ").withZone(ZoneOffset.UTC)

internal class LaunchCommand(private val host: Host) : CoreCliktCommand(name = "launcher") {
    private val device by option(
        "--device",
        help = "An adb serial, a simulator udid or 'booted'. The form of the value picks Android or iOS.",
    ).required()

    private val flags by option("--flag", metavar = "key=value", help = "Feature flag override, true or false. Repeatable.")
        .convert { value ->
            val match = FLAG_ARGUMENT.matchEntire(value)
                ?: fail("expected key=true or key=false, with a key of letters, digits and underscores, but was $value")
            match.groupValues[1] to match.groupValues[2]
        }
        .multiple()

    private val scenario by option("--scenario", help = "Stub data to start on. 'none' removes it on Android.")
        .choice("unauthenticated", "search", "unairedSeason", "authenticatedTrakt", "none")

    private val clear by option("--clear", help = "Empty the app data before the start.").flag()

    private val timeout by option("--timeout", metavar = "seconds", help = "How long to wait for the log lines.")
        .int()
        .restrictTo(min = 1)
        .default(60)

    private val allowPhysical by option("--allow-physical", help = "Allow a physical Android device.").flag()

    private val fixtureDir by option(
        "--fixture-dir",
        metavar = "path",
        help = "iOS only. Folder of the stub data, by default $DEFAULT_FIXTURE_DIR in the current git repository.",
    )

    override fun help(context: Context): String =
        "Cold start the Tv Maniac debug app and wait until it reports the launch arguments."

    override fun run() {
        if (IOS_DEVICE.matches(device)) {
            throw CliktError("$device is a physical iOS device. The launcher starts iOS apps on simulators only.")
        }
        val isIos = IOS_SIMULATOR.matches(device)
        val scenario = scenario.takeUnless { isIos && it == "none" }
        val readLog = if (isIos) launchIos(scenario) else launchAndroid(scenario)
        echo("Started $APP_ID on $device.")
        awaitReport(LaunchReport(flags.map { it.first }.distinct(), scenario), readLog)
    }

    private fun launchArguments(scenario: String?): Map<String, String> = buildMap {
        if (flags.isNotEmpty()) {
            put(FLAG_OVERRIDES, flags.toMap().entries.joinToString(",", "{", "}") { "\"${it.key}\":${it.value}" })
        }
        scenario?.let { put(STUB_SCENARIO, it) }
    }

    private fun launchAndroid(scenario: String?): (Duration) -> String {
        if (!allowPhysical && !ANDROID_EMULATOR.matches(device)) {
            throw CliktError("$device is not an emulator. Pass --allow-physical to start the app on a physical device.")
        }
        val packages = adb("shell", "pm", "list", "packages", APP_ID)
        if (packages.lineSequence().none { it.trim() == "package:$APP_ID" }) {
            throw CliktError("$APP_ID is not installed on $device. Install the debug app first.")
        }
        val arguments = launchArguments(scenario)
        if (arguments.isNotEmpty()) deviceTime()
        adb("shell", "am", "force-stop", APP_ID)
        if (clear) adb("shell", "pm", "clear", APP_ID)
        val start = if (arguments.isEmpty()) null else deviceTime()
        startActivity(arguments.flatMap { (name, value) -> listOf("--es", name, "'$value'") })
        return { timeLimit -> adb("logcat", "-d", "-T", checkNotNull(start), timeLimit = timeLimit) }
    }

    private fun deviceTime(): String {
        val time = adb("shell", "date", "+%s.%N").trim()
        return DEVICE_TIME.matchEntire(time)?.groupValues?.get(1)
            ?: throw CliktError("Could not read the time of $device from date +%s.%N, which gave '$time'.")
    }

    private fun startActivity(extras: List<String>) {
        val command = listOf("adb", "-s", device, "shell", "am", "start", "-W", "-n", ANDROID_ACTIVITY) + extras
        val result = checked(command)
        val errors = (result.output.lines() + result.error.lines()).filter { it.startsWith("Error") }
        if (errors.isNotEmpty()) throw CliktError("am start failed on $device:\n${errors.joinToString("\n")}")
    }

    private fun launchIos(scenario: String?): (Duration) -> String {
        val fixtures = scenario?.let { fixtureFolder() }
        val container = listOf("xcrun", "simctl", "get_app_container", device, APP_ID)
        val installed = host.run(container)
        if (installed.exitCode != 0) {
            throw CliktError(
                "$APP_ID was not found on $device. Boot the simulator and install the debug app first.\n" +
                    failure(container, installed),
            )
        }
        val environment = buildMap {
            launchArguments(scenario).forEach { (name, value) -> put(SIMCTL_CHILD + name, value) }
            fixtures?.let { put(SIMCTL_CHILD + FIXTURE_DIR, it.toString()) }
            if (clear) put(SIMCTL_CHILD + CLEAR_STATE, "1")
        }
        val start = LOG_START.format(host.now())
        val launch = listOf("xcrun", "simctl", "launch", "--terminate-running-process", device, APP_ID)
        val processId = processId(output(launch, environment))
        val logShow = listOf("xcrun", "simctl", "spawn", device, "log", "show", "--start", start, "--info", "--debug")
        val predicate = "processIdentifier == $processId AND $LOG_PREDICATE"
        return { timeLimit -> output(logShow + listOf("--predicate", predicate), timeLimit = timeLimit) }
    }

    private fun processId(launchOutput: String): Int {
        val printed = launchOutput.trim()
        return printed.substringAfter("$APP_ID: ", "").toIntOrNull()
            ?: throw CliktError("Could not read the process id from simctl launch, which printed '$printed'.")
    }

    private fun fixtureFolder(): Path {
        val current = host.workingDirectory.toAbsolutePath()
        val folder = fixtureDir?.let { current.resolve(it) }
            ?: generateSequence(current) { it.parent }.firstOrNull { it.resolve(".git").exists() }
                ?.resolve(DEFAULT_FIXTURE_DIR)
            ?: throw CliktError("$current is not in a git repository. Run from tv-maniac or pass --fixture-dir.")
        if (!folder.isDirectory()) {
            throw CliktError("Fixture folder $folder does not exist. Run from tv-maniac or pass --fixture-dir.")
        }
        return folder.normalize()
    }

    private fun awaitReport(report: LaunchReport, readLog: (Duration) -> String) {
        if (report.isEmpty) return
        val lines = awaitLines(report, readLog)
        lines.forEach { echo(it) }

        val failures = listOfNotNull(
            report.missing(lines).takeIf { it.isNotEmpty() }
                ?.let { "Timed out after $timeout seconds. No log line for ${it.joinToString()}." },
            report.ignored(lines).takeIf { it.isNotEmpty() }
                ?.let { "The app ignored ${it.joinToString()}." },
        )
        if (failures.isNotEmpty()) throw CliktError(failures.joinToString("\n"))
    }

    private fun awaitLines(report: LaunchReport, readLog: (Duration) -> String): List<String> {
        val deadline = host.now() + Duration.ofSeconds(timeout.toLong())
        var lines = emptyList<String>()
        while (true) {
            val timeLimit = Duration.between(host.now(), deadline)
            val isLastRead = timeLimit <= Duration.ZERO
            val log = try {
                readLog(if (isLastRead) LAST_LOG_READ_LIMIT else minOf(timeLimit, COMMAND_TIME_LIMIT))
            } catch (exception: CommandTimeout) {
                if (timeLimit > COMMAND_TIME_LIMIT) throw exception
                break
            }
            val timeLeft = Duration.between(host.now(), deadline)
            if (timeLeft.isNegative && !isLastRead) break
            lines = launchLines(log)
            if (isLastRead || report.missing(lines).isEmpty()) break
            val halfOfTimeLeft = timeLeft.dividedBy(2).coerceIn(SHORTEST_LOG_PAUSE, LONGEST_LOG_PAUSE)
            host.pause(minOf(halfOfTimeLeft, timeLeft))
        }
        return lines
    }

    private fun adb(vararg arguments: String, timeLimit: Duration = COMMAND_TIME_LIMIT): String =
        output(listOf("adb", "-s", device) + arguments, timeLimit = timeLimit)

    private fun output(
        command: List<String>,
        environment: Map<String, String> = emptyMap(),
        timeLimit: Duration = COMMAND_TIME_LIMIT,
    ): String = checked(command, environment, timeLimit).output

    private fun checked(
        command: List<String>,
        environment: Map<String, String> = emptyMap(),
        timeLimit: Duration = COMMAND_TIME_LIMIT,
    ): CommandResult {
        val result = host.run(command, environment, timeLimit)
        if (result.exitCode != 0) throw CliktError(failure(command, result))
        return result
    }

    private fun failure(command: List<String>, result: CommandResult): String =
        "Command failed with exit code ${result.exitCode}: ${command.joinToString(" ")}\n${result.error.trim()}"
}
