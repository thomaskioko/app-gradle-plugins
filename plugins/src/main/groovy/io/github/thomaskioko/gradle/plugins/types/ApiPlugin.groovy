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
 * Sets up an api module with one plugin.
 *
 * <p>The plugin fails on a module whose path does not end in {@code :api}. It applies the
 * multiplatform plugin without the Android target, so the module builds the JVM and iOS targets, and
 * adds the dependencies that the consumer names in {@code scaffold.api.api},
 * {@code scaffold.api.implementation} and {@code scaffold.api.test}, and in the
 * {@code scaffold-api-*} bundles of its {@code libs} catalog. A module that has an Android target
 * can still depend on the module. The module still adds its own {@code scaffold {}} calls and
 * dependencies.</p>
 *
 * <h2>Usage</h2>
 * <pre>
 * plugins {
 *   id("io.github.thomaskioko.gradle.plugins.api")
 * }
 * </pre>
 */
abstract class ApiPlugin implements Plugin<Project> {

    private static final String TYPE = 'api'

    /**
     * Checks the module path, applies the multiplatform plugin without the Android target, and adds
     * the defaults of the api type.
     *
     * @param target the module the plugin is applied to.
     * @throws org.gradle.api.GradleException when the path of the module does not end in {@code :api}.
     */
    @Override
    void apply(Project target) {
        ModuleTypeSetup.checkLayer(target, TYPE)
        ModuleTypeSetup.applyMultiplatformWithoutAndroid(target)
        ModuleTypeSetup.addDefaults(target, TYPE)
    }
}
