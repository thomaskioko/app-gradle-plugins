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

import groovy.json.JsonSlurper
import org.gradle.api.GradleException
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Instant
import java.time.LocalDate

internal data class WorkflowRun(val id: Long, val attempt: Int, val finished: Boolean, val name: String)

internal data class WorkflowJob(
    val name: String,
    val conclusion: String?,
    val createdAt: String,
    val startedAt: String?,
    val completedAt: String?,
)

internal class GitHubActionsClient(
    private val apiUrl: String,
    private val token: String,
    private val http: HttpClient = HttpClient.newHttpClient(),
) : AutoCloseable {

    internal fun listRuns(repository: String, workflow: String, branch: String?, createdFrom: LocalDate): List<WorkflowRun> {
        val created = encode(">=$createdFrom")
        val first = "$apiUrl/repos/$repository/actions/workflows/$workflow/runs?${branch?.let { "branch=${encode(it)}&" }.orEmpty()}created=$created&per_page=$PAGE_SIZE"
        val pages = pages(firstUrl = first, key = "workflow_runs")
        val runs = pages.flatMap { page ->
            (page["workflow_runs"] as List<*>).map { run ->
                run as Map<*, *>
                WorkflowRun(
                    id = (run["id"] as Number).toLong(),
                    attempt = (run["run_attempt"] as Number).toInt(),
                    finished = run["status"] == "completed",
                    name = run["name"] as? String ?: workflow,
                )
            }
        }
        val total = (pages.first()["total_count"] as? Number)?.toInt()
        if (total != null && total > runs.size) {
            throw GradleException(
                "GitHub lists $total runs for $first but returns ${runs.size}. Lower the days of the ci block so that the window holds fewer runs.",
            )
        }
        return runs
    }

    internal fun listJobs(repository: String, runId: Long, attempt: Int): List<WorkflowJob> {
        val first = "$apiUrl/repos/$repository/actions/runs/$runId/attempts/$attempt/jobs?per_page=$PAGE_SIZE"
        return pages(firstUrl = first, key = "jobs").flatMap { page ->
            (page["jobs"] as List<*>).map { job ->
                job as Map<*, *>
                WorkflowJob(
                    name = job["name"] as String,
                    conclusion = job["conclusion"] as String?,
                    createdAt = job["created_at"] as String,
                    startedAt = job["started_at"] as String?,
                    completedAt = job["completed_at"] as String?,
                )
            }
        }
    }

    override fun close() = http.close()

    private fun pages(firstUrl: String, key: String): List<Map<*, *>> {
        val pages = mutableListOf<Map<*, *>>()
        var url: String? = firstUrl
        while (url != null) {
            val response = get(url)
            val page = (JsonSlurper().parseText(response.body()) as? Map<*, *>)?.takeIf { it[key] is List<*> }
                ?: throw GradleException("The response of GitHub for $url is not an object with a $key list")
            pages += page
            url = response.headers().firstValue("link").map(::nextLink).orElse(null)
            if (url != null && origin(url) != origin(apiUrl)) {
                throw GradleException("The Link header of GitHub for $firstUrl points to $url, which is not the origin of $apiUrl")
            }
        }
        return pages
    }

    private fun origin(url: String): Triple<String?, String?, Int> {
        val uri = URI.create(url)
        val scheme = uri.scheme?.lowercase()
        val port = if (uri.port != -1) {
            uri.port
        } else if (scheme == "https") {
            HTTPS_PORT
        } else {
            HTTP_PORT
        }
        return Triple(scheme, uri.host?.lowercase(), port)
    }

    private fun get(url: String): HttpResponse<String> {
        val request = HttpRequest.newBuilder(URI.create(url))
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", API_VERSION)
            .GET()
            .build()
        val response = http.send(request, HttpResponse.BodyHandlers.ofString())
        val status = response.statusCode()
        if (status in RATE_LIMIT_STATUSES) {
            val reset = response.headers().firstValue("x-ratelimit-reset").map { Instant.ofEpochSecond(it.toLong()).toString() }
            throw GradleException(
                "GitHub API returned $status for $url. " +
                    reset.map { "The rate limit resets at $it." }.orElse("The response has no x-ratelimit-reset header."),
            )
        }
        if (status !in 200..299) throw GradleException("GitHub API returned $status for $url")
        return response
    }

    private fun nextLink(header: String): String? = NEXT_LINK.find(header)?.groupValues?.get(1)

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8)

    private companion object {
        const val PAGE_SIZE = 100
        const val HTTP_PORT = 80
        const val HTTPS_PORT = 443
        const val API_VERSION = "2022-11-28"
        val RATE_LIMIT_STATUSES = setOf(403, 429)
        val NEXT_LINK = Regex("""<([^>]+)>\s*;\s*rel="next"""")
    }
}
