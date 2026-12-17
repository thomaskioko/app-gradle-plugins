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

import com.autonomousapps.DependencyAnalysisSubExtension
import com.autonomousapps.extension.Issue
import com.autonomousapps.extension.ProjectIssueHandler
import io.github.thomaskioko.gradle.plugins.AndroidPlugin
import io.github.thomaskioko.gradle.plugins.KotlinMultiplatformPlugin
import io.github.thomaskioko.gradle.plugins.utils.GradlePropertiesExtensions
import io.github.thomaskioko.gradle.plugins.utils.VersionCatalog
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.artifacts.ExternalModuleDependencyBundle
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.provider.Provider

/**
 * The checks and the defaults that every type plugin shares.
 *
 * <p>A type plugin checks the path of its module, applies a platform plugin, and then adds the
 * dependencies that the consumer names in its Gradle properties and its {@code libs} catalog. The
 * plugin names none of them. It never removes a dependency or a setting that the module declares.</p>
 */
final class ModuleTypeSetup {

    private static final List<List<String>> KMP_SCOPES = [
        ['api', 'commonMainApi'],
        ['implementation', 'commonMainImplementation'],
        ['test', 'commonTestImplementation'],
    ]

    private static final List<List<String>> ANDROID_SCOPES = [
        ['api', 'api'],
        ['implementation', 'implementation'],
        ['test', 'testImplementation'],
    ]

    private ModuleTypeSetup() {
    }

    /**
     * Fails when the last segment of the module path is not the type of the plugin. It reads only the
     * path of the module, so it runs before the platform plugin is applied.
     *
     * @param project the module that applies the type plugin.
     * @param type the module type, which is also the expected last segment of the path.
     * @throws GradleException when the path does not end in {@code :type}.
     */
    static void checkLayer(Project project, String type) {
        String layer = project.path.substring(project.path.lastIndexOf(':') + 1)
        if (layer != type) {
            throw new GradleException("The ${type} plugin applies only to a module whose path ends in ':${type}', and ${project.path} does not.")
        }
    }

    /**
     * Fails when the first segment of the module path is not the given group. It reads only the path
     * of the module, so it runs before the platform plugin is applied.
     *
     * @param project the module that applies the type plugin.
     * @param group the first segment of the path that the type plugin accepts.
     * @throws GradleException when the path does not start with {@code :group}.
     */
    static void checkGroup(Project project, String group) {
        String first = project.path.tokenize(':').find() ?: ''
        if (first != group) {
            throw new GradleException("The ${group} plugin applies only to a module whose path starts with ':${group}', and ${project.path} does not.")
        }
    }

    /**
     * Applies the multiplatform plugin without its Android target. The {@code api} and {@code testing}
     * plugins use this method, so one change here decides whether those modules get an Android
     * target. The module then applies {@link io.github.thomaskioko.gradle.plugins.KotlinMultiplatformPlugin}
     * like any other multiplatform module.
     *
     * @param project the module that applies the type plugin.
     */
    static void applyMultiplatformWithoutAndroid(Project project) {
        project.pluginManager.apply(WithoutAndroidTargetPlugin)
        project.pluginManager.apply(KotlinMultiplatformPlugin)
    }

    /**
     * Adds the {@code api} module next to this module to {@code commonMainApi}, when the file
     * {@code ../api/build.gradle.kts} exists. The sibling path is the path of the module with its last
     * segment replaced by {@code api}. The method reads only that file and no other project.
     *
     * @param project the {@code implementation} or {@code testing} module.
     */
    static void addSiblingApi(Project project) {
        if (!new File(project.projectDir.parentFile, 'api/build.gradle.kts').isFile()) {
            return
        }
        String path = project.path.substring(0, project.path.lastIndexOf(':')) + ':api'
        project.dependencies.addProvider('commonMainApi', project.provider { project.dependencies.project([path: path]) })
    }

    /**
     * Adds the dependencies that the consumer names for the type to the configurations of the
     * module: {@code commonMainApi}, {@code commonMainImplementation} and
     * {@code commonTestImplementation} for a Kotlin Multiplatform module, and {@code api},
     * {@code implementation} and {@code testImplementation} for a module that applies the Android
     * plugin.
     *
     * <p>For each scope, {@code scaffold.{type}.{scope}} holds project paths separated by commas, and
     * the {@code scaffold-{type}-{scope}} bundle of the {@code libs} catalog holds libraries. The
     * scopes are {@code api}, {@code implementation} and {@code test}. A missing property, a blank
     * property or a missing bundle adds nothing, and the path of the module itself is skipped. A
     * path is looked up when Gradle reads the dependencies of the module, so a path that names no
     * project fails then, with the error of Gradle.</p>
     *
     * @param project the module that applies the type plugin.
     * @param type the module type.
     * @throws GradleException when an entry of a property does not start with {@code :}.
     */
    static void addDefaults(Project project, String type) {
        List<List<String>> scopes = project.plugins.hasPlugin(AndroidPlugin) ? ANDROID_SCOPES : KMP_SCOPES
        scopes.each { List<String> scope ->
            String property = "scaffold.${type}.${scope[0]}"
            projectPaths(project, property).each { String path ->
                project.dependencies.addProvider(scope[1], project.provider { project.dependencies.project([path: path]) })
            }
            Provider<ExternalModuleDependencyBundle> bundle = VersionCatalog.getBundleDependenciesOrNull(project, "scaffold-${type}-${scope[0]}")
            VersionCatalog.addIfNotNull(project.dependencies, scope[1], bundle)
        }
    }

    /**
     * Keeps the defaults of the given scopes out of the unused and the runtime-only advice of the
     * dependency analysis of the module, so that a module of the type that does not use one of them
     * needs no list of its own. An excluded library is excluded in every configuration of the
     * module. The
     * defaults are the paths in {@code scaffold.{type}.{scope}}, the libraries of the
     * {@code scaffold-{type}-{scope}} bundles, and the {@code extras} libraries of the {@code libs}
     * catalog. A missing property, bundle or library excludes nothing.
     *
     * @param project the module that applies the type plugin.
     * @param type the module type.
     * @param scopes the scopes to exclude: {@code api}, {@code implementation} or {@code test}.
     * @param extras the catalog names of the libraries that the type plugin adds itself.
     */
    static void excludeFromUnusedReport(Project project, String type, List<String> scopes, List<String> extras) {
        List<String> excluded = []
        scopes.each { String scope ->
            excluded.addAll(projectPaths(project, "scaffold.${type}.${scope}"))
            Provider<ExternalModuleDependencyBundle> bundle = VersionCatalog.getBundleDependenciesOrNull(project, "scaffold-${type}-${scope}")
            bundle?.get()?.each { MinimalExternalModuleDependency library -> excluded.add(library.module.toString()) }
        }
        extras.each { String name ->
            Provider<MinimalExternalModuleDependency> library = VersionCatalog.getDependencyOrNull(project, name)
            if (library != null) {
                excluded.add(library.get().module.toString())
            }
        }
        if (excluded.isEmpty()) {
            return
        }
        String[] identifiers = excluded.toArray(new String[0])
        project.extensions.configure(DependencyAnalysisSubExtension, (DependencyAnalysisSubExtension analysis) -> {
            analysis.issues((ProjectIssueHandler issues) -> {
                issues.onUnusedDependencies((Issue issue) -> { issue.exclude(identifiers) })
                issues.onRuntimeOnly((Issue issue) -> { issue.exclude(identifiers) })
            })
        })
    }

    private static List<String> projectPaths(Project project, String property) {
        String value = GradlePropertiesExtensions.stringProperty(project, property).getOrNull()
        if (value == null) {
            return Collections.<String>emptyList()
        }
        List<String> paths = value.split(',').collect { String entry -> entry.trim() }.findAll { String entry -> !entry.isEmpty() }
        paths.each { String entry ->
            if (!entry.startsWith(':')) {
                throw new GradleException("${property} entry '${entry}' must be a project path that starts with ':'")
            }
        }
        return paths.findAll { String entry -> entry != project.path }
    }
}
