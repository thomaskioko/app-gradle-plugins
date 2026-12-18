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
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * Gradle task that writes the Swift {@code StringKey} and {@code PluralKey} enums from the
 * {@code MR} sources that Moko Resources generates. The resource generator plugin registers it as
 * {@code generateSwiftStringKeys}. The plugin skips it when no Swift file is set, and runs it after
 * each {@code generateMRcommonMain} when one is set.
 *
 * <p>The task writes into the source tree and is not wired into compilation: Swift packages
 * compile before the Gradle build phase of an app, so the file is checked in. The task is up to
 * date when neither the {@code MR} sources nor the Swift file changed since its last run.</p>
 */
@DisableCachingByDefault(because = 'Writes into the source tree of the repository')
abstract class GenerateSwiftStringKeysTask extends DefaultTask {

    /**
     * Creates the task and sets its description and group.
     */
    GenerateSwiftStringKeysTask() {
        description = 'Generates the Swift StringKey and PluralKey enums from the Moko resources'
        group = 'build'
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
     * The Swift file to write. The plugin skips the task when it is not set.
     *
     * @return the Swift file property.
     */
    @OutputFile
    @Optional
    abstract RegularFileProperty getSwiftKeysFile()

    /**
     * Reads the keys from the {@code MR} sources and writes the Swift file.
     */
    @TaskAction
    void generate() {
        File file = swiftKeysFile.get().asFile
        file.parentFile.mkdirs()
        file.setText(SwiftStringKeys.textFor(mokoGeneratedDir.get().asFile), 'UTF-8')
    }
}
