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

import com.github.ajalt.clikt.core.context
import com.github.ajalt.clikt.core.parse
import java.nio.file.Path
import java.time.Duration
import java.time.Instant

internal const val DEBUG_APP_ID = "com.thomaskioko.tvmaniac.debug"

internal class FakeHost : Host {
    private val recordedCommands = mutableListOf<List<String>>()
    private val recordedEnvironments = mutableListOf<Map<String, String>>()
    private val recordedTimeLimits = mutableListOf<Duration>()
    private val recordedPauses = mutableListOf<Duration>()

    private var directory: Path = Path.of(".")
    private var logs: List<String> = listOf("")
    private var logsByStart: Map<String, String> = emptyMap()
    private var lateLog: Pair<Duration, String>? = null
    private var firstLogRead: Instant? = null
    private var logReadDuration: Duration = Duration.ZERO
    private var isLogReadTimingOut: Boolean = false
    private var deviceTimes: List<String> = listOf("1798804800.000000000\n")
    private var launchOutputs: List<String> = listOf("$DEBUG_APP_ID: 4242\n")
    private var installedPackages: String = "package:$DEBUG_APP_ID\n"
    private var results: Map<String, CommandResult> = emptyMap()
    private var time: Instant = Instant.parse("2027-01-01T12:00:00Z")
    private var timePerClockRead: Duration = Duration.ZERO

    private var logReadCount: Int = 0
    private var deviceTimeReadCount: Int = 0
    private var launchCount: Int = 0

    val commands: List<List<String>> get() = recordedCommands
    val environments: List<Map<String, String>> get() = recordedEnvironments
    val timeLimits: List<Duration> get() = recordedTimeLimits
    val pauses: List<Duration> get() = recordedPauses

    override val workingDirectory: Path get() = directory

    fun setWorkingDirectory(value: Path) {
        directory = value
    }

    fun setLogs(vararg values: String) {
        logs = values.toList()
    }

    fun setLogsByStart(vararg values: Pair<String, String>) {
        logsByStart = values.toMap()
    }

    fun setLogAfterFirstRead(delay: Duration, value: String) {
        lateLog = delay to value
    }

    fun setLogReadDuration(value: Duration) {
        logReadDuration = value
    }

    fun setLogReadTimingOut() {
        isLogReadTimingOut = true
    }

    fun setTimePerClockRead(value: Duration) {
        timePerClockRead = value
    }

    fun setDeviceTimes(vararg values: String) {
        deviceTimes = values.toList()
    }

    fun setLaunchOutputs(vararg values: String) {
        launchOutputs = values.toList()
    }

    fun setInstalledPackages(value: String) {
        installedPackages = value
    }

    fun setResultForCommandsWith(argument: String, result: CommandResult) {
        results = results + (argument to result)
    }

    override fun run(command: List<String>, environment: Map<String, String>, timeLimit: Duration): CommandResult {
        recordedCommands += command
        recordedEnvironments += environment
        recordedTimeLimits += timeLimit
        command.firstNotNullOfOrNull { results[it] }?.let { return it }
        val output = when {
            "packages" in command -> installedPackages
            "date" in command -> deviceTimes.next(deviceTimeReadCount++)
            "launch" in command -> launchOutputs.next(launchCount++)
            "logcat" in command || "show" in command -> readLog(command)
            else -> ""
        }
        return CommandResult(exitCode = 0, output = output)
    }

    override fun now(): Instant = time.also { time += timePerClockRead }

    override fun pause(duration: Duration) {
        recordedPauses += duration
        time += duration
    }

    private fun readLog(command: List<String>): String {
        val firstRead = firstLogRead ?: time.also { firstLogRead = it }
        val arrivedLog = lateLog?.takeIf { (delay, _) -> time >= firstRead + delay }?.second
        time += logReadDuration
        if (isLogReadTimingOut) throw CommandTimeout("Command did not finish: ${command.first()}")
        return arrivedLog ?: logsByStart[command.last()] ?: logs.next(logReadCount++)
    }

    private fun List<String>.next(index: Int): String = this[minOf(index, lastIndex)]
}

internal class Launch(val host: FakeHost = FakeHost()) {
    private val printed = StringBuilder()

    val output: String get() = printed.toString()

    fun run(vararg arguments: String) {
        LaunchCommand(host)
            .context { echoMessage = { _, message, _, _ -> printed.appendLine(message) } }
            .parse(arguments.toList())
    }
}
