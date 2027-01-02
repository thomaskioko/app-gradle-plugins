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
package io.github.thomaskioko.gradle.plugins.utils

import org.gradle.testfixtures.ProjectBuilder
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class VersionCatalogTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `should read the file where it is given an absolute path`() {
        val project = ProjectBuilder.builder().withProjectDir(tempFolder.newFolder("project")).build()
        val file = tempFolder.newFile("version.txt").apply { writeText("VERSION = 1.2.3\n") }

        assertEquals(mapOf("VERSION" to "1.2.3"), VersionCatalog.parseKeyValueFile(project, file.absolutePath))
    }
}
