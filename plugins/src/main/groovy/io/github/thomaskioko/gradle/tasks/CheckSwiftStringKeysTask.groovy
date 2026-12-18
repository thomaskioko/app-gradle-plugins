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

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * Gradle task that fails when the Swift file of the string keys is missing or differs from the text
 * that {@code generateSwiftStringKeys} writes. The resource generator plugin registers it as
 * {@code checkSwiftStringKeys}, and {@code check} depends on it. The plugin skips it when no Swift
 * file is set, so a later run with a file set never counts as up to date.
 *
 * <p>The task is up to date when neither the Swift file nor the {@code MR} sources changed since a
 * passing run.</p>
 */
@DisableCachingByDefault(because = 'Has no output to cache')
abstract class CheckSwiftStringKeysTask extends DefaultTask {

    /**
     * Creates the task and makes it up to date after a passing run.
     */
    CheckSwiftStringKeysTask() {
        description = 'Checks that the Swift StringKey and PluralKey enums match the Moko resources'
        group = 'verification'
        outputs.upToDateWhen { true }
    }

    /**
     * The folder with the {@code MR} sources that Moko Resources generates.
     *
     * @return the source folder property.
     */
    @InputFiles
    @PathSensitive(PathSensitivity.RELATIVE)
    abstract DirectoryProperty getMokoGeneratedDir()

    /**
     * The Swift file to check. The plugin skips the task when it is not set. A file that does not exist
     * is an input too, so creating it runs the task again.
     *
     * @return the Swift file property.
     */
    @InputFiles
    @Optional
    @PathSensitive(PathSensitivity.NONE)
    abstract RegularFileProperty getSwiftKeysFile()

    /**
     * Fails when the Swift file is missing or differs from the text that the generate task writes.
     */
    @TaskAction
    void check() {
        File file = swiftKeysFile.get().asFile
        String expected = SwiftStringKeys.textFor(mokoGeneratedDir.get().asFile)
        if (!file.isFile() || file.getText('UTF-8') != expected) {
            throw new GradleException(
                "${file.absolutePath} is out of date with the Moko strings. ".toString() +
                    "Run ${SwiftStringKeys.GENERATE_TASK_NAME} and commit the result.".toString(),
            )
        }
    }
}
