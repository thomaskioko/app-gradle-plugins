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
import org.gradle.api.GradleException
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

internal class CiCollector(
    private val client: GitHubActionsClient,
    private val cacheDir: File,
    private val clock: Clock = Clock.systemUTC(),
) {

    internal fun collectWorkflows(repository: String, workflows: List<String>, days: Int): List<Map<String, Any?>> =
        workflows.flatMap { collect(repository = repository, workflow = it, branch = null, days = days, withWorkflowName = true) }
            .sortedBy { it["name"] as String }

    internal fun collect(
        repository: String,
        workflow: String,
        branch: String?,
        days: Int,
        withWorkflowName: Boolean = false,
    ): List<Map<String, Any?>> {
        val createdFrom = LocalDate.now(clock).minusDays(days.toLong())
        return client.listRuns(repository = repository, workflow = workflow, branch = branch, createdFrom = createdFrom)
            .flatMap { run ->
                (1..run.attempt).flatMap { attempt ->
                    attemptEntries(repository = repository, run = run, attempt = attempt)
                        .map { if (withWorkflowName) it + ("name" to "${run.name} / ${it["name"]}") else it }
                }
            }
            .groupBy { it.getValue("name") as String }
            .toSortedMap()
            .map { (name, entries) ->
                val attempts = entries
                    .sortedWith(
                        compareBy(
                            { it["createdAt"] as String },
                            { (it["runId"] as Number).toLong() },
                            { (it["attempt"] as Number).toInt() },
                        ),
                    )
                    .map { it - "name" - "createdAt" }
                mapOf("name" to name, "attempts" to attempts)
            }
    }

    private fun attemptEntries(repository: String, run: WorkflowRun, attempt: Int): List<Map<String, Any?>> {
        val cached = File(cacheDir, "${run.id}-$attempt.json")
        if (cached.isFile) return readCache(cached)
        val entries = client.listJobs(repository = repository, runId = run.id, attempt = attempt).map { it.toEntry(runId = run.id, attempt = attempt) }
        if (run.finished) {
            cacheDir.mkdirs()
            val temporary = File.createTempFile("${run.id}-$attempt", ".tmp", cacheDir)
            temporary.writeText(JsonOutput.toJson(entries))
            Files.move(temporary.toPath(), cached.toPath(), StandardCopyOption.ATOMIC_MOVE)
        }
        return entries
    }

    private fun readCache(file: File): List<Map<String, Any?>> {
        val parsed = try {
            JsonSlurper().parse(file)
        } catch (e: Exception) {
            throw GradleException("${file.path} is not valid JSON", e)
        }
        val entries = parsed as? List<*>
        val isJobList = entries != null && entries.all { entry ->
            entry is Map<*, *> &&
                entry["name"] is String &&
                entry["createdAt"] is String &&
                entry["runId"] is Number &&
                entry["attempt"] is Number
        }
        if (!isJobList) throw GradleException("${file.path} is not a list of jobs with a name, a createdAt, a runId and an attempt")
        @Suppress("UNCHECKED_CAST")
        return parsed as List<Map<String, Any?>>
    }

    private fun WorkflowJob.toEntry(runId: Long, attempt: Int): Map<String, Any?> = mapOf(
        "name" to name,
        "createdAt" to createdAt,
        "date" to createdAt.substringBefore('T'),
        "runId" to runId,
        "attempt" to attempt,
        "conclusion" to conclusion,
        "startedAt" to startedAt,
        "completedAt" to completedAt,
        "queuedSeconds" to seconds(from = createdAt, to = startedAt),
        "durationSeconds" to seconds(from = startedAt, to = completedAt),
    )

    private fun seconds(from: String?, to: String?): Long? =
        if (from == null || to == null) null else Duration.between(Instant.parse(from), Instant.parse(to)).seconds
}
