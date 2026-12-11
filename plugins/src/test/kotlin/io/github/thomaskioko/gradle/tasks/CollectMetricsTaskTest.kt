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
import org.gradle.testfixtures.ProjectBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Instant

class CollectMetricsTaskTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val seriesDir by lazy { tempFolder.newFolder("series") }
    private val outputDir by lazy { tempFolder.newFolder("output") }

    private fun collect(seriesDirectory: File = seriesDir) {
        val project = ProjectBuilder.builder().withProjectDir(tempFolder.newFolder()).build()
        val task = project.tasks.register("collectMetrics", CollectMetricsTask::class.java).get()
        task.seriesDir.set(seriesDirectory)
        task.outputDir.set(outputDir)
        task.collect()
    }

    private fun writeSeries(path: String, json: String) {
        File(seriesDir, path).apply { parentFile.mkdirs() }.writeText(json)
    }

    private fun assertFailsNamingFile(path: String) {
        try {
            collect()
            fail("Expected the task to fail")
        } catch (expected: GradleException) {
            val file = File(seriesDir, path).path
            assertTrue(expected.message, expected.message.orEmpty().contains(file))
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun read(section: String): Map<String, Any?> =
        JsonSlurper().parse(File(outputDir, section)) as Map<String, Any?>

    @Suppress("UNCHECKED_CAST")
    private fun seriesOf(section: String): Map<String, Map<String, List<Map<String, Any?>>>> =
        read(section)["series"] as Map<String, Map<String, List<Map<String, Any?>>>>

    @Test
    fun `should list the values of each metric by date given a series with two entries`() {
        writeSeries(
            "performance/benchmarks.json",
            """
            [
              { "date": "2026-12-08", "commit": "bbb", "event": "schedule", "values": { "startupMs": 410, "jankPercent": 3 } },
              { "date": "2026-12-01", "commit": "aaa", "event": "schedule", "values": { "startupMs": 450 } }
            ]
            """.trimIndent(),
        )

        collect()

        val metrics = seriesOf("benchmarks.json").getValue("performance/benchmarks.json")
        assertEquals(
            listOf(
                mapOf("date" to "2026-12-01", "commit" to "aaa", "value" to 450),
                mapOf("date" to "2026-12-08", "commit" to "bbb", "value" to 410),
            ),
            metrics.getValue("startupMs"),
        )
        assertEquals(
            listOf(mapOf("date" to "2026-12-08", "commit" to "bbb", "value" to 3)),
            metrics.getValue("jankPercent"),
        )
    }

    @Test
    fun `should write an empty entry given a series file that does not exist`() {
        collect()

        assertEquals(
            mapOf("performance/benchmarks.json" to emptyMap<String, Any?>(), "performance/baseline-profile.json" to emptyMap<String, Any?>()),
            seriesOf("benchmarks.json"),
        )
        assertEquals(
            mapOf(
                "size/ios-framework.json" to emptyMap<String, Any?>(),
                "size/ios-modules.json" to emptyMap<String, Any?>(),
                "size/android.json" to emptyMap<String, Any?>(),
                "performance/r8.json" to emptyMap<String, Any?>(),
            ),
            seriesOf("size.json"),
        )
        assertEquals(mapOf("build-times/gradle-profiler.json" to emptyMap<String, Any?>()), seriesOf("build-times.json"))
    }

    @Test
    fun `should write an empty entry given a series folder that does not exist`() {
        collect(seriesDirectory = File(tempFolder.root, "missing"))

        assertEquals(mapOf("build-times/gradle-profiler.json" to emptyMap<String, Any?>()), seriesOf("build-times.json"))
    }

    @Test
    fun `should fail with the path of the file given a file that is not a list of entries`() {
        writeSeries("size/ios-modules.json", """{ "date": "2026-12-08" }""")

        assertFailsNamingFile("size/ios-modules.json")
    }

    @Test
    fun `should fail with the path of the file given a list element that is not an object`() {
        writeSeries("size/ios-modules.json", """[1, 2]""")

        assertFailsNamingFile("size/ios-modules.json")
    }

    @Test
    fun `should fail with the path of the file given a file that is not valid JSON`() {
        writeSeries("size/ios-modules.json", """[ { "date": """)

        assertFailsNamingFile("size/ios-modules.json")
    }

    @Test
    fun `should fail with the path of the file given an entry without values`() {
        writeSeries("size/ios-modules.json", """[ { "date": "2026-12-08", "commit": "aaa", "event": "push" } ]""")

        assertFailsNamingFile("size/ios-modules.json")
    }

    @Test
    fun `should fail with the path of the file given an entry without a date`() {
        writeSeries("size/ios-modules.json", """[ { "commit": "aaa", "event": "push", "values": { "bytes": 1 } } ]""")

        assertFailsNamingFile("size/ios-modules.json")
    }

    @Test
    fun `should fail with the path of the file given an entry with a date that is not a date`() {
        writeSeries("size/ios-modules.json", """[ { "date": "last week", "commit": "aaa", "event": "push", "values": { "bytes": 1 } } ]""")

        assertFailsNamingFile("size/ios-modules.json")
    }

    @Test
    fun `should fail with the path of the file given an entry without a commit`() {
        writeSeries("size/ios-modules.json", """[ { "date": "2026-12-08", "event": "push", "values": { "bytes": 1 } } ]""")

        assertFailsNamingFile("size/ios-modules.json")
    }

    @Test
    fun `should fail with the path of the file given a date followed by other characters`() {
        writeSeries(
            "size/ios-modules.json",
            """[ { "date": "2026-12-08garbage", "commit": "aaa", "event": "push", "values": { "bytes": 1 } } ]""",
        )

        assertFailsNamingFile("size/ios-modules.json")
    }

    @Test
    fun `should fail with the path of the file given content after the list`() {
        writeSeries("performance/benchmarks.json", """[ { "date": "2026-12-08", "commit": "aaa", "event": "push", "values": { "ms": 1 } } ] []""")

        assertFailsNamingFile("performance/benchmarks.json")
        assertEquals(emptyList<String>(), outputDir.list().orEmpty().toList())

        writeSeries("performance/benchmarks.json", "[]\u000c")

        assertFailsNamingFile("performance/benchmarks.json")
        assertEquals(emptyList<String>(), outputDir.list().orEmpty().toList())
    }

    @Test
    fun `should list the values given dates with a time and an offset`() {
        writeSeries(
            "size/ios-modules.json",
            """
            [
              { "date": "2026-12-08T10:00:00Z", "commit": "a", "event": "push", "values": { "bytes": 1 } },
              { "date": "2026-12-09T10:00:00+01:00", "commit": "b", "event": "push", "values": { "bytes": 2 } }
            ]
            """.trimIndent(),
        )

        collect()

        assertEquals(
            listOf(
                mapOf("date" to "2026-12-08T10:00:00Z", "commit" to "a", "value" to 1),
                mapOf("date" to "2026-12-09T10:00:00+01:00", "commit" to "b", "value" to 2),
            ),
            seriesOf("overview.json").getValue("size/ios-modules.json").getValue("bytes"),
        )
    }

    @Test
    fun `should write no section file given a series file that is not valid`() {
        writeSeries("performance/benchmarks.json", """[ { "date": "2026-12-08", "commit": "aaa", "event": "push", "values": { "ms": 1 } } ]""")
        writeSeries("size/ios-modules.json", "[1]")

        assertFailsNamingFile("size/ios-modules.json")

        assertEquals(emptyList<String>(), outputDir.list().orEmpty().toList())
    }

    @Test
    fun `should keep the latest value and the first value of the last 52 weeks given a long series`() {
        writeSeries(
            "size/ios-framework.json",
            """
            [
              { "date": "2025-01-01", "commit": "a", "event": "push", "values": { "bytes": 1 } },
              { "date": "2025-12-15", "commit": "b", "event": "push", "values": { "bytes": 2 } },
              { "date": "2026-06-01", "commit": "c", "event": "push", "values": { "bytes": 3 } },
              { "date": "2026-12-08", "commit": "d", "event": "push", "values": { "bytes": 4 } }
            ]
            """.trimIndent(),
        )

        collect()

        assertEquals(
            listOf(
                mapOf("date" to "2025-12-15", "commit" to "b", "value" to 2),
                mapOf("date" to "2026-12-08", "commit" to "d", "value" to 4),
            ),
            seriesOf("overview.json").getValue("size/ios-framework.json").getValue("bytes"),
        )
    }

    @Test
    fun `should list one value in the overview given a series with one entry`() {
        writeSeries(
            "build-times/gradle-profiler.json",
            """[ { "date": "2026-12-08", "commit": "a", "event": "schedule", "values": { "cleanBuildSeconds": 300 } } ]""",
        )

        collect()

        assertEquals(
            listOf(mapOf("date" to "2026-12-08", "commit" to "a", "value" to 300)),
            seriesOf("overview.json").getValue("build-times/gradle-profiler.json").getValue("cleanBuildSeconds"),
        )
    }

    @Test
    fun `should stamp each file with the time of the run given any series folder`() {
        val before = Instant.now()

        collect()

        val after = Instant.now()
        listOf("overview.json", "benchmarks.json", "size.json", "build-times.json", "ci.json").forEach { section ->
            val generated = Instant.parse(read(section)["generated"] as String)
            assertTrue("$section: $generated", !generated.isBefore(before) && !generated.isAfter(after))
        }
    }
}
