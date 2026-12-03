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

import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BaselineProfilePluginFunctionalTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `should turn on core library desugaring given the catalog declares the desugar library in a full build`() {
        val output = printBenchmarkSettings(debugOnly = false)

        assertTrue(output, output.contains("desugaringEnabled=true"))
        assertTrue(output, output.contains("desugarDependencies=[desugar_jdk_libs]"))
    }

    @Test
    fun `should turn on core library desugaring given the catalog declares the desugar library in a debug only build`() {
        val output = printBenchmarkSettings(debugOnly = true)

        assertTrue(output, output.contains("desugaringEnabled=true"))
        assertTrue(output, output.contains("desugarDependencies=[desugar_jdk_libs]"))
    }

    @Test
    fun `should leave core library desugaring off given the catalog has no desugar library`() {
        val output = printBenchmarkSettings(debugOnly = false, catalogHasDesugarLibrary = false)

        assertTrue(output, output.contains("desugaringEnabled=false"))
        assertTrue(output, output.contains("desugarDependencies=[]"))
    }

    @Test
    fun `should suppress the emulator errors of the benchmark given a full build`() {
        val output = printBenchmarkSettings(debugOnly = false)

        assertTrue(output, output.contains("suppressErrors=EMULATOR"))
    }

    @Test
    fun `should suppress the emulator errors of the benchmark given a debug only build`() {
        val output = printBenchmarkSettings(debugOnly = true)

        assertTrue(output, output.contains("suppressErrors=EMULATOR"))
    }

    private fun printBenchmarkSettings(debugOnly: Boolean, catalogHasDesugarLibrary: Boolean = true): String {
        val project = Fixtures.extract("benchmark-module", tempFolder.newFolder("project"))

        if (!catalogHasDesugarLibrary) {
            val catalog = project.rootDir.resolve("gradle/libs.versions.toml")
            catalog.writeText(catalog.readLines().filterNot { it.startsWith("android-desugarJdkLibs") }.joinToString("\n"))
        }

        return project.runner(":benchmark:printBenchmarkSettings", "-Papp.debugOnly=$debugOnly").build().output
    }
}
