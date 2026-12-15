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

class ScaffoldDslFunctionalTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `should run each scaffold block with its receiver given a Kotlin build script`() {
        val project = Fixtures.extract("scaffold-dsl", tempFolder.newFolder("project"))

        val result = project.runner(":feature:help", ":library:help").build()

        assertEquals(TaskOutcome.SUCCESS, result.task(":feature:help")?.outcome)
        assertEquals(TaskOutcome.SUCCESS, result.task(":library:help")?.outcome)
        listOf(
            "fixture-android-block",
            "fixture-lint-block",
            "fixture-xcframework-target:iosArm64",
            "fixture-xcframework-target:iosSimulatorArm64",
            "fixture-native-target:iosArm64",
            "fixture-native-target:iosSimulatorArm64",
            "fixture-library-block:com.example.fixture.library",
        ).forEach { marker ->
            assertTrue("Expected '$marker' in the build output, got:\n${result.output}", result.output.contains(marker))
        }
    }
}
