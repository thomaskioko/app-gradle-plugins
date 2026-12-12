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

import io.github.thomaskioko.gradle.plugins.utils.DependencyExtensionsKt
import io.github.thomaskioko.gradle.plugins.utils.VersionCatalogKt
import org.gradle.api.Project

/**
 * Wires the navigation codegen into a consumer module.
 */
final class CodegenSetup {

    private CodegenSetup() {
    }

    /**
     * Applies Metro when absent, applies KSP, adds the codegen annotations to the implementation
     * dependencies, and registers the codegen processor against the {@code commonMain} metadata run.
     *
     * @param project the project that receives the codegen.
     */
    static void setupCodegen(Project project) {
        // Codegen relies on Metro's annotation processing; ensure Metro is configured first.
        if (!project.plugins.hasPlugin('dev.zacsweers.metro')) {
            MetroSetup.setupMetro(project)
        }

        KspSetup.setupKsp(project)
        DependencyExtensionsKt.addImplementationDependency(project, VersionCatalogKt.getDependency(project, 'codegen-annotations'))
        DependencyExtensionsKt.addKspDependencyForCommonMain(project, VersionCatalogKt.getDependency(project, 'codegen-processor'))
    }
}
