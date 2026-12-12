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

import kotlin.text.StringsKt
import org.gradle.api.Project
import org.gradle.api.file.Directory
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.testing.Test

/**
 * Settings shared by every test task of the project suite.
 */
final class TestSetup {

    private TestSetup() {
    }

    /**
     * Writes the HTML and JUnit XML reports of the test task into a folder of the root project that
     * is named after the project path, sets the number of parallel forks, adds the JVM arguments
     * that the test libraries need, and points Robolectric at its dependency repository.
     *
     * <p>The number of parallel forks is the {@code test.maxParallelForks} system property when it
     * holds an integer, and half of the available processors, at least one, otherwise.</p>
     *
     * @param test the test task to configure.
     */
    static void setupTests(Test test) {
        Project project = test.project
        Provider<String> projectNameProvider = project.provider(() -> {
            return project.path
                .replace('projects', '')
                .replaceFirst(':', '')
                .replace(':', '/')
        })

        Directory rootDirectory = project.isolated.rootProject.projectDirectory
        test.reports.html.outputLocation.set(
            rootDirectory.dir(projectNameProvider.map((String name) -> 'build/reports/tests/' + name)),
        )
        test.reports.junitXml.outputLocation.set(
            rootDirectory.dir(projectNameProvider.map((String name) -> 'build/reports/tests/' + name)),
        )

        Integer defaultForks = defaultMaxParallelForks()
        Provider<Integer> maxParallelForks = project.providers.systemProperty('test.maxParallelForks')
            .map((String value) -> {
                Integer parsed = StringsKt.toIntOrNull(value)
                return parsed != null ? parsed : defaultForks
            })
            .orElse(defaultForks)
        test.maxParallelForks = maxParallelForks.get()

        test.jvmArgs(
            '--add-opens=java.base/java.lang=ALL-UNNAMED',
            '--add-opens=java.base/java.util=ALL-UNNAMED',
            '--add-opens=java.base/java.io=ALL-UNNAMED',
            '--add-opens=java.base/java.net=ALL-UNNAMED',
            '--add-opens=java.base/java.security=ALL-UNNAMED',
            '--add-opens=java.base/java.text=ALL-UNNAMED',
            '--add-opens=java.base/jdk.internal.access=ALL-UNNAMED',
            '--add-opens=java.desktop/java.awt.font=ALL-UNNAMED',
            '--add-opens=jdk.compiler/com.sun.tools.javac.api=ALL-UNNAMED',
        )

        test.systemProperty('robolectric.dependency.repo.url', 'https://maven-central.storage-download.googleapis.com/maven2')
    }

    private static Integer defaultMaxParallelForks() {
        return Math.max(Math.floorDiv(Runtime.getRuntime().availableProcessors(), 2), 1)
    }
}
