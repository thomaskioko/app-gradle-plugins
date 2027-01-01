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

internal class FakeHost(override var workingDirectory: Path = Path.of(".")) : Host {
    val commands: MutableList<String> = mutableListOf()
    val environments: MutableList<Map<String, String>> = mutableListOf()
    val pauses: MutableList<Duration> = mutableListOf()

    var logs: List<String> = listOf("")
    var failures: Map<String, CommandResult> = emptyMap()
    var installedPackages: String = "package:com.thomaskioko.tvmaniac\n"

    private var time: Instant = Instant.parse("2027-01-01T12:00:00Z")
    private var logReads: Int = 0

    override fun run(command: List<String>, environment: Map<String, String>): CommandResult {
        val line = command.joinToString(" ")
        commands += line
        environments += environment
        failures.entries.firstOrNull { it.key in line }?.let { return it.value }
        return CommandResult(
            exitCode = 0,
            output = when {
                "pm list packages" in line -> installedPackages
                "date +%s" in line -> "1798804800\n"
                "logcat" in line || "log show" in line -> logs[minOf(logReads++, logs.lastIndex)]
                else -> ""
            },
        )
    }

    override fun now(): Instant = time

    override fun pause(duration: Duration) {
        pauses += duration
        time += duration
    }
}

internal class Launch(val host: FakeHost = FakeHost()) {
    val output: StringBuilder = StringBuilder()

    fun run(vararg arguments: String) {
        LaunchCommand(host)
            .context { echoMessage = { _, message, _, _ -> output.appendLine(message) } }
            .parse(arguments.toList())
    }
}
