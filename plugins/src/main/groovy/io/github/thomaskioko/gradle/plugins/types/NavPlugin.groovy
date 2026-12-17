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

import io.github.thomaskioko.gradle.plugins.KotlinMultiplatformPlugin
import io.github.thomaskioko.gradle.plugins.extensions.BaseExtension
import io.github.thomaskioko.gradle.plugins.setup.ModuleTypeSetup
import org.gradle.api.Plugin
import org.gradle.api.Project

/**
 * Sets up a nav module with one plugin.
 *
 * <p>The plugin fails on a module whose path does not end in {@code :nav}. It applies the
 * multiplatform plugin, calls {@code scaffold { useSerialization() }}, and adds the dependencies that
 * the consumer names in {@code scaffold.nav.api}, {@code scaffold.nav.implementation} and
 * {@code scaffold.nav.test}, and in the {@code scaffold-nav-*} bundles of its {@code libs} catalog.
 * The module still adds its own {@code scaffold {}} calls and dependencies.</p>
 *
 * <h2>Usage</h2>
 * <pre>
 * plugins {
 *   id("io.github.thomaskioko.gradle.plugins.nav")
 * }
 * </pre>
 */
abstract class NavPlugin implements Plugin<Project> {

    private static final String TYPE = 'nav'

    /**
     * Checks the module path, applies the multiplatform plugin, and adds the defaults of the nav type.
     *
     * @param target the module the plugin is applied to.
     * @throws org.gradle.api.GradleException when the path of the module does not end in {@code :nav}.
     */
    @Override
    void apply(Project target) {
        ModuleTypeSetup.checkLayer(target, TYPE)
        target.pluginManager.apply(KotlinMultiplatformPlugin)
        target.extensions.getByType(BaseExtension).useSerialization()
        ModuleTypeSetup.addDefaults(target, TYPE)
    }
}
