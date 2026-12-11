/*
 * Copyright 2026 Thomas Kioko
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
package io.github.thomaskioko.gradle.tasks

import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime

@UntrackedTask(because = "The output depends on the GitHub Actions API, which Gradle cannot track")
internal abstract class CollectMetricsTask : DefaultTask() {

    @get:InputFiles
    @get:Optional
    @get:PathSensitive(PathSensitivity.RELATIVE)
    internal abstract val seriesDir: DirectoryProperty

    @get:OutputDirectory
    internal abstract val outputDir: DirectoryProperty

    @get:Input
    @get:Optional
    internal abstract val repository: Property<String>

    @get:Input
    internal abstract val workflow: Property<String>

    @get:Input
    internal abstract val branch: Property<String>

    @get:Input
    internal abstract val sections: MapProperty<String, List<String>>

    @get:Input
    internal abstract val workflowGroups: MapProperty<String, List<String>>

    @get:Input
    internal abstract val days: Property<Int>

    @get:Input
    internal abstract val apiUrl: Property<String>

    @get:Internal
    internal abstract val cacheDir: DirectoryProperty

    @get:Internal
    internal abstract val githubToken: Property<String>

    init {
        sections.set(DEFAULT_SECTIONS)
    }

    @TaskAction
    internal fun collect() {
        val reserved = listOf(OVERVIEW, CI)
        val names = reserved + sections.get().keys + workflowGroups.get().keys
        names.groupingBy { it }.eachCount().filterValues { it > 1 }.keys.firstOrNull()?.let {
            throw GradleException("metrics writes $it twice. Give each section and each workflow group its own file name, other than ${reserved.joinToString()}.")
        }
        val root = seriesDir.asFile.orNull
        val generated = Instant.now().toString()
        val series = sections.get().values.flatten().distinct().associateWith { readSeries(root, it) }
        val (jobs, groupJobs) = readJobs()

        sections.get().forEach { (section, paths) ->
            write(section, mapOf("generated" to generated, "series" to paths.associateWith(series::getValue)))
        }
        write(
            OVERVIEW,
            mapOf(
                "generated" to generated,
                "series" to series.mapValues { (_, metrics) -> metrics.mapValues { (_, points) -> firstOfLastYearAndLatest(points) } },
            ),
        )
        write(CI, mapOf("generated" to generated, "jobs" to jobs))
        groupJobs.forEach { (file, jobs) -> write(file, mapOf("generated" to generated, "jobs" to jobs)) }
    }

    private fun readJobs(): Pair<List<Map<String, Any?>>, Map<String, List<Map<String, Any?>>>> {
        val token = githubToken.orNull?.takeIf(String::isNotBlank)
        val repository = repository.orNull
        if (token == null || repository == null) {
            val missing = if (token == null) "The GITHUB_TOKEN environment variable is not set" else "metrics.ci.repository is not set"
            logger.warn("$missing. Writing $CI and the workflow group files without jobs.")
            return emptyList<Map<String, Any?>>() to workflowGroups.get().mapValues { emptyList() }
        }
        return GitHubActionsClient(apiUrl = apiUrl.get(), token = token).use { client ->
            val collector = CiCollector(client = client, cacheDir = cacheDir.get().asFile)
            collector.collect(repository = repository, workflow = workflow.get(), branch = branch.get(), days = days.get()) to
                workflowGroups.get().mapValues { (_, workflows) -> collector.collectWorkflows(repository = repository, workflows = workflows, days = days.get()) }
        }
    }

    private fun readSeries(root: File?, path: String): Map<String, List<Map<String, Any?>>> {
        val file = root?.resolve(path)?.takeIf(File::isFile) ?: return emptyMap()
        val entries = readEntries(file)
        val metrics = linkedMapOf<String, MutableList<Map<String, Any?>>>()
        entries.sortedBy { it["date"].toString() }.forEach { entry ->
            (entry["values"] as Map<*, *>).forEach { (metric, value) ->
                metrics.getOrPut(metric.toString(), ::mutableListOf)
                    .add(mapOf("date" to entry["date"], "commit" to entry["commit"], "value" to value))
            }
        }
        return metrics
    }

    private fun readEntries(file: File): List<Map<*, *>> {
        val text = file.readText()
        val parsed = try {
            JsonSlurper().parseText(text)
        } catch (e: Exception) {
            throw GradleException("${file.path} is not valid JSON", e)
        }
        if (!text.substring(endOfFirstValue(text) + 1).all { it in JSON_WHITESPACE }) {
            throw GradleException("${file.path} has content after the list of entries")
        }
        return (parsed as? List<*>)?.map { entry ->
            val isEntry = entry is Map<*, *> &&
                (entry["date"] as? String)?.let { runCatching { toDay(it) }.isSuccess } == true &&
                entry["commit"] is String &&
                entry["values"] is Map<*, *>
            if (!isEntry) notAList(file)
            entry
        } ?: notAList(file)
    }

    private fun firstOfLastYearAndLatest(points: List<Map<String, Any?>>): List<Map<String, Any?>> {
        val latest = points.last()
        val windowStart = day(latest).minusWeeks(WEEKS_IN_OVERVIEW)
        return listOf(points.first { !day(it).isBefore(windowStart) }, latest).distinct()
    }

    private fun day(point: Map<String, Any?>): LocalDate = toDay(point["date"].toString())

    private fun toDay(date: String): LocalDate =
        runCatching { LocalDate.parse(date) }.getOrElse { OffsetDateTime.parse(date).toLocalDate() }

    private fun endOfFirstValue(text: String): Int {
        var depth = 0
        var inString = false
        var escaped = false
        text.forEachIndexed { index, char ->
            when {
                escaped -> escaped = false
                inString && char == '\\' -> escaped = true
                inString -> inString = char != '"'
                char == '"' -> inString = true
                char == '[' || char == '{' -> depth++
                (char == ']' || char == '}') && --depth == 0 -> return index
            }
        }
        return text.lastIndex
    }

    private fun write(section: String, content: Map<String, Any?>) {
        val json = JsonOutput.prettyPrint(JsonOutput.toJson(content))
        outputDir.get().asFile.apply { mkdirs() }.resolve(section).writeText(json)
    }

    private fun notAList(file: File): Nothing =
        throw GradleException("${file.path} is not a list of entries with a date, a commit and values")

    internal companion object {
        const val OVERVIEW = "overview.json"
        const val CI = "ci.json"
        const val WEEKS_IN_OVERVIEW = 52L
        const val JSON_WHITESPACE = " \t\n\r"

        val DEFAULT_SECTIONS = linkedMapOf(
            "benchmarks.json" to listOf("performance/benchmarks.json", "performance/baseline-profile.json"),
            "size.json" to listOf("size/ios-framework.json", "size/ios-modules.json", "size/android.json", "performance/r8.json"),
            "build-times.json" to listOf("build-times/gradle-profiler.json"),
        )
    }
}
