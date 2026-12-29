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
    fun `should print the next version and tag and change no file given a dry run release on main`() {
        val project = Fixtures.extract("app-only", tempFolder.newFolder("project"))
        val origin = tempFolder.newFolder("origin.git")
        git(origin, "init", "--bare", "-q", "-b", "main")
        File(project.rootDir, ".gitignore").writeText(".gradle/\n.kotlin/\nbuild/\n")
        git(project.rootDir, "init", "-q", "-b", "main")
        git(project.rootDir, "add", "-A")
        git(project.rootDir, "commit", "-q", "-m", "Add the fixture")
        git(project.rootDir, "tag", "v1.0.0")
        git(project.rootDir, "remote", "add", "origin", origin.absolutePath)
        git(project.rootDir, "push", "-q", "origin", "main", "--tags")
        val versionBefore = File(project.rootDir, "version.txt").readText()

        val result = project.runnerWithEnvironment(GIT_ENVIRONMENT, ":app:release", "-PdryRun").build()

        assertEquals(TaskOutcome.SUCCESS, result.task(":app:release")?.outcome)
        assertTrue(result.output, result.output.contains("Recent releases: v1.0.0"))
        assertTrue(result.output, result.output.contains("1.0.0 → 1.1.0"))
        assertTrue(result.output, result.output.contains("Tag: v1.1.0"))
        assertTrue(result.output, result.output.contains("Changelog preview:\n## 1.1.0 preview"))
        assertEquals(versionBefore, File(project.rootDir, "version.txt").readText())
        assertEquals("", gitOutput(project.rootDir, "status", "--porcelain"))
        assertEquals("v1.0.0", gitOutput(project.rootDir, "tag", "--list"))
    }

    private fun git(dir: File, vararg args: String) {
        gitOutput(dir, *args)
    }

    private fun gitOutput(dir: File, vararg args: String): String {
        val process = ProcessBuilder(listOf("git") + args)
            .directory(dir)
            .redirectErrorStream(true)
            .apply { environment().putAll(GIT_ENVIRONMENT) }
            .start()
        val output = process.inputStream.bufferedReader().readText().trim()
        assertEquals(output, 0, process.waitFor())
        return output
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

    @Test
    fun `should compile against the minor sdk version given a catalog with a minor version`() {
        val output = printCompileSdk("36.1")

        assertTrue(output, output.contains("compileSdk=36 minor=1"))
    }

    @Test
    fun `should compile against the major sdk version given a catalog with no minor version`() {
        val output = printCompileSdk("36")

        assertTrue(output, output.contains("compileSdk=36 minor=null"))
    }

    private fun printCompileSdk(version: String): String {
        val project = Fixtures.extract("app-only", tempFolder.newFolder("project"))
        val catalog = File(project.rootDir, "gradle/libs.versions.toml")
        catalog.writeText(catalog.readText().replace("android-compile = \"35\"", "android-compile = \"$version\""))
        File(project.rootDir, "app/build.gradle.kts").appendText(
            """

            extensions.getByType<com.android.build.api.variant.ApplicationAndroidComponentsExtension>().finalizeDsl {
                it.compileSdk { println("compileSdk=${'$'}{this.version?.apiLevel} minor=${'$'}{this.version?.minorApiLevel}") }
            }
            """.trimIndent(),
        )

        return project.runner(":app:help").build().output
    }

    private companion object {
        val GIT_ENVIRONMENT: Map<String, String> = mapOf(
            "GIT_CONFIG_GLOBAL" to "/dev/null",
            "GIT_CONFIG_NOSYSTEM" to "1",
            "GIT_AUTHOR_NAME" to "Fixture",
            "GIT_AUTHOR_EMAIL" to "fixture@example.com",
            "GIT_COMMITTER_NAME" to "Fixture",
            "GIT_COMMITTER_EMAIL" to "fixture@example.com",
        )
    }
}
