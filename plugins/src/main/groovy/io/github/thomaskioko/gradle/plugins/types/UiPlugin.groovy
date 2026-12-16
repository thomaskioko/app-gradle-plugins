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

import io.github.thomaskioko.gradle.plugins.AndroidPlugin
import io.github.thomaskioko.gradle.plugins.extensions.AndroidExtension
import io.github.thomaskioko.gradle.plugins.extensions.BaseExtension
import io.github.thomaskioko.gradle.plugins.setup.ModuleTypeSetup
import org.gradle.api.Plugin
import org.gradle.api.Project

/**
 * Sets up a ui module with one plugin.
 *
 * <p>The plugin fails on a module whose path does not end in {@code :ui}. It applies the Android
 * plugin, calls {@code scaffold { useCodegen() }} and {@code scaffold { android { useCompose();
 * useRoborazzi() } }}, and adds the dependencies that the consumer names in
 * {@code scaffold.ui.api}, {@code scaffold.ui.implementation} and {@code scaffold.ui.test}, and in
 * the {@code scaffold-ui-*} bundles of its {@code libs} catalog. They go to the {@code api},
 * {@code implementation} and {@code testImplementation} configurations. The implementation and test
 * defaults, and Robolectric, are kept out of the unused and the runtime-only advice of the
 * dependency analysis, because some ui modules use no test tags, no previews or no tests. Each
 * exclusion applies to the whole module, so an api default that is also excluded is not checked
 * either. The module still adds its own {@code scaffold {}} calls and dependencies.</p>
 *
 * <h2>Usage</h2>
 * <pre>
 * plugins {
 *   id("io.github.thomaskioko.gradle.plugins.ui")
 * }
 * </pre>
 */
abstract class UiPlugin implements Plugin<Project> {

    private static final String TYPE = 'ui'

    /**
     * Checks the module path, applies the Android plugin, adds the defaults of the ui type, and keeps
     * the implementation and test defaults, and Robolectric, out of the unused and the runtime-only
     * advice.
     *
     * @param target the module the plugin is applied to.
     * @throws org.gradle.api.GradleException when the path of the module does not end in {@code :ui}.
     */
    @Override
    void apply(Project target) {
        ModuleTypeSetup.checkLayer(target, TYPE)
        target.pluginManager.apply(AndroidPlugin)
        BaseExtension scaffold = target.extensions.getByType(BaseExtension)
        scaffold.useCodegen()
        scaffold.android { AndroidExtension android ->
            android.useCompose()
            android.useRoborazzi()
        }
        ModuleTypeSetup.addDefaults(target, TYPE)
        ModuleTypeSetup.excludeFromUnusedReport(target, TYPE, ['implementation', 'test'], ['robolectric'])
    }
}
