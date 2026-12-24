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

import com.squareup.kotlinpoet.ClassName
import org.gradle.api.GradleException
import org.gradle.testfixtures.ProjectBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MokoResourceGeneratorTaskTest {

    private fun createTask(): MokoResourceGeneratorTask {
        val project = ProjectBuilder.builder().build()
        return project.tasks.register("generateMokoStrings", MokoResourceGeneratorTask::class.java).get()
    }

    private fun loadResource(path: String): String =
        javaClass.classLoader.getResource(path)!!.readText()

    private fun loadResourceFile(path: String): File =
        File(javaClass.classLoader.getResource(path)!!.toURI())

    private fun mokoSources(): List<File> =
        loadResourceFile("moko-generator/src").listFiles()!!.toList()

    @Test
    fun `toPascalCase converts snake_case to PascalCase`() {
        val task = createTask()
        assertEquals("ButtonErrorRetry", task.toPascalCase("button_error_retry"))
        assertEquals("AppName", task.toPascalCase("app_name"))
        assertEquals("CdShowPoster", task.toPascalCase("cd_show_poster"))
    }

    @Test
    fun `should read sorted string and plural keys given accessors split across batch files`() {
        val task = createTask()

        val (stringKeys, pluralKeys) = task.readKeys(mokoSources())

        assertEquals(
            listOf("app_name", "button_error_retry", "label_discover_trending_today"),
            stringKeys,
        )
        assertEquals(listOf("episode_count", "season_count"), pluralKeys)
    }

    @Test
    fun `should read the key without backticks given a Kotlin keyword accessor`() {
        val task = createTask()
        val source = File.createTempFile("MokoKeywords", ".kt").apply {
            deleteOnExit()
            writeText(
                "public expect val MR.strings.`in`: StringResource\n" +
                    "public expect val MR.strings.app_name: StringResource\n" +
                    "public expect val MR.plurals.`object`: PluralsResource\n",
            )
        }

        val (stringKeys, pluralKeys) = task.readKeys(listOf(source))

        assertEquals(listOf("app_name", "in"), stringKeys)
        assertEquals(listOf("object"), pluralKeys)
    }

    @Test
    fun `should read the key given a wrapped declaration and a non ASCII key`() {
        val task = createTask()
        val source = File.createTempFile("MokoWrapped", ".kt").apply {
            deleteOnExit()
            writeText(
                "public expect val MR.strings.notification_permission_reminder_after_finishing_the_first_episode:\n" +
                    "    StringResource\n" +
                    "public expect val MR.strings.caf\u00e9: StringResource\n" +
                    "public expect val MR.strings.cafe: StringResource\n",
            )
        }

        val (stringKeys, _) = task.readKeys(listOf(source))

        assertEquals(
            listOf("cafe", "caf\u00e9", "notification_permission_reminder_after_finishing_the_first_episode"),
            stringKeys,
        )
    }

    @Test
    fun `should read the key given a bare key with a combining mark`() {
        val task = createTask()
        val source = File.createTempFile("MokoCombining", ".kt").apply {
            deleteOnExit()
            writeText("public expect val MR.strings.cafe\u0301_name: StringResource\n")
        }

        val (stringKeys, _) = task.readKeys(listOf(source))

        assertEquals(listOf("cafe\u0301_name"), stringKeys)
    }

    @Test
    fun `should sort keys by code point given a key above U+FFFF`() {
        val task = createTask()
        val source = File.createTempFile("MokoSupplementary", ".kt").apply {
            deleteOnExit()
            writeText(
                "public expect val MR.strings.`\uD83D\uDD14`: StringResource\n" +
                    "public expect val MR.strings.`\uFFFD`: StringResource\n",
            )
        }

        val (stringKeys, _) = task.readKeys(listOf(source))

        assertEquals(listOf("\uFFFD", "\uD83D\uDD14"), stringKeys)
    }

    @Test
    fun `should write the object and the accessor in backticks given a backticked key that is not a plain identifier`() {
        val task = createTask()
        val packageName = "com.thomaskioko.tvmaniac.i18n"
        val source = File.createTempFile("MokoDigit", ".kt").apply {
            deleteOnExit()
            writeText("public expect val MR.strings.`2fa_enabled`: StringResource\n")
        }
        val (stringKeys, _) = task.readKeys(listOf(source))

        val text = task.stringResourceKeyFileSpec(packageName, stringKeys, ClassName(packageName, "MR")).toString()

        assertTrue(
            text,
            text.contains("public data object `2faEnabled` : StringResourceKey(lazy { MR.strings.`2fa_enabled` })"),
        )
    }

    @Test
    fun `should write the object and the accessor in backticks given a key with a combining mark`() {
        val task = createTask()
        val packageName = "com.thomaskioko.tvmaniac.i18n"
        val source = File.createTempFile("MokoMark", ".kt").apply {
            deleteOnExit()
            writeText("public expect val MR.strings.cafe\u0301_name: StringResource\n")
        }
        val (stringKeys, _) = task.readKeys(listOf(source))

        val text = task.stringResourceKeyFileSpec(packageName, stringKeys, ClassName(packageName, "MR")).toString()

        assertTrue(
            text,
            text.contains("public data object `Cafe\u0301Name` : StringResourceKey(lazy { MR.strings.`cafe\u0301_name` })"),
        )
    }

    @Test
    fun `should write the accessor in backticks given a plural key with a combining mark`() {
        val task = createTask()
        val packageName = "com.thomaskioko.tvmaniac.i18n"

        val text = task.pluralsResourceKeyFileSpec(packageName, listOf("cafe\u0301_count"), ClassName(packageName, "MR")).toString()

        assertTrue(
            text,
            text.contains("public data object `Cafe\u0301Count` : PluralsResourceKey(lazy { MR.plurals.`cafe\u0301_count` })"),
        )
    }

    @Test
    fun `should keep the whole name on one line given a string key with spaces that passes 100 columns`() {
        val task = createTask()
        val packageName = "com.thomaskioko.tvmaniac.i18n"
        val key = "turn on two factor authentication for this account"
        val source = File.createTempFile("MokoSpaces", ".kt").apply {
            deleteOnExit()
            writeText("public expect val MR.strings.`$key`: StringResource\n")
        }
        val (stringKeys, _) = task.readKeys(listOf(source))

        val text = task.stringResourceKeyFileSpec(packageName, stringKeys, ClassName(packageName, "MR")).toString()

        val declaration = "public data object `Turn on two factor authentication for this account` : " +
            "StringResourceKey(lazy { MR.strings.`$key` })"
        assertTrue(declaration, declaration.length > 100)
        assertTrue(text, text.lines().any { it.trim() == declaration })
    }

    @Test
    fun `should keep the whole name on one line given a plural key with spaces that passes 100 columns`() {
        val task = createTask()
        val packageName = "com.thomaskioko.tvmaniac.i18n"
        val key = "number of episodes left to watch in this season"

        val text = task.pluralsResourceKeyFileSpec(packageName, listOf(key), ClassName(packageName, "MR")).toString()

        val declaration = "public data object `Number of episodes left to watch in this season` : " +
            "PluralsResourceKey(lazy { MR.plurals.`$key` })"
        assertTrue(declaration, declaration.length > 100)
        assertTrue(text, text.lines().any { it.trim() == declaration })
    }

    @Test
    fun `should fail naming the key given a key that cannot be a Kotlin name`() {
        val task = createTask()
        val packageName = "com.thomaskioko.tvmaniac.i18n"

        listOf("a.b", "a/b", "a[b", "two\nlines", "_").forEach { key ->
            val failure = assertThrows(GradleException::class.java) {
                task.stringResourceKeyFileSpec(packageName, listOf("app_name", key), ClassName(packageName, "MR"))
            }

            assertTrue(failure.message!!, failure.message!!.contains(key))
        }
    }

    @Test
    fun `should fail naming every shared object name given string keys with the same object names`() {
        val message = generateFailureMessage(strings = listOf("aB", "a_b", "cD", "c_d"))

        assertTrue(message, message.contains("'aB', 'a_b' (AB), 'cD', 'c_d' (CD)"))
    }

    @Test
    fun `should fail naming the shared object name given plural keys with the same object name`() {
        val message = generateFailureMessage(strings = listOf("app_name"), plurals = listOf("`2fa__count`", "`2fa_count`"))

        assertTrue(message, message.contains("'2fa__count', '2fa_count' (2faCount)"))
    }

    private fun generateFailureMessage(strings: List<String>, plurals: List<String> = emptyList()): String {
        val task = createTask()
        val sourceDir = File(task.project.projectDir, "moko").apply { mkdirs() }
        val accessors = strings.map { "public expect val MR.strings.$it: StringResource" } +
            plurals.map { "public expect val MR.plurals.$it: PluralsResource" }
        File(sourceDir, "MR.kt").writeText(accessors.joinToString("\n"))
        val outputDir = File(task.project.layout.buildDirectory.get().asFile, "resource-keys").apply { mkdirs() }
        val earlierFile = File(outputDir, "StringResourceKey.kt").apply { writeText("earlier") }
        task.mokoGeneratedDir.set(sourceDir)
        task.commonMainOutput.set(outputDir)

        val failure = assertThrows(GradleException::class.java) { task.generate() }

        assertEquals(listOf(earlierFile), outputDir.walk().filter { it.isFile }.toList())
        assertEquals("earlier", earlierFile.readText())
        return failure.message!!
    }

    @Test
    fun `stringResourceKeyFileSpec matches expected output`() {
        val task = createTask()
        val packageName = "com.thomaskioko.tvmaniac.i18n"
        val mrClass = ClassName(packageName, "MR")
        val (stringKeys, _) = task.readKeys(mokoSources())

        val fileSpec = task.stringResourceKeyFileSpec(packageName, stringKeys, mrClass)

        val expected = loadResource("moko-generator/expected/StringResourceKey.kt")
        assertEquals(expected, fileSpec.toString())
    }

    @Test
    fun `pluralsResourceKeyFileSpec matches expected output`() {
        val task = createTask()
        val packageName = "com.thomaskioko.tvmaniac.i18n"
        val mrClass = ClassName(packageName, "MR")
        val (_, pluralKeys) = task.readKeys(mokoSources())

        val fileSpec = task.pluralsResourceKeyFileSpec(packageName, pluralKeys, mrClass)

        val expected = loadResource("moko-generator/expected/PluralsResourceKey.kt")
        assertEquals(expected, fileSpec.toString())
    }

    @Test
    fun `generate writes both resource key files`() {
        val task = createTask()
        val outputDir = File(task.project.layout.buildDirectory.get().asFile, "resource-keys")
        task.mokoGeneratedDir.set(loadResourceFile("moko-generator/src"))
        task.commonMainOutput.set(outputDir)

        task.generate()

        val packagePath = File(outputDir, "com/thomaskioko/tvmaniac/i18n")
        assertEquals(
            loadResource("moko-generator/expected/StringResourceKey.kt"),
            File(packagePath, "StringResourceKey.kt").readText(),
        )
        assertEquals(
            loadResource("moko-generator/expected/PluralsResourceKey.kt"),
            File(packagePath, "PluralsResourceKey.kt").readText(),
        )
    }
}
