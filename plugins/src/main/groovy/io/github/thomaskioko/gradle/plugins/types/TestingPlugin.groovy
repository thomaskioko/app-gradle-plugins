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
package io.github.thomaskioko.gradle.plugins.types

import io.github.thomaskioko.gradle.plugins.setup.ModuleTypeSetup
import org.gradle.api.Plugin
import org.gradle.api.Project

/**
 * Sets up a testing module with one plugin.
 *
 * <p>The plugin fails on a module whose path does not end in {@code :testing}. It applies the
 * multiplatform plugin without the Android target, and adds the dependencies that the consumer names
 * in {@code scaffold.testing.api}, {@code scaffold.testing.implementation} and
 * {@code scaffold.testing.test}, and in the {@code scaffold-testing-*} bundles of its {@code libs}
 * catalog. When the file {@code ../api/build.gradle.kts} exists, it also adds the {@code api} module
 * next to this module to {@code commonMainApi}. The module still adds its own {@code scaffold {}}
 * calls and dependencies.</p>
 *
 * <h2>Usage</h2>
 * <pre>
 * plugins {
 *   id("io.github.thomaskioko.gradle.plugins.testing")
 * }
 * </pre>
 */
abstract class TestingPlugin implements Plugin<Project> {

    private static final String TYPE = 'testing'

    /**
     * Checks the module path, applies the multiplatform plugin without the Android target, adds the
     * defaults of the testing type, and adds the sibling api module when its build file exists.
     *
     * @param target the module the plugin is applied to.
     * @throws org.gradle.api.GradleException when the path of the module does not end in {@code :testing}.
     */
    @Override
    void apply(Project target) {
        ModuleTypeSetup.checkLayer(target, TYPE)
        ModuleTypeSetup.applyMultiplatformWithoutAndroid(target)
        ModuleTypeSetup.addDefaults(target, TYPE)
        ModuleTypeSetup.addSiblingApi(target)
    }
}
