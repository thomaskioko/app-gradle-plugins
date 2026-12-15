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

import org.gradle.testfixtures.ProjectBuilder
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class CopyMokoResourceBundlesTaskTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun klib(name: String, vararg entries: Pair<String, String?>): File {
        val file = tempFolder.newFile(name)
        ZipOutputStream(file.outputStream()).use { zip ->
            entries.forEach { (path, content) ->
                zip.putNextEntry(ZipEntry(path))
                content?.let { zip.write(it.toByteArray()) }
                zip.closeEntry()
            }
        }
        return file
    }

    private fun copy(vararg klibs: File): File {
        val project = ProjectBuilder.builder().build()
        val outputDir = tempFolder.newFolder("output")
        val tempDir = tempFolder.newFolder("temp")

        CopyMokoResourceBundlesTask.copyBundles(project.files(*klibs), outputDir, tempDir, project.logger)

        return outputDir
    }

    @Test
    fun `should copy each bundle given a packed klib with resources`() {
        val packed = klib(
            "strings.klib",
            "default/resources/" to null,
            "default/resources/one.bundle/" to null,
            "default/resources/one.bundle/Info.txt" to "one",
            "default/resources/notes.txt" to "notes",
            "default/other.txt" to "other",
        )

        val output = copy(packed)

        assertEquals(listOf("one.bundle"), output.list()!!.toList())
        assertEquals("one", output.resolve("one.bundle/Info.txt").readText())
    }

    @Test
    fun `should copy only the bundles given an unpacked klib folder with other files`() {
        val unpacked = tempFolder.newFolder("unpacked")
        unpacked.resolve("default/resources/two.bundle").mkdirs()
        unpacked.resolve("default/resources/two.bundle/Info.txt").writeText("two")
        unpacked.resolve("default/resources/readme.txt").writeText("readme")

        val output = copy(unpacked)

        assertEquals(listOf("two.bundle"), output.list()!!.toList())
        assertEquals("two", output.resolve("two.bundle/Info.txt").readText())
    }

    @Test
    fun `should leave the output empty given a klib without resources and a missing file`() {
        val empty = klib("empty.klib", "default/ir/file.txt" to "ir")

        val output = copy(empty, tempFolder.root.resolve("missing.klib"))

        assertEquals(emptyList<String>(), output.list()!!.toList())
    }

    @Test
    fun `should overwrite the bundle files given a bundle already in the output`() {
        val packed = klib("strings.klib", "default/resources/one.bundle/Info.txt" to "new")
        val project = ProjectBuilder.builder().build()
        val outputDir = tempFolder.newFolder("output")
        outputDir.resolve("one.bundle").mkdirs()
        outputDir.resolve("one.bundle/Info.txt").writeText("old")

        CopyMokoResourceBundlesTask.copyBundles(project.files(packed), outputDir, tempFolder.newFolder("temp"), project.logger)

        assertEquals("new", outputDir.resolve("one.bundle/Info.txt").readText())
    }

    @Test
    fun `should skip a klib given an earlier klib whose extraction creates it`() {
        val outer = klib("outer.klib", "default/resources/later.klib" to "not a zip")
        val later = tempFolder.root.resolve("temp/outer/later.klib")

        val output = copy(outer, later)

        assertEquals(emptyList<String>(), output.list()!!.toList())
    }
}
