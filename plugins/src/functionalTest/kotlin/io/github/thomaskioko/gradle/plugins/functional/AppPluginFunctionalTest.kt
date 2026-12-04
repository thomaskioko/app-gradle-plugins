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

import org.gradle.testkit.runner.TaskOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AppPluginFunctionalTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `applying app plugin registers bumpVersion task on the app subproject`() {
        val project = Fixtures.extract("app-only", tempFolder.newFolder("project"))

        val result = project.runner(":app:help", "--task", ":app:bumpVersion").build()

        assertEquals(TaskOutcome.SUCCESS, result.task(":app:help")?.outcome)
    }

    @Test
    fun `applying app plugin registers release task on the app subproject`() {
        val project = Fixtures.extract("app-only", tempFolder.newFolder("project"))

        val result = project.runner(":app:help", "--task", ":app:release").build()

        assertEquals(TaskOutcome.SUCCESS, result.task(":app:help")?.outcome)
    }

    @Test
    fun `running bumpVersion rewrites the version file`() {
        val project = Fixtures.extract("app-only", tempFolder.newFolder("project"))

        val result = project.runner(":app:bumpVersion").build()

        assertEquals(TaskOutcome.SUCCESS, result.task(":app:bumpVersion")?.outcome)
        val versionFile = project.rootDir.resolve("version.txt").readText()
        assertTrue(versionFile, versionFile.contains("VERSION_NUMBER = 1.1.0"))
        assertTrue(versionFile, versionFile.contains("BUILD_NUMBER = 10100000"))
    }

    @Test
    fun `applying app plugin wires android variant test tasks into ciTest`() {
        val project = Fixtures.extract("app-only", tempFolder.newFolder("project"))

        val result = project.runner("help", "--task", "ciTest").build()

        assertEquals(TaskOutcome.SUCCESS, result.task(":help")?.outcome)
    }

    @Test
    fun `applying app plugin sets the robolectric download server on unit test tasks`() {
        val project = Fixtures.extract("app-only", tempFolder.newFolder("project"))
        val versionCatalog = File(project.rootDir, "gradle/libs.versions.toml")
        versionCatalog.writeText(
            versionCatalog.readText().replace(
                "java-toolchain = \"25\"",
                "java-toolchain = \"${Runtime.version().feature()}\"",
            ),
        )
        File(project.rootDir, "app/build.gradle.kts").appendText(
            """

            tasks.register("printRobolectricServer") {
                val server = tasks.named<Test>("testDebugUnitTest").map { it.systemProperties["robolectric.dependency.repo.url"] }
                doLast { println("robolectricServer=" + server.get()) }
            }
            """.trimIndent(),
        )

        val output = project
            .runner(":app:printRobolectricServer", "-Dorg.gradle.java.installations.auto-detect=false")
            .build()
            .output

        assertTrue(output.contains("robolectricServer=https://maven-central.storage-download.googleapis.com/maven2"))
    }
}
