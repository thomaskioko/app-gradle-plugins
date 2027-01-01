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

private const val PREFIX = "Launch arguments: "
private const val APPLIED_FLAGS = "applied flag overrides "
private const val IGNORED = "ignored "

internal fun launchLines(log: String): List<String> = log.lineSequence()
    .filter { PREFIX in it }
    .map { it.substring(it.indexOf(PREFIX)).trim() }
    .distinct()
    .toList()

internal class LaunchReport(flags: List<String>, scenario: String?) {
    private val flagNames = flags.map { "flag $it" }
    private val requested = flagNames + listOfNotNull(scenario?.let { "scenario $it" })

    val isEmpty: Boolean = requested.isEmpty()

    fun missing(lines: List<String>): List<String> {
        val messages = lines.map { it.removePrefix(PREFIX) }
        val applied = messages.filter { it.startsWith(APPLIED_FLAGS) }
            .flatMap { it.removePrefix(APPLIED_FLAGS).split(", ") }
            .map { "flag $it" }
        return requested - (applied + messages + ignored(lines)).toSet()
    }

    fun ignored(lines: List<String>): List<String> {
        val ignored = lines.map { it.removePrefix(PREFIX) }
            .filter { it.startsWith(IGNORED) }
            .map { it.removePrefix(IGNORED) }
        val areOverridesUnread = ignored.any { !it.startsWith("flag ") && !it.startsWith("scenario ") }
        return requested.filter { it in ignored || (areOverridesUnread && it in flagNames) }
    }
}
