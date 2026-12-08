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
package io.github.thomaskioko.gradle.plugins.functional

import com.sun.net.httpserver.HttpServer
import groovy.json.JsonSlurper
import org.gradle.testkit.runner.BuildResult
import org.gradle.testkit.runner.TaskOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

class MetricsFunctionalTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `should write the five output files given the collectMetrics task runs`() {
        val project = Fixtures.extract("metrics", tempFolder.newFolder("project"))

        val result = project.runner("collectMetrics").build()

        assertEquals(TaskOutcome.SUCCESS, result.task(":collectMetrics")?.outcome)
        listOf("overview.json", "benchmarks.json", "size.json", "build-times.json", "ci.json").forEach { section ->
            assertTrue("Expected $section", project.section(section).isFile)
        }
    }

    @Test
    fun `should list the values of a series file and leave a missing series file empty given a folder with some of the series`() {
        val project = Fixtures.extract("metrics", tempFolder.newFolder("project"))

        project.runner("collectMetrics").build()

        val series = project.series("benchmarks.json")
        assertEquals(
            listOf(
                mapOf("date" to "2026-12-01", "commit" to "aaa", "value" to 450),
                mapOf("date" to "2026-12-08", "commit" to "bbb", "value" to 410),
            ),
            series.getValue("performance/benchmarks.json").getValue("startupMs"),
        )
        assertEquals(emptyMap<String, Any?>(), series.getValue("performance/baseline-profile.json"))
        assertEquals(emptyMap<String, Any?>(), project.series("build-times.json").getValue("build-times/gradle-profiler.json"))
    }

    @Test
    fun `should write empty series given the series folder does not exist`() {
        val project = Fixtures.extract("metrics", tempFolder.newFolder("project"))
        project.rootDir.resolve("metrics-branch").deleteRecursively()

        val result = project.runner("collectMetrics").build()

        assertEquals(TaskOutcome.SUCCESS, result.task(":collectMetrics")?.outcome)
        assertEquals(emptyMap<String, Any?>(), project.series("size.json").getValue("size/ios-framework.json"))
    }

    @Test
    fun `should read the series from the default folder given no seriesDir is set`() {
        val project = Fixtures.extract("metrics", tempFolder.newFolder("project"))
        project.rootDir.resolve("build.gradle.kts").writeText(
            """
            plugins {
                id("io.github.thomaskioko.gradle.plugins.metrics")
            }
            """.trimIndent(),
        )
        val fixtureSeries = project.rootDir.resolve("metrics-branch")
        fixtureSeries.copyRecursively(project.rootDir.resolve("build/metrics-branch"))
        fixtureSeries.deleteRecursively()

        project.runner("collectMetrics").build()

        assertEquals(
            listOf(mapOf("date" to "2026-12-08", "commit" to "bbb", "value" to 41000000)),
            project.series("size.json").getValue("size/ios-framework.json").getValue("bytes"),
        )
    }

    @Test
    fun `should reuse the configuration cache given a second run`() {
        val project = Fixtures.extract("metrics", tempFolder.newFolder("project"))

        project.runner("collectMetrics").build()
        val result = project.runner("collectMetrics").build()

        assertTrue(result.output, result.output.contains("Reusing configuration cache"))
        assertEquals(TaskOutcome.SUCCESS, result.task(":collectMetrics")?.outcome)
    }

    @Test
    fun `should fail naming the root project given the plugin is applied to a subproject`() {
        val project = Fixtures.extract("metrics", tempFolder.newFolder("project"))
        File(project.rootDir, "settings.gradle.kts").appendText("\ninclude(\":app\")\n")
        File(project.rootDir, "app").mkdirs()
        File(project.rootDir, "app/build.gradle.kts").writeText(
            """
            plugins {
                id("io.github.thomaskioko.gradle.plugins.metrics")
            }
            """.trimIndent(),
        )

        val result = project.runner("help").buildAndFail()

        assertTrue(result.output, result.output.contains("applies to the root project only"))
    }

    @Test
    fun `should write ci json with no jobs and one warning given no token`() {
        val project = Fixtures.extract("metrics", tempFolder.newFolder("project"))
        project.useCi()

        val result = project.runnerWithEnvironment(NO_TOKEN, "collectMetrics").build()

        assertEquals(TaskOutcome.SUCCESS, result.task(":collectMetrics")?.outcome)
        assertEquals(emptyList<Any?>(), project.ciJobs())
        assertEquals(1, result.output.split(NO_TOKEN_WARNING).size - 1)
    }

    @Test
    fun `should write the jobs and keep the token out of the output given a token`() {
        val project = Fixtures.extract("metrics", tempFolder.newFolder("project"))
        project.useCi()

        val (result, github) = project.collectFrom(FakeGitHubApi(), "--info")

        assertEquals(setOf("Bearer $TOKEN"), github.authorizations)
        assertEquals(listOf("spotless"), project.ciJobs().map { it["name"] })
        assertFalse(result.output, result.output.contains(TOKEN))
        val written = project.rootDir.resolve("build/metrics-site/data").walkTopDown() +
            project.rootDir.resolve(".metrics-cache").walkTopDown()
        written.filter(File::isFile).forEach { file ->
            assertFalse(file.path, file.readText().contains(TOKEN))
        }
    }

    @Test
    fun `should ask for the ci workflow of the main branch of the last year and cache it in the default folder given only a repository`() {
        val project = Fixtures.extract("metrics", tempFolder.newFolder("project"))
        project.useCi()

        val before = LocalDate.now(ZoneOffset.UTC)
        val (_, github) = project.collectFrom(FakeGitHubApi())
        val after = LocalDate.now(ZoneOffset.UTC)

        github.assertRunListRequest(path = "/repos/octo/app/actions/workflows/ci.yml/runs", branch = "main", days = 365, before = before, after = after)
        assertTrue(project.rootDir.resolve(".metrics-cache/ci/7-1.json").isFile)
    }

    @Test
    fun `should use the workflow branch days and cache folder given the values are set`() {
        val project = Fixtures.extract("metrics", tempFolder.newFolder("project"))
        project.useCi(
            """
            workflow.set("build.yml")
            branch.set("release")
            days.set(30)
            cacheDir.set(layout.projectDirectory.dir("cache/ci-times"))
            """.trimIndent(),
        )

        val before = LocalDate.now(ZoneOffset.UTC)
        val (_, github) = project.collectFrom(FakeGitHubApi())
        val after = LocalDate.now(ZoneOffset.UTC)

        github.assertRunListRequest(path = "/repos/octo/app/actions/workflows/build.yml/runs", branch = "release", days = 30, before = before, after = after)
        assertTrue(project.rootDir.resolve("cache/ci-times/7-1.json").isFile)
        assertFalse(project.rootDir.resolve(".metrics-cache").exists())
    }

    private fun FakeGitHubApi.assertRunListRequest(path: String, branch: String, days: Int, before: LocalDate, after: LocalDate) {
        val request = requests.first { it.startsWith(path) }
        val created = Regex("""created=([^&]*)""").find(request)?.groupValues?.get(1)
        assertTrue(request, request.contains("branch=$branch"))
        assertTrue(request, created in setOf(before, after).map { ">=${it.minusDays(days.toLong())}" })
    }

    private fun FixtureProject.collectFrom(github: FakeGitHubApi, vararg args: String): Pair<BuildResult, FakeGitHubApi> =
        github.use {
            runnerWithEnvironment(
                mapOf("GITHUB_TOKEN" to TOKEN, "GITHUB_API_URL" to github.url),
                "collectMetrics",
                *args,
            ).build() to github
        }

    private class FakeGitHubApi : AutoCloseable {
        private val recordedRequests = Collections.synchronizedList(mutableListOf<String>())
        private val recordedAuthorizations = Collections.synchronizedSet(linkedSetOf<String>())
        private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)

        val requests: List<String> get() = recordedRequests.toList()
        val authorizations: Set<String> get() = recordedAuthorizations.toSet()
        val url: String get() = "http://127.0.0.1:${server.address.port}"

        init {
            server.createContext("/") { exchange ->
                recordedRequests += URLDecoder.decode(exchange.requestURI.toString(), Charsets.UTF_8)
                exchange.requestHeaders.getFirst("Authorization")?.let(recordedAuthorizations::add)
                val body = if (exchange.requestURI.path.endsWith("/jobs")) JOBS else RUNS
                val bytes = body.toByteArray()
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            server.start()
        }

        override fun close() = server.stop(0)
    }

    private fun FixtureProject.useCi(options: String = "") {
        rootDir.resolve("build.gradle.kts").appendText(
            "\nmetrics {\n    ci {\n        repository.set(\"octo/app\")\n" +
                options.lines().filter(String::isNotBlank).joinToString("") { "        $it\n" } +
                "    }\n}\n",
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun FixtureProject.ciJobs(): List<Map<String, Any?>> =
        (JsonSlurper().parse(section("ci.json")) as Map<String, Any?>).getValue("jobs") as List<Map<String, Any?>>

    private fun FixtureProject.section(name: String): File = rootDir.resolve("build/metrics-site/data/$name")

    @Suppress("UNCHECKED_CAST")
    private fun FixtureProject.series(name: String): Map<String, Map<String, List<Map<String, Any?>>>> =
        (JsonSlurper().parse(section(name)) as Map<String, Any?>).getValue("series")
            as Map<String, Map<String, List<Map<String, Any?>>>>

    private companion object {
        const val TOKEN = "ghp_fake_token_for_the_functional_test"
        const val NO_TOKEN_WARNING = "The GITHUB_TOKEN environment variable is not set"
        val NO_TOKEN = mapOf<String, String?>("GITHUB_TOKEN" to null, "GITHUB_API_URL" to null)
        const val RUNS = """{ "workflow_runs": [ { "id": 7, "run_attempt": 1, "status": "completed", "conclusion": "success" } ] }"""
        const val JOBS = """{ "jobs": [ { "name": "spotless", "conclusion": "success", "created_at": "2026-12-01T10:00:00Z",
            "started_at": "2026-12-01T10:00:30Z", "completed_at": "2026-12-01T10:02:00Z" } ] }"""
    }
}
