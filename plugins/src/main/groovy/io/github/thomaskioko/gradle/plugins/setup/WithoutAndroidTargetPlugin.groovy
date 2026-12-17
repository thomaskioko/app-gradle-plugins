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

import io.github.thomaskioko.gradle.plugins.extensions.InternalPluginApi
import org.gradle.api.Plugin
import org.gradle.api.Project

/**
 * Marks a module that applies the multiplatform plugin without its Android target.
 *
 * <p>The {@code api} and {@code testing} plugins apply this plugin before
 * {@link io.github.thomaskioko.gradle.plugins.KotlinMultiplatformPlugin}, which checks for it and
 * skips the Android target. The plugin does nothing else and has no id.</p>
 */
@InternalPluginApi
abstract class WithoutAndroidTargetPlugin implements Plugin<Project> {

    /**
     * Does nothing. The presence of the plugin is the mark.
     *
     * @param target the module the plugin is applied to.
     */
    @Override
    void apply(Project target) {
    }
}
