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
package io.github.thomaskioko.gradle.plugins.setup

import org.gradle.api.logging.Logging
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files

class PreviewLinkSetupTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val logger = Logging.getLogger(PreviewLinkSetupTest::class.java)

    @Test
    fun `should link the framework and copy its bundles given a derived data folder with a scheme name`() {
        val derivedData = File(tempFolder.root, "tv-maniac-abcdef")
        val framework = framework(derivedData, "Build/Products/Debug-iphonesimulator")
        val bundles = bundles("new text")
        val previews = File(derivedData, "Build/Intermediates.noindex/Previews/iphonesimulator/tv-maniac/Products/Debug-iphonesimulator")
        File(previews, "strings.bundle").mkdirs()
        File(previews, "strings.bundle/old.txt").writeText("old")

        repeat(2) { PreviewLinkSetup.link(framework, bundles, null, logger) }

        assertEquals(framework.toPath(), Files.readSymbolicLink(File(previews, "Shared.framework").toPath()))
        assertEquals(listOf("text.txt"), File(previews, "strings.bundle").list()?.toList())
        assertEquals("new text", File(previews, "strings.bundle/text.txt").readText())
        assertEquals(setOf("Shared.framework", "strings.bundle"), previews.list()?.toSet())
    }

    @Test
    fun `should use the given scheme name given a derived data folder without one`() {
        val derivedData = File(tempFolder.root, "dd")
        val framework = framework(derivedData, "Build/Products/Debug-iphonesimulator")

        PreviewLinkSetup.link(framework, bundles("text"), "my-app", logger)

        val previews = File(derivedData, "Build/Intermediates.noindex/Previews/iphonesimulator/my-app/Products/Debug-iphonesimulator")
        assertEquals(framework.toPath(), Files.readSymbolicLink(File(previews, "Shared.framework").toPath()))
    }

    @Test
    fun `should link nothing given another folder layout or no scheme name`() {
        val frameworks = listOf(
            framework(File(tempFolder.root, "app-one"), "Build/Products/Debug"),
            framework(File(tempFolder.root, "app-two"), "ArchiveIntermediates/app/BuildProductsPath/Release-iphonesimulator"),
            framework(File(tempFolder.root, "three"), "Build/Products/Debug-iphonesimulator"),
        )

        frameworks.forEach { PreviewLinkSetup.link(it, bundles("text"), null, logger) }

        assertFalse(tempFolder.root.walkTopDown().any { it.name == "Previews" })
    }

    @Test
    fun `should replace a folder and keep the target of a link given both at the preview paths`() {
        val derivedData = File(tempFolder.root, "my-app-abcdef")
        val framework = framework(derivedData, "Build/Products/Debug-iphonesimulator")
        val previews = File(derivedData, "Build/Intermediates.noindex/Previews/iphonesimulator/my-app/Products/Debug-iphonesimulator")
        File(previews, "Shared.framework").mkdirs()
        File(previews, "Shared.framework/Shared").writeText("old copy")
        val kept = tempFolder.newFolder("kept").resolve("text.txt").apply { writeText("kept") }
        Files.createSymbolicLink(File(previews, "strings.bundle").toPath(), kept.parentFile.toPath())

        PreviewLinkSetup.link(framework, bundles("text"), null, logger)

        assertEquals(framework.toPath(), Files.readSymbolicLink(File(previews, "Shared.framework").toPath()))
        assertEquals("kept", kept.readText())
        assertEquals("text", File(previews, "strings.bundle/text.txt").readText())
    }

    private fun framework(derivedData: File, products: String): File =
        File(derivedData, "$products/Shared.framework").apply { mkdirs() }

    private fun bundles(text: String): File {
        val folder = File(tempFolder.root, "linked")
        File(folder, "strings.bundle").mkdirs()
        File(folder, "strings.bundle/text.txt").writeText(text)
        File(folder, "Shared.framework").mkdirs()
        return folder
    }
}
