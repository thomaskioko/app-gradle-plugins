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
package io.github.thomaskioko.gradle.plugins.extensions

import org.gradle.api.file.RegularFileProperty

/**
 * Configures the {@code resource generator} plugin.
 *
 * <h2>Usage</h2>
 * <pre>
 * resourceGenerator {
 *   swiftKeysFile.set(isolated.rootProject.projectDirectory.file("ios/Packages/Kit/Sources/Kit/StringKeys.swift"))
 * }
 * </pre>
 */
abstract class ResourceGeneratorExtension {

    /**
     * The Swift file that {@code generateSwiftStringKeys} writes. It is the default of the
     * {@code swiftKeysFile} of that task. When the task's own {@code swiftKeysFile} is not set, the
     * task is skipped, writes no file, does not depend on {@code generateMRcommonMain}, and
     * {@code generateMRcommonMain} does not run it.
     */
    abstract RegularFileProperty getSwiftKeysFile()
}
