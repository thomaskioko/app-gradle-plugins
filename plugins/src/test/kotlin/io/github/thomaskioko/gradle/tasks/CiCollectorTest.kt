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

import com.sun.net.httpserver.HttpServer
import groovy.json.JsonSlurper
import org.gradle.api.GradleException
import org.gradle.testfixtures.ProjectBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Collections

class CiCollectorTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val outputDir by lazy { tempFolder.newFolder("output") }
    private val cacheDir by lazy { tempFolder.newFolder("cache") }

    private fun collect(
        server: FakeGitHub?,
        token: String? = TOKEN,
        repository: String? = "octo/app",
        days: Int = 30,
        workflowGroups: Map<String, List<String>> = emptyMap(),
    ) {
        val project = ProjectBuilder.builder().withProjectDir(tempFolder.newFolder()).build()
        val task = project.tasks.register("collectMetrics", CollectMetricsTask::class.java).get()
        task.seriesDir.set(tempFolder.newFolder())
        task.outputDir.set(outputDir)
        task.cacheDir.set(cacheDir)
        task.repository.set(repository)
        task.workflow.set("ci.yml")
        task.branch.set("main")
        task.workflowGroups.set(workflowGroups)
        task.days.set(days)
        task.githubToken.set(token)
        task.apiUrl.set(server?.url ?: "http://127.0.0.1:1")
        task.collect()
    }

    @Suppress("UNCHECKED_CAST")
    private fun jobs(file: String = "ci.json"): List<Map<String, Any?>> =
        (JsonSlurper().parse(File(outputDir, file)) as Map<String, Any?>).getValue("jobs") as List<Map<String, Any?>>

    private fun attemptsOf(name: String): List<Map<String, Any?>> {
        @Suppress("UNCHECKED_CAST")
        return jobs().first { it["name"] == name }["attempts"] as List<Map<String, Any?>>
    }

    private fun assertFailsWith(vararg parts: String, block: () -> Unit) {
        try {
            block()
            fail("Expected the task to fail")
        } catch (expected: GradleException) {
            parts.forEach { assertTrue("${expected.message} should contain $it", expected.message.orEmpty().contains(it)) }
        }
    }

    @Test
    fun `should list the jobs of every run given two pages of runs`() {
        FakeGitHub().use { github ->
            github.runsPage(page = 1, next = true, runs = listOf(run(101)), total = 2)
            github.runsPage(page = 2, next = false, runs = listOf(run(102)), total = 2)
            github.jobs(runId = 101, attempt = 1, jobs = listOf(job(name = "spotless", createdAt = "2026-12-01T10:00:00Z", startedAt = "2026-12-01T10:00:30Z", completedAt = "2026-12-01T10:02:00Z")))
            github.jobs(runId = 102, attempt = 1, jobs = listOf(job(name = "spotless", createdAt = "2026-12-02T10:00:00Z", startedAt = "2026-12-02T10:00:10Z", completedAt = "2026-12-02T10:01:10Z")))

            collect(github)

            assertEquals(
                listOf(
                    mapOf(
                        "date" to "2026-12-01",
                        "runId" to 101,
                        "attempt" to 1,
                        "conclusion" to "success",
                        "startedAt" to "2026-12-01T10:00:30Z",
                        "completedAt" to "2026-12-01T10:02:00Z",
                        "queuedSeconds" to 30,
                        "durationSeconds" to 90,
                        "headSha" to "sha-101",
                        "headBranch" to "main",
                        "event" to "push",
                    ),
                    mapOf(
                        "date" to "2026-12-02",
                        "runId" to 102,
                        "attempt" to 1,
                        "conclusion" to "success",
                        "startedAt" to "2026-12-02T10:00:10Z",
                        "completedAt" to "2026-12-02T10:01:10Z",
                        "queuedSeconds" to 10,
                        "durationSeconds" to 60,
                        "headSha" to "sha-102",
                        "headBranch" to "main",
                        "event" to "push",
                    ),
                ),
                attemptsOf("spotless"),
            )
            assertEquals(2, github.requestsTo("/workflows/").size)
        }
    }

    @Test
    fun `should name each job after its workflow and read runs on any branch given a workflow group`() {
        FakeGitHub().use { github ->
            github.runsPage(page = 1, next = false)
            github.respond(
                path = "/repos/octo/app/actions/workflows/release-android.yml/runs",
                body = """{ "total_count": 1, "workflow_runs": [ ${run(201, name = "Release Android", headBranch = "feat/build", event = "pull_request")} ] }""",
            )
            github.jobs(runId = 201, attempt = 1, jobs = listOf(job(name = "build", createdAt = "2026-12-07T09:00:00Z", startedAt = "2026-12-07T09:00:05Z", completedAt = "2026-12-07T09:10:05Z")))

            collect(github, workflowGroups = mapOf("releases.json" to listOf("release-android.yml")))

            assertEquals(listOf("Release Android / build"), jobs("releases.json").map { it["name"] })
            @Suppress("UNCHECKED_CAST")
            val attempt = (jobs("releases.json").single()["attempts"] as List<Map<String, Any?>>).single()
            assertEquals(
                mapOf("headSha" to "sha-201", "headBranch" to "feat/build", "event" to "pull_request"),
                attempt.filterKeys { it in RUN_KEYS },
            )
            assertEquals(emptyList<Any>(), jobs())
            assertFalse(github.requestsTo("/release-android.yml/").single().contains("branch="))
        }
    }

    @Test
    fun `should write a workflow group file without jobs given no token`() {
        FakeGitHub().use { github ->
            collect(github, token = null, workflowGroups = mapOf("releases.json" to listOf("release-android.yml")))

            assertEquals(emptyList<Any>(), jobs("releases.json"))
            assertEquals(emptyList<String>(), github.requests)
        }
    }

    @Test
    fun `should send the token and ask for the runs of the branch within the days given a run list request`() {
        FakeGitHub().use { github ->
            github.runsPage(page = 1, next = false)

            val before = LocalDate.now(ZoneOffset.UTC)
            collect(github, days = 30)
            val after = LocalDate.now(ZoneOffset.UTC)

            val query = github.requestsTo("/workflows/").single()
            assertTrue(query, query.contains("branch=main"))
            assertTrue(
                query,
                listOf(before, after).any { query.contains("created=>=${it.minusDays(30)}") },
            )
            assertEquals(setOf("Bearer $TOKEN"), github.authorizations)
        }
    }

    @Test
    fun `should make no job request for a finished run given the run is cached`() {
        FakeGitHub().use { github ->
            github.runsPage(page = 1, next = false, runs = listOf(run(101)))
            github.jobs(runId = 101, attempt = 1, jobs = listOf(job(name = "spotless", createdAt = "2026-12-01T10:00:00Z", startedAt = "2026-12-01T10:00:30Z", completedAt = "2026-12-01T10:02:00Z")))
            collect(github)
            val firstRun = attemptsOf("spotless")
            assertEquals(1, github.requestsTo("/attempts/").size)
            assertEquals(listOf("101-1.json"), cacheDir.list().orEmpty().sorted())

            collect(github)

            assertEquals(1, github.requestsTo("/attempts/").size)
            assertEquals(firstRun, attemptsOf("spotless"))
        }
    }

    @Test
    fun `should add the commit branch and event of the run and keep the cache file given an attempt cached without them`() {
        FakeGitHub().use { github ->
            github.runsPage(page = 1, next = false, runs = listOf(run(101, headBranch = "feat/bazel", event = "pull_request")))
            val cached = """[ { "name": "lint", "createdAt": "2026-12-01T10:00:00Z", "date": "2026-12-01", "runId": 101, "attempt": 1, "conclusion": "success" } ]"""
            File(cacheDir, "101-1.json").writeText(cached)

            collect(github)

            assertEquals(
                mapOf("headSha" to "sha-101", "headBranch" to "feat/bazel", "event" to "pull_request"),
                attemptsOf("lint").single().filterKeys { it in RUN_KEYS },
            )
            assertEquals(cached, File(cacheDir, "101-1.json").readText())
            assertEquals(emptyList<String>(), github.requestsTo("/attempts/"))
        }
    }

    @Test
    fun `should write null for the commit branch and event given a run without them`() {
        FakeGitHub().use { github ->
            github.runsPage(page = 1, next = false, runs = listOf(run(101, headSha = null, headBranch = null, event = null)))
            github.jobs(runId = 101, attempt = 1, jobs = listOf(job(name = "lint", createdAt = "2026-12-01T10:00:00Z", startedAt = "2026-12-01T10:00:05Z", completedAt = "2026-12-01T10:01:05Z")))

            collect(github)

            assertEquals(
                mapOf("headSha" to null, "headBranch" to null, "event" to null),
                attemptsOf("lint").single().filterKeys { it in RUN_KEYS },
            )
        }
    }

    @Test
    fun `should fail naming the field and the address and write no ci file given a run whose commit is a number`() {
        FakeGitHub().use { github ->
            github.runsPage(page = 1, next = false, runs = listOf("""{ "id": 101, "run_attempt": 1, "status": "completed", "head_sha": 7 }"""))

            assertFailsWith("/actions/workflows/ci.yml/runs", "head_sha") { collect(github) }

            assertFalse(File(outputDir, "ci.json").exists())
        }
    }

    @Test
    fun `should read the jobs again and write no cache file given a run that is not finished`() {
        FakeGitHub().use { github ->
            github.runsPage(page = 1, next = false, runs = listOf(run(id = 103, status = "in_progress", conclusion = null)))
            github.jobs(runId = 103, attempt = 1, jobs = listOf(job(name = "spotless", createdAt = "2026-12-01T10:00:00Z", startedAt = "2026-12-01T10:00:30Z", completedAt = null, status = "in_progress", conclusion = null)))

            collect(github)
            collect(github)

            assertEquals(2, github.requestsTo("/attempts/").size)
            assertEquals(emptyList<String>(), cacheDir.list().orEmpty().toList())
            assertEquals(
                mapOf("conclusion" to null, "completedAt" to null, "queuedSeconds" to 30, "durationSeconds" to null),
                attemptsOf("spotless").single().filterKeys { it in setOf("conclusion", "completedAt", "queuedSeconds", "durationSeconds") },
            )
        }
    }

    @Test
    fun `should list one entry for each attempt given a run that was run again`() {
        FakeGitHub().use { github ->
            github.runsPage(page = 1, next = false, runs = listOf(run(104, attempt = 2)))
            github.jobs(runId = 104, attempt = 1, jobs = listOf(job(name = "lint", createdAt = "2026-12-01T10:00:00Z", startedAt = "2026-12-01T10:00:05Z", completedAt = "2026-12-01T10:01:05Z", conclusion = "failure")))
            github.jobs(runId = 104, attempt = 2, jobs = listOf(job(name = "lint", createdAt = "2026-12-01T11:00:00Z", startedAt = "2026-12-01T11:00:05Z", completedAt = "2026-12-01T11:01:05Z")))

            collect(github)

            assertEquals(listOf(1, 2), attemptsOf("lint").map { it["attempt"] })
            assertEquals(listOf("failure", "success"), attemptsOf("lint").map { it["conclusion"] })
            assertTrue(File(cacheDir, "104-1.json").isFile)
            assertTrue(File(cacheDir, "104-2.json").isFile)
        }
    }

    @Test
    fun `should list a job once given a later attempt that did not run it again`() {
        FakeGitHub().use { github ->
            github.runsPage(page = 1, next = false, runs = listOf(run(105, attempt = 2)))
            github.jobs(
                runId = 105,
                attempt = 1,
                jobs = listOf(
                    job(name = "lint", createdAt = "2026-12-01T10:00:00Z", startedAt = "2026-12-01T10:00:05Z", completedAt = "2026-12-01T10:01:05Z"),
                    job(name = "test", createdAt = "2026-12-01T10:00:00Z", startedAt = "2026-12-01T10:00:05Z", completedAt = "2026-12-01T10:02:05Z", conclusion = "failure"),
                ),
            )
            github.jobs(
                runId = 105,
                attempt = 2,
                jobs = listOf(
                    job(name = "lint", createdAt = "2026-12-01T11:00:00Z", startedAt = "2026-12-01T10:00:05Z", completedAt = "2026-12-01T10:01:05Z"),
                    job(name = "test", createdAt = "2026-12-01T11:00:00Z", startedAt = "2026-12-01T11:00:05Z", completedAt = "2026-12-01T11:02:05Z"),
                ),
            )

            collect(github)

            assertEquals(listOf(1), attemptsOf("lint").map { it["attempt"] })
            assertEquals(listOf(5), attemptsOf("lint").map { it["queuedSeconds"] })
            assertEquals(listOf(1, 2), attemptsOf("test").map { it["attempt"] })
        }
    }

    @Test
    fun `should list one entry for each job sorted by name given a run with two jobs`() {
        FakeGitHub().use { github ->
            github.runsPage(page = 1, next = false, runs = listOf(run(105)))
            github.jobs(
                runId = 105,
                attempt = 1,
                jobs = listOf(
                    job(name = "spotless", createdAt = "2026-12-01T10:00:00Z", startedAt = "2026-12-01T10:00:30Z", completedAt = "2026-12-01T10:02:00Z"),
                    job(name = "lint", createdAt = "2026-12-01T10:00:00Z", startedAt = "2026-12-01T10:00:05Z", completedAt = "2026-12-01T10:01:05Z"),
                ),
            )

            collect(github)

            assertEquals(listOf("lint", "spotless"), jobs().map { it["name"] })
        }
    }

    @Test
    fun `should list the jobs of every page given a run with a second page of jobs and a job that has not started`() {
        FakeGitHub().use { github ->
            github.runsPage(page = 1, next = false, runs = listOf(run(id = 106, status = "in_progress", conclusion = null)))
            github.jobsPage(runId = 106, attempt = 1, page = 1, next = true, jobs = listOf(job(name = "spotless", createdAt = "2026-12-01T10:00:00Z", startedAt = "2026-12-01T10:00:30Z", completedAt = "2026-12-01T10:02:00Z")))
            github.jobsPage(runId = 106, attempt = 1, page = 2, next = false, jobs = listOf(job(name = "e2e", createdAt = "2026-12-01T10:00:00Z", startedAt = null, completedAt = null, status = "queued", conclusion = null)))

            collect(github)

            assertEquals(listOf("e2e", "spotless"), jobs().map { it["name"] })
            assertEquals(2, github.requestsTo("/attempts/").size)
            assertEquals(
                mapOf("startedAt" to null, "completedAt" to null, "queuedSeconds" to null, "durationSeconds" to null),
                attemptsOf("e2e").single().filterKeys { it in setOf("startedAt", "completedAt", "queuedSeconds", "durationSeconds") },
            )
        }
    }

    @Test
    fun `should order the attempts of a job by the time of the job given runs listed newest first and a run that was run again later`() {
        FakeGitHub().use { github ->
            github.runsPage(page = 1, next = false, runs = listOf(run(202), run(201, attempt = 2)))
            github.jobs(runId = 202, attempt = 1, jobs = listOf(job(name = "lint", createdAt = "2026-12-02T10:00:00Z", startedAt = "2026-12-02T10:00:05Z", completedAt = "2026-12-02T10:01:05Z")))
            github.jobs(runId = 201, attempt = 1, jobs = listOf(job(name = "lint", createdAt = "2026-12-01T10:00:00Z", startedAt = "2026-12-01T10:00:05Z", completedAt = "2026-12-01T10:01:05Z", conclusion = "failure")))
            github.jobs(runId = 201, attempt = 2, jobs = listOf(job(name = "lint", createdAt = "2026-12-02T11:00:00Z", startedAt = "2026-12-02T11:00:05Z", completedAt = "2026-12-02T11:01:05Z")))

            collect(github)

            assertEquals(listOf(201 to 1, 202 to 1, 201 to 2), attemptsOf("lint").map { (it["runId"] as Number).toInt() to it["attempt"] })
        }
    }

    @Test
    fun `should fail naming both counts and the days given GitHub lists more runs than it returns`() {
        FakeGitHub().use { github ->
            github.runsPage(page = 1, next = false, runs = listOf(run(101)), total = 1500)

            assertFailsWith("1500", "returns 1", "days") { collect(github) }

            assertFalse(File(outputDir, "ci.json").exists())
        }
    }

    @Test
    fun `should fail naming the address given a response without the list of runs`() {
        FakeGitHub().use { github ->
            github.fail(pathPart = "/runs", status = 200, headers = emptyMap())

            assertFailsWith("/actions/workflows/ci.yml/runs", "workflow_runs") { collect(github) }

            assertFalse(File(outputDir, "ci.json").exists())
        }
    }

    @Test
    fun `should fail naming the attempt address given a response without the list of jobs`() {
        FakeGitHub().use { github ->
            github.runsPage(page = 1, next = false, runs = listOf(run(101)))
            github.respond("/repos/octo/app/actions/runs/101/attempts/1/jobs", "[]")

            assertFailsWith("/runs/101/attempts/1/jobs", "jobs") { collect(github) }

            assertEquals(emptyList<String>(), outputDir.list().orEmpty().toList())
        }
    }

    @Test
    fun `should fail and send no token to the other host given a next page on another host`() {
        FakeGitHub().use { github ->
            FakeGitHub().use { other ->
                github.respond(
                    path = RUNS_PATH,
                    body = """{ "workflow_runs": [] }""",
                    headers = mapOf("Link" to "<${other.url}$RUNS_PATH?page=2>; rel=\"next\""),
                )

                assertFailsWith(other.url, github.url) { collect(github) }

                assertEquals(emptyList<String>(), other.requests)
                assertEquals(emptySet<String>(), other.authorizations)
                assertFalse(File(outputDir, "ci.json").exists())
            }
        }
    }

    @Test
    fun `should fail with the path of the file given a cache entry without a created time`() {
        FakeGitHub().use { github ->
            github.runsPage(page = 1, next = false, runs = listOf(run(101)))
            File(cacheDir, "101-1.json").writeText("""[ { "name": "lint", "date": "2026-12-01", "runId": 101, "attempt": 1 } ]""")

            assertFailsWith(File(cacheDir, "101-1.json").path) { collect(github) }

            assertFalse(File(outputDir, "ci.json").exists())
        }
    }

    @Test
    fun `should fail with the path of the file given a cache entry without a job name`() {
        FakeGitHub().use { github ->
            github.runsPage(page = 1, next = false, runs = listOf(run(101)))
            File(cacheDir, "101-1.json").writeText(
                """[ { "createdAt": "2026-12-01T10:00:00Z", "date": "2026-12-01", "runId": 101, "attempt": 1 } ]""",
            )

            assertFailsWith(File(cacheDir, "101-1.json").path) { collect(github) }

            assertFalse(File(outputDir, "ci.json").exists())
        }
    }

    @Test
    fun `should fail with the status and the reset time and write no ci file given the rate limit is reached`() {
        listOf(429, 403).forEach { status ->
            FakeGitHub().use { github ->
                github.fail(pathPart = "/runs", status = status, headers = mapOf("x-ratelimit-reset" to "1796000000"))

                assertFailsWith("$status", "2026-11-30T00:53:20Z") { collect(github) }

                assertEquals(emptyList<String>(), outputDir.list().orEmpty().toList())
            }
        }
    }

    @Test
    fun `should fail with the status given the jobs of a run are rejected`() {
        FakeGitHub().use { github ->
            github.runsPage(page = 1, next = false, runs = listOf(run(101)))
            github.fail(pathPart = "/jobs", status = 429, headers = mapOf("x-ratelimit-reset" to "1796000000"))

            assertFailsWith("429", "2026-11-30T00:53:20Z") { collect(github) }

            assertEquals(emptyList<String>(), outputDir.list().orEmpty().toList())
            assertEquals(emptyList<String>(), cacheDir.list().orEmpty().toList())
        }
    }

    @Test
    fun `should fail with the status given the token is rejected`() {
        FakeGitHub().use { github ->
            github.fail(pathPart = "/runs", status = 401, headers = emptyMap())

            assertFailsWith("401") { collect(github) }

            assertFalse(File(outputDir, "ci.json").exists())
        }
    }

    @Test
    fun `should fail with the path of the file given a cache file that is not valid`() {
        FakeGitHub().use { github ->
            github.runsPage(page = 1, next = false, runs = listOf(run(101)))
            File(cacheDir, "101-1.json").writeText("[ {")

            assertFailsWith(File(cacheDir, "101-1.json").path) { collect(github) }

            assertFalse(File(outputDir, "ci.json").exists())
        }
    }

    @Test
    fun `should write an empty jobs list and make no request given no token`() {
        FakeGitHub().use { github ->
            collect(github, token = null)

            assertEquals(emptyList<Any?>(), jobs())
            assertEquals(emptyList<String>(), github.requests.toList())
        }
    }

    @Test
    fun `should write an empty jobs list and make no request given no repository`() {
        FakeGitHub().use { github ->
            collect(github, repository = null)

            assertEquals(emptyList<Any?>(), jobs())
            assertEquals(emptyList<String>(), github.requests.toList())
        }
    }

    @Test
    fun `should fail naming the field and write no cache file given a job whose name is a number`() {
        FakeGitHub().use { github ->
            github.runsPage(page = 1, next = false, runs = listOf(run(101)))
            github.jobs(
                runId = 101,
                attempt = 1,
                jobs = listOf("""{ "id": 1, "name": 17, "conclusion": "success", "created_at": "2026-11-01T10:00:00Z", "started_at": null, "completed_at": null }"""),
            )

            assertFailsWith("/runs/101/attempts/1/jobs", "name") { collect(github) }

            assertEquals(emptyList<String>(), cacheDir.list().orEmpty().toList())
        }
    }

    @Test
    fun `should write an empty jobs list and make no request given a token of narrow no-break spaces`() {
        FakeGitHub().use { github ->
            collect(github, token = "\u202F\u202F")

            assertEquals(emptyList<Any?>(), jobs())
            assertEquals(emptyList<String>(), github.requests.toList())
        }
    }

    private fun run(
        id: Int,
        attempt: Int = 1,
        status: String = "completed",
        conclusion: String? = "success",
        name: String? = null,
        headSha: String? = "sha-$id",
        headBranch: String? = "main",
        event: String? = "push",
    ): String {
        val fields = listOfNotNull(
            name?.let { "\"name\": \"$it\"" },
            headSha?.let { "\"head_sha\": \"$it\"" },
            headBranch?.let { "\"head_branch\": \"$it\"" },
            event?.let { "\"event\": \"$it\"" },
        )
        return """{ "id": $id, "run_attempt": $attempt, "status": "$status", "conclusion": ${conclusion.quoted()}${fields.joinToString("") { ", $it" }} }"""
    }

    private fun job(
        name: String,
        createdAt: String,
        startedAt: String?,
        completedAt: String?,
        status: String = "completed",
        conclusion: String? = "success",
    ) = """
        { "id": 1, "name": "$name", "status": "$status", "conclusion": ${conclusion.quoted()},
          "created_at": "$createdAt", "started_at": ${startedAt.quoted()}, "completed_at": ${completedAt.quoted()} }
    """.trimIndent()

    private fun String?.quoted() = this?.let { "\"$it\"" } ?: "null"

    private class FakeGitHub : AutoCloseable {
        private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        private val routes = Collections.synchronizedMap(linkedMapOf<String, (Map<String, String>) -> Reply>())
        private val recordedRequests = Collections.synchronizedList(mutableListOf<String>())
        private val recordedAuthorizations = Collections.synchronizedSet(linkedSetOf<String>())

        val requests: List<String> get() = recordedRequests.toList()
        val authorizations: Set<String> get() = recordedAuthorizations.toSet()
        val url: String get() = "http://127.0.0.1:${server.address.port}"

        init {
            server.createContext("/") { exchange ->
                val query = exchange.requestURI.rawQuery.orEmpty()
                val path = exchange.requestURI.path
                recordedRequests += path + if (query.isEmpty()) "" else "?" + URLDecoder.decode(query, Charsets.UTF_8)
                exchange.requestHeaders.getFirst("Authorization")?.let(recordedAuthorizations::add)
                val params = query.split("&").filter(String::isNotEmpty).associate {
                    URLDecoder.decode(it.substringBefore("="), Charsets.UTF_8) to URLDecoder.decode(it.substringAfter("=", ""), Charsets.UTF_8)
                }
                val reply = routes.entries.firstOrNull { path.endsWith(it.key) }?.value?.invoke(params) ?: Reply(status = 404, headers = emptyMap(), body = "{}")
                reply.headers.forEach { (name, value) -> exchange.responseHeaders.add(name, value) }
                val bytes = reply.body.toByteArray()
                exchange.sendResponseHeaders(reply.status, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            server.start()
        }

        fun requestsTo(part: String): List<String> = requests.filter { it.contains(part) }

        fun runsPage(page: Int, next: Boolean, runs: List<String> = emptyList(), total: Int? = null) =
            paged(path = RUNS_PATH, key = "workflow_runs", page = page, next = next, items = runs, total = total)

        fun jobsPage(runId: Int, attempt: Int, page: Int, next: Boolean, jobs: List<String>) =
            paged(
                path = "/repos/octo/app/actions/runs/$runId/attempts/$attempt/jobs",
                key = "jobs",
                page = page,
                next = next,
                items = jobs,
                total = null,
            )

        fun jobs(runId: Int, attempt: Int, jobs: List<String>) = jobsPage(runId = runId, attempt = attempt, page = 1, next = false, jobs = jobs)

        fun respond(path: String, body: String, headers: Map<String, String> = emptyMap()) {
            routes[path] = { Reply(status = 200, headers = headers, body = body) }
        }

        fun fail(pathPart: String, status: Int, headers: Map<String, String>) {
            routes[pathPart] = { Reply(status = status, headers = headers, body = """{ "message": "rejected" }""") }
        }

        private fun paged(path: String, key: String, page: Int, next: Boolean, items: List<String>, total: Int?) {
            val previous = routes[path]
            routes[path] = { params ->
                if ((params["page"] ?: "1").toInt() == page) {
                    val link = if (next) mapOf("Link" to "<$url$path?page=${page + 1}>; rel=\"next\"") else emptyMap()
                    val count = total?.let { """"total_count": $it, """ }.orEmpty()
                    Reply(status = 200, headers = link, body = """{ $count"$key": [ ${items.joinToString(",")} ] }""")
                } else {
                    previous?.invoke(params) ?: Reply(status = 404, headers = emptyMap(), body = "{}")
                }
            }
        }

        override fun close() = server.stop(0)
    }

    private class Reply(val status: Int, val headers: Map<String, String>, val body: String)

    private companion object {
        const val TOKEN = "fake-token-1234"
        const val RUNS_PATH = "/repos/octo/app/actions/workflows/ci.yml/runs"
        val RUN_KEYS = setOf("headSha", "headBranch", "event")
    }
}
