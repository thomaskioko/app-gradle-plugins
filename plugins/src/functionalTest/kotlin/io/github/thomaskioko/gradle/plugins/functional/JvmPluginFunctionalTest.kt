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

class JvmPluginFunctionalTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `applying jvm plugin registers aggregate ciTest task`() {
        val project = Fixtures.extract("jvm-library", tempFolder.newFolder("project"))

        val result = project.runner("help", "--task", "ciTest").build()

        assertEquals(TaskOutcome.SUCCESS, result.task(":help")?.outcome)
    }

    @Test
    fun `applying jvm plugin registers test task linked into ciTest`() {
        val project = Fixtures.extract("jvm-library", tempFolder.newFolder("project"))

        val result = project.runner("help", "--task", "test").build()

        assertEquals(TaskOutcome.SUCCESS, result.task(":help")?.outcome)
    }

    @Test
    fun `applying jvm plugin configures spotlessCheck task from base plugin`() {
        val project = Fixtures.extract("jvm-library", tempFolder.newFolder("project"))

        val result = project.runner("help", "--task", "spotlessCheck").build()

        assertEquals(TaskOutcome.SUCCESS, result.task(":help")?.outcome)
    }

    @Test
    fun `applying jvm plugin opens java base packages to test tasks`() {
        val project = Fixtures.extract("jvm-library", tempFolder.newFolder("project"))
        File(project.rootDir, "build.gradle.kts").appendText(
            """

            tasks.register("printTestJvmArgs") {
                val jvmArgs = tasks.named<Test>("test").map { it.jvmArgs }
                doLast { println(jvmArgs.get().joinToString(",")) }
            }
            """.trimIndent(),
        )

        val result = project.runner("printTestJvmArgs").build()

        assertTrue(result.output.contains("--add-opens=java.base/java.io=ALL-UNNAMED"))
    }

    @Test
    fun `applying jvm plugin sets the robolectric download server on test tasks`() {
        val project = Fixtures.extract("jvm-library", tempFolder.newFolder("project"))
        File(project.rootDir, "build.gradle.kts").appendText(
            """

            tasks.register("printRobolectricServer") {
                val server = tasks.named<Test>("test").map { it.systemProperties["robolectric.dependency.repo.url"] }
                doLast { println("robolectricServer=" + server.get()) }
            }
            """.trimIndent(),
        )

        val output = project.runner("printRobolectricServer").build().output

        assertTrue(output.contains("robolectricServer=https://maven-central.storage-download.googleapis.com/maven2"))
    }
}
