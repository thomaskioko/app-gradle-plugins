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

import groovy.json.JsonSlurper
import org.gradle.testkit.runner.TaskOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class MetricsFunctionalTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `should write the four section files given the collectMetrics task runs`() {
        val project = Fixtures.extract("metrics", tempFolder.newFolder("project"))

        val result = project.runner("collectMetrics").build()

        assertEquals(TaskOutcome.SUCCESS, result.task(":collectMetrics")?.outcome)
        listOf("overview.json", "benchmarks.json", "size.json", "build-times.json").forEach { section ->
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

    private fun FixtureProject.section(name: String): File = rootDir.resolve("build/metrics-site/data/$name")

    @Suppress("UNCHECKED_CAST")
    private fun FixtureProject.series(name: String): Map<String, Map<String, List<Map<String, Any?>>>> =
        (JsonSlurper().parse(section(name)) as Map<String, Any?>).getValue("series")
            as Map<String, Map<String, List<Map<String, Any?>>>>
}
