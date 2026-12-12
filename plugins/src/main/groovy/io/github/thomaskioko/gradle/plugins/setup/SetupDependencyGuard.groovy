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

import com.dropbox.gradle.plugins.dependencyguard.DependencyGuardPluginExtension
import org.gradle.api.Project

/**
 * Wires Dependency Guard into a consumer module.
 */
final class SetupDependencyGuard {

    private SetupDependencyGuard() {
    }

    /**
     * Applies the Dependency Guard plugin and guards each of the given configurations.
     *
     * @param project the project that receives Dependency Guard.
     * @param configurations the names of the configurations whose dependency set is guarded.
     */
    static void setupDependencyGuard(Project project, String... configurations) {
        Objects.requireNonNull(configurations, 'configurations')
        project.plugins.apply('com.dropbox.dependency-guard')
        project.extensions.configure(DependencyGuardPluginExtension, (DependencyGuardPluginExtension guard) -> {
            for (String configuration : configurations) {
                guard.configuration(configuration)
            }
        })
    }
}
