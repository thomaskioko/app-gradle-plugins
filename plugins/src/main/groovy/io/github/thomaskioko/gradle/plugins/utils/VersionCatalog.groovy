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

import java.nio.charset.StandardCharsets
import kotlin.io.FilesKt
import kotlin.text.StringsKt
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.artifacts.ExternalModuleDependencyBundle
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.artifacts.VersionConstraint
import org.gradle.api.artifacts.dsl.DependencyHandler
import org.gradle.api.provider.Provider
import org.gradle.jvm.toolchain.JavaLanguageVersion
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

/**
 * Readers for the {@code libs} version catalog and the key-value files of a project.
 */
final class VersionCatalog {

    private VersionCatalog() {
    }

    /**
     * Returns the {@code libs} version catalog of the project.
     *
     * @param project the project that sees the catalog.
     * @return the {@code libs} catalog.
     */
    static org.gradle.api.artifacts.VersionCatalog getLibs(Project project) {
        return project.extensions.getByType(VersionCatalogsExtension).named('libs')
    }

    /**
     * Retrieves the version string associated with the given name from the version catalog.
     *
     * @param project the project that sees the catalog.
     * @param name the alias of the version.
     * @return the required version.
     * @throws NoSuchElementException when the catalog has no such version.
     */
    static String getVersion(Project project, String name) {
        String version = getVersionOrNull(project, name)
        if (version == null) {
            throw new NoSuchElementException("Could not find version ${name}")
        }
        return version
    }

    /**
     * Retrieves the version string associated with the given name, or {@code null} if not found.
     *
     * @param project the project that sees the catalog.
     * @param name the alias of the version.
     * @return the required version, or {@code null}.
     */
    static String getVersionOrNull(Project project, String name) {
        VersionConstraint constraint = getLibs(project).findVersion(name).orElse(null)
        return constraint == null ? null : constraint.requiredVersion
    }

    /**
     * Adds a dependency to the dependency handler if the provided dependency object is not null.
     *
     * @param dependencies the dependency handler that receives the dependency.
     * @param name the name of the configuration.
     * @param dependency the dependency to add, ignored when {@code null}.
     */
    static void addIfNotNull(DependencyHandler dependencies, String name, Object dependency) {
        if (dependency != null) {
            dependencies.add(name, dependency)
        }
    }

    /**
     * Retrieves a library dependency from the version catalog by its alias.
     *
     * @param project the project that sees the catalog.
     * @param name the alias of the library.
     * @return the library.
     * @throws NoSuchElementException when the catalog has no such library.
     */
    static Provider<MinimalExternalModuleDependency> getDependency(Project project, String name) {
        Optional<Provider<MinimalExternalModuleDependency>> library = getLibs(project).findLibrary(name)
        if (!library.isPresent()) {
            throw new NoSuchElementException("Could not find library ${name}")
        }
        return library.get()
    }

    /**
     * Retrieves a library bundle from the version catalog by its alias.
     *
     * @param project the project that sees the catalog.
     * @param name the alias of the bundle.
     * @return the bundle.
     * @throws NoSuchElementException when the catalog has no such bundle.
     */
    static Provider<ExternalModuleDependencyBundle> getBundleDependencies(Project project, String name) {
        Optional<Provider<ExternalModuleDependencyBundle>> bundle = getLibs(project).findBundle(name)
        if (!bundle.isPresent()) {
            throw new NoSuchElementException("Could not find library ${name}")
        }
        return bundle.get()
    }

    /**
     * Retrieves a library bundle from the version catalog by its alias, or {@code null} if the
     * bundle is not declared.
     *
     * @param project the project that sees the catalog.
     * @param name the alias of the bundle.
     * @return the bundle, or {@code null}.
     */
    static Provider<ExternalModuleDependencyBundle> getBundleDependenciesOrNull(Project project, String name) {
        return getLibs(project).findBundle(name).orElse(null)
    }

    /**
     * Retrieves a library from the version catalog by its alias, or {@code null} if the library
     * is not declared.
     *
     * @param project the project that sees the catalog.
     * @param name the alias of the library.
     * @return the library, or {@code null}.
     */
    static Provider<MinimalExternalModuleDependency> getDependencyOrNull(Project project, String name) {
        return getLibs(project).findLibrary(name).orElse(null)
    }

    /**
     * Parses a key-value file (e.g., {@code version.txt}) from the root project directory.
     *
     * <p>Lines must be in {@code KEY = VALUE} format. Lines starting with {@code //} are treated as
     * comments. Returns an empty map if the file does not exist.</p>
     *
     * @param project the project whose root directory holds the file.
     * @param fileName the name of the file in the root directory.
     * @return the keys and values of the file, in file order.
     */
    static Map<String, String> parseKeyValueFile(Project project, String fileName) {
        File file = FilesKt.resolve(project.rootDir, fileName)
        if (!file.exists()) return Collections.<String, String>emptyMap()

        Map<String, String> values = new LinkedHashMap<String, String>()
        for (String line : FilesKt.readLines(file, StandardCharsets.UTF_8)) {
            if (line.contains('=') && !StringsKt.trimStart((CharSequence) line).toString().startsWith('//')) {
                int separator = line.indexOf('=')
                values.put(
                    StringsKt.trim((CharSequence) line.substring(0, separator)).toString(),
                    StringsKt.trim((CharSequence) line.substring(separator + 1)).toString(),
                )
            }
        }
        return values
    }

    /**
     * Returns the {@code java-target} version of the catalog as a lazy value.
     *
     * @param project the project that sees the catalog.
     * @return a provider of the version string.
     */
    static Provider<String> getJavaTargetProvider(Project project) {
        return project.provider(() -> getVersion(project, 'java-target'))
    }

    /**
     * Returns the {@code java-target} version of the catalog as a {@link JavaVersion}.
     *
     * @param project the project that sees the catalog.
     * @return a provider of the Java version.
     */
    static Provider<JavaVersion> getJavaTargetVersion(Project project) {
        return getJavaTargetProvider(project).map((String version) -> JavaVersion.toVersion(version))
    }

    /**
     * Returns the {@code java-target} version of the catalog as a Kotlin JVM target.
     *
     * @param project the project that sees the catalog.
     * @return a provider of the JVM target.
     */
    static Provider<JvmTarget> getJvmTarget(Project project) {
        return getJavaTargetProvider(project).map((String version) -> JvmTarget.fromTarget(version))
    }

    /**
     * Returns the {@code java-toolchain} version of the catalog as a lazy value.
     *
     * @param project the project that sees the catalog.
     * @return a provider of the toolchain language version.
     */
    static Provider<JavaLanguageVersion> getJavaToolchainVersion(Project project) {
        return project.provider(() -> JavaLanguageVersion.of(getVersion(project, 'java-toolchain')))
    }
}
