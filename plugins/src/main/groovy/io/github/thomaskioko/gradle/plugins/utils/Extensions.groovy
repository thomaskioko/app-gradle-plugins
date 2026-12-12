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

import io.github.thomaskioko.gradle.plugins.properties.PropertyKeys
import io.github.thomaskioko.gradle.plugins.properties.ScaffoldProperties
import kotlin.text.CharsKt
import kotlin.text.StringsKt
import org.gradle.api.Action
import org.gradle.api.Project
import org.gradle.api.provider.Provider
import org.jetbrains.kotlin.gradle.dsl.HasConfigurableKotlinCompilerOptions
import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinCommonCompilerOptions
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinProjectExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinTarget

/**
 * Helpers for the Kotlin extension, the package name and the Android namespace of a project.
 */
final class Extensions {

    private Extensions() {
    }

    /**
     * Applies a Kotlin compiler options configuration to whichever Kotlin project extension is
     * registered: {@code KotlinJvmProjectExtension}, {@code KotlinAndroidProjectExtension}, or
     * {@code KotlinMultiplatformExtension}. For multiplatform, the action runs both on the
     * top-level compiler options and on every per-target options object that exposes them.
     *
     * @param extension the Kotlin project extension whose compiler options are configured.
     * @param action the action applied to each {@link KotlinCommonCompilerOptions} instance.
     * @throws IllegalStateException if the Kotlin extension is none of the three expected types.
     */
    static void configureCompilerOptions(KotlinProjectExtension extension, Action<KotlinCommonCompilerOptions> action) {
        if (extension instanceof KotlinJvmProjectExtension) {
            action.execute(((KotlinJvmProjectExtension) extension).compilerOptions)
        } else if (extension instanceof KotlinAndroidProjectExtension) {
            action.execute(((KotlinAndroidProjectExtension) extension).compilerOptions)
        } else if (extension instanceof KotlinMultiplatformExtension) {
            KotlinMultiplatformExtension multiplatform = (KotlinMultiplatformExtension) extension
            action.execute(multiplatform.compilerOptions)
            multiplatform.targets.configureEach((KotlinTarget target) -> {
                if (target instanceof HasConfigurableKotlinCompilerOptions) {
                    action.execute(((HasConfigurableKotlinCompilerOptions<?>) target).compilerOptions)
                }
            })
        } else {
            throw new IllegalStateException('Unsupported kotlin extension class ' + extension.getClass().name)
        }
    }

    /**
     * Provides the package name defined in the project's Gradle properties.
     *
     * <p>The method retrieves the value of the {@code package.name} property and ensures it is not
     * blank. If the property is missing or blank, an error is thrown, informing the user to define
     * it.</p>
     *
     * @param project the project whose Gradle properties are read.
     * @return a provider of the package name that fails with an {@code IllegalStateException} when
     *   the package name is missing or empty in the Gradle properties.
     */
    static Provider<String> getPackageNameProvider(Project project) {
        return ScaffoldProperties.scaffoldProperties(project).packageName.map((String name) -> {
            if (StringsKt.isBlank(name)) {
                throw new IllegalStateException(
                    "Required property '${PropertyKeys.PACKAGE_NAME}' is missing or empty in gradle.properties. " +
                        "Add: ${PropertyKeys.PACKAGE_NAME}=com.yourcompany.yourapp",
                )
            }
            return name
        })
    }

    /**
     * Capitalizes the first character of a string.
     *
     * @param value the string to capitalize.
     * @return a new string with the first character converted to title case.
     */
    static String capitalizeFirst(String value) {
        return value.isEmpty() ? value : CharsKt.titlecase(value.charAt(0)) + value.substring(1)
    }

    /**
     * Generates an Android namespace based on the project's path structure.
     *
     * <p>Converts the Gradle project path to a valid namespace format.</p>
     *
     * @param project the project whose path is converted.
     * @return the package name of the project followed by the converted path.
     */
    static String pathBasedAndroidNamespace(Project project) {
        List<String> pathElements = StringsKt.split((CharSequence) StringsKt.drop(project.path, 1), new String[] { ':' }, false, 0)
        List<String> transformed = new ArrayList<String>()
        for (int index = 0; index < pathElements.size(); index++) {
            List<String> parts = StringsKt.split((CharSequence) pathElements.get(index), new String[] { '-' }, false, 0)
            transformed.add(String.join(index == 0 ? '.' : '', parts))
        }
        return getPackageNameProvider(project).get() + '.' + String.join('.', transformed)
    }
}
