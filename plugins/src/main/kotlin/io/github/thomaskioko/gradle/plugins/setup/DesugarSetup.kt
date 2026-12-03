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
import io.github.thomaskioko.gradle.plugins.utils.addIfNotNull
import io.github.thomaskioko.gradle.plugins.utils.getDependencyOrNull
import org.gradle.api.Project

/**
 * Turns on core library desugaring in [compileOptions] and adds the `android-desugarJdkLibs` library
 * of the version catalog to `coreLibraryDesugaring`. Leaves desugaring off when the catalog has no
 * such library.
 *
 * @param compileOptions The `compileOptions` block of the Android extension to change.
 */
internal fun Project.configureCoreLibraryDesugaring(compileOptions: CompileOptions) {
    val desugarLibrary = getDependencyOrNull("android-desugarJdkLibs")

    compileOptions.isCoreLibraryDesugaringEnabled = desugarLibrary != null
    dependencies.addIfNotNull("coreLibraryDesugaring", desugarLibrary)
}
