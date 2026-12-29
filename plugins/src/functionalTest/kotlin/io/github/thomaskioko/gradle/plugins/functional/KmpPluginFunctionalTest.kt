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

class KmpPluginFunctionalTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `applying multiplatform plugin configures jvm and ios targets`() {
        val project = Fixtures.extract("kmp-android-ios", tempFolder.newFolder("project"))

        val result = project.runner(":feature:help", "--task", ":feature:compileKotlinJvm").build()

        assertEquals(TaskOutcome.SUCCESS, result.task(":feature:help")?.outcome)
    }

    @Test
    fun `applying multiplatform plugin wires variant test tasks into ciTest`() {
        val project = Fixtures.extract("kmp-android-ios", tempFolder.newFolder("project"))

        val result = project.runner("help", "--task", "ciTest").build()

        assertEquals(TaskOutcome.SUCCESS, result.task(":help")?.outcome)
    }

    @Test
    fun `applying multiplatform plugin wires ios test tasks into iosTest`() {
        val project = Fixtures.extract("kmp-android-ios", tempFolder.newFolder("project"))

        val result = project.runner("help", "--task", "iosTest").build()

        assertEquals(TaskOutcome.SUCCESS, result.task(":help")?.outcome)
    }

    @Test
    fun `applying multiplatform plugin wires android host tests into linuxTest`() {
        val project = Fixtures.extract("kmp-android-ios", tempFolder.newFolder("project"))

        val result = project.runner("linuxTest", "--dry-run").build()

        assertTrue(
            "linuxTest should depend on :feature:testAndroidHostTest, got:\n${result.output}",
            result.output.contains(":feature:testAndroidHostTest"),
        )
    }

    @Test
    fun `applying multiplatform plugin wires jvm tests into linuxTest`() {
        val project = Fixtures.extract("kmp-android-ios", tempFolder.newFolder("project"))

        val result = project.runner("linuxTest", "--dry-run").build()

        assertTrue(
            "linuxTest should depend on :feature:jvmTest, got:\n${result.output}",
            result.output.contains(":feature:jvmTest"),
        )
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
        val project = Fixtures.extract("kmp-android-ios", tempFolder.newFolder("project"))
        val catalog = File(project.rootDir, "gradle/libs.versions.toml")
        catalog.writeText(catalog.readText().replace("android-compile = \"35\"", "android-compile = \"$version\""))
        File(project.rootDir, "feature/build.gradle.kts").appendText(
            """

            extensions.getByType<com.android.build.api.variant.KotlinMultiplatformAndroidComponentsExtension>().finalizeDsl {
                it.compileSdk { println("compileSdk=${'$'}{this.version?.apiLevel} minor=${'$'}{this.version?.minorApiLevel}") }
            }
            """.trimIndent(),
        )

        return project.runner(":feature:help").build().output
    }
}
