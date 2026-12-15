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

import com.android.build.api.dsl.CompileOptions
import io.github.thomaskioko.gradle.plugins.utils.VersionCatalogKt
import org.gradle.api.Project
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.provider.Provider

/**
 * Core library desugaring for Android modules.
 */
final class DesugarSetup {

    private DesugarSetup() {
    }

    /**
     * Turns on core library desugaring in {@code compileOptions} and adds the
     * {@code android-desugarJdkLibs} library of the version catalog to
     * {@code coreLibraryDesugaring}. Leaves desugaring off when the catalog has no such library.
     *
     * @param project the project whose version catalog and dependencies are used.
     * @param compileOptions the {@code compileOptions} block of the Android extension to change.
     */
    static void configureCoreLibraryDesugaring(Project project, CompileOptions compileOptions) {
        Provider<MinimalExternalModuleDependency> desugarLibrary = VersionCatalogKt.getDependencyOrNull(project, 'android-desugarJdkLibs')

        compileOptions.coreLibraryDesugaringEnabled = desugarLibrary != null
        VersionCatalogKt.addIfNotNull(project.dependencies, 'coreLibraryDesugaring', desugarLibrary)
    }
}
