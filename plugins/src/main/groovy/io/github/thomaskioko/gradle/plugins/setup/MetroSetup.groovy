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

import dev.zacsweers.metro.gradle.MetroPluginExtension
import io.github.thomaskioko.gradle.plugins.utils.DependencyExtensionsKt
import io.github.thomaskioko.gradle.plugins.utils.VersionCatalogKt
import org.gradle.api.Project

/**
 * Wires Metro into a consumer module.
 */
final class MetroSetup {

    private MetroSetup() {
    }

    /**
     * Applies the Metro plugin, adds the Metro runtime to the implementation dependencies, and
     * turns off the generation of contribution providers.
     *
     * @param project the project that receives Metro.
     */
    static void setupMetro(Project project) {
        project.plugins.apply('dev.zacsweers.metro')

        DependencyExtensionsKt.addImplementationDependency(project, VersionCatalogKt.getDependency(project, 'metro-runtime'))

        project.extensions.configure(MetroPluginExtension, (MetroPluginExtension metro) -> {
            metro.generateContributionProviders.set(false) // Temporarily disable
        })
    }
}
