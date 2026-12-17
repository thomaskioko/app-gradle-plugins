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

class AndroidTargetSpikeFunctionalTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `should resolve the android compile classpath given a dependency with a jvm and ios target and no android target`() {
        val project = Fixtures.extract("android-target-spike", tempFolder.newFolder("project"))

        val build = project.runner(":consumer:resolveAndroidCompileClasspath").build()

        assertTrue("Expected the jvm jar of the producer on the classpath, got:\n${build.output}", build.output.contains("producer-jvm.jar"))
    }

    @Test
    fun `should resolve the jvm jar of an api module given an android target that depends on it`() {
        val project = Fixtures.extract("android-target-spike", tempFolder.newFolder("project"))

        val build = project.runner(":consumer:resolveAndroidCompileClasspath").build()

        assertTrue("Expected the jvm jar of the api module on the classpath, got:\n${build.output}", build.output.contains("api-jvm.jar"))
    }

    @Test
    fun `should compile a class that uses the dependency given an android target and a dependency with no android target`() {
        val project = Fixtures.extract("android-target-spike", tempFolder.newFolder("project"))

        val build = project.runner(":consumer:compileAndroidMain").build()

        assertEquals(TaskOutcome.SUCCESS, build.task(":consumer:compileAndroidMain")?.outcome)
    }
}
