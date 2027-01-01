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
import java.io.File
import java.io.IOException
import java.nio.file.Path
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit

internal val COMMAND_TIME_LIMIT: Duration = Duration.ofSeconds(60)

internal class CommandTimeout(message: String) : CliktError(message)

internal data class CommandResult(
    val exitCode: Int,
    val output: String = "",
    val error: String = "",
)

internal interface Host {
    val workingDirectory: Path

    fun run(
        command: List<String>,
        environment: Map<String, String> = emptyMap(),
        timeLimit: Duration = COMMAND_TIME_LIMIT,
    ): CommandResult

    fun now(): Instant

    fun pause(duration: Duration)
}

internal class ProcessHost(private val inheritedEnvironment: Map<String, String> = System.getenv()) : Host {
    override val workingDirectory: Path = Path.of("").toAbsolutePath()

    override fun run(command: List<String>, environment: Map<String, String>, timeLimit: Duration): CommandResult {
        val output = File.createTempFile("launcher", ".out")
        val error = File.createTempFile("launcher", ".err")
        try {
            val process = start(command, environment, output, error)
            if (!process.waitFor(timeLimit.toMillis(), TimeUnit.MILLISECONDS)) {
                process.destroyForcibly().waitFor()
                throw CommandTimeout(
                    "Command did not finish in ${timeLimit.seconds} seconds: ${command.joinToString(" ")}\n" +
                        error.readText().trim(),
                )
            }
            return CommandResult(process.exitValue(), output.readText(), error.readText())
        } finally {
            output.delete()
            error.delete()
        }
    }

    private fun start(command: List<String>, environment: Map<String, String>, output: File, error: File): Process {
        val builder = ProcessBuilder(command).redirectOutput(output).redirectError(error)
        builder.environment().apply {
            clear()
            putAll(inheritedEnvironment - SIMCTL_CHILD_VARIABLES.toSet())
            putAll(environment)
        }
        return try {
            builder.start().also { it.outputStream.close() }
        } catch (exception: IOException) {
            throw CliktError("Could not run ${command.joinToString(" ")}: ${exception.message}")
        }
    }

    override fun now(): Instant = Instant.now()

    override fun pause(duration: Duration): Unit = Thread.sleep(duration.toMillis())
}
