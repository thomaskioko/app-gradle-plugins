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
package io.github.thomaskioko.gradle.plugins.utils

import io.github.thomaskioko.gradle.plugins.properties.ScaffoldProperties
import org.gradle.api.Project
import org.gradle.api.provider.Provider

/**
 * Readers for the Gradle properties of a project.
 */
final class GradlePropertiesExtensions {

    private GradlePropertiesExtensions() {
    }

    /**
     * Retrieves a string property from the project's Gradle properties.
     *
     * @param project the project whose Gradle properties are read.
     * @param name the name of the property.
     * @return a provider of the property value, without a value when the property is not set.
     */
    static Provider<String> stringProperty(Project project, String name) {
        return project.providers.gradleProperty(name)
    }

    /**
     * Retrieves a boolean property from the project's properties.
     *
     * @param project the project whose Gradle properties are read.
     * @param name the name of the property.
     * @param defaultValue the value used when the property is not set.
     * @return a provider of the property value.
     */
    static Provider<Boolean> booleanProperty(Project project, String name, boolean defaultValue) {
        return stringProperty(project, name)
            .map((String value) -> Boolean.valueOf(Boolean.parseBoolean(value)))
            .orElse(Boolean.valueOf(defaultValue))
    }

    /**
     * Checks if debug-only build optimizations should be enabled.
     *
     * @param project the project whose properties are read.
     * @return {@code true} when the {@code app.debugOnly} property is on.
     */
    static boolean isDebugOnlyBuild(Project project) {
        return ScaffoldProperties.scaffoldProperties(project).debugOnly.get()
    }

    /**
     * Checks if iOS targets should be enabled in KMP compilation.
     *
     * @param project the project whose properties are read.
     * @return {@code true} when iOS is enabled, or when the build is not debug only.
     */
    static boolean isIosDebugBuildEnabled(Project project) {
        ScaffoldProperties properties = ScaffoldProperties.scaffoldProperties(project)
        return properties.enableIos.get() || !properties.debugOnly.get()
    }
}
