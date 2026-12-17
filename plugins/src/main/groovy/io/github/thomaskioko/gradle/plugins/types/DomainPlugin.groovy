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
 * Sets up a domain module with one plugin.
 *
 * <p>The plugin fails on a module whose path does not start with {@code :domain}. It applies the
 * multiplatform plugin, calls {@code scaffold { useMetro() }}, and adds the dependencies that the
 * consumer names in {@code scaffold.domain.api}, {@code scaffold.domain.implementation} and
 * {@code scaffold.domain.test}, and in the {@code scaffold-domain-*} bundles of its {@code libs}
 * catalog. The module still adds its own {@code scaffold {}} calls and dependencies.</p>
 *
 * <h2>Usage</h2>
 * <pre>
 * plugins {
 *   id("io.github.thomaskioko.gradle.plugins.domain")
 * }
 * </pre>
 */
abstract class DomainPlugin implements Plugin<Project> {

    private static final String TYPE = 'domain'

    /**
     * Checks the module path, applies the multiplatform plugin, and adds the defaults of the domain
     * type.
     *
     * @param target the module the plugin is applied to.
     * @throws org.gradle.api.GradleException when the path of the module does not start with {@code :domain}.
     */
    @Override
    void apply(Project target) {
        ModuleTypeSetup.checkGroup(target, TYPE)
        target.pluginManager.apply(KotlinMultiplatformPlugin)
        target.extensions.getByType(BaseExtension).useMetro()
        ModuleTypeSetup.addDefaults(target, TYPE)
    }
}
