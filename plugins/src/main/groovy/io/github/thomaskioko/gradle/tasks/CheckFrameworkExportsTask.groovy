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
package io.github.thomaskioko.gradle.tasks

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.artifacts.result.DependencyResult
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.gradle.api.attributes.Attribute
import org.gradle.api.attributes.Category
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask

/**
 * Gradle task that fails when the iOS framework of a module exports a project module that is not a
 * {@code presenter}, {@code nav} or {@code api} module, unless the module allows it with
 * {@code allowExport(module, reason)}. It also fails when an allowed module is not exported.
 * {@code BaseExtension} registers it as {@code checkFrameworkExports}, and {@code check} depends on it.
 *
 * <p>Kotlin/Native writes each public declaration of an exported module into the framework header,
 * so the check keeps the export list to the modules that Swift needs. It reads the resolved graph of
 * each framework export configuration, so it also sees the modules that {@code transitiveExport}
 * adds. Library exports are not checked.</p>
 */
@UntrackedTask(because = 'Prints each allowed export on every run')
abstract class CheckFrameworkExportsTask extends DefaultTask {

    private static final Set<String> EXPORTED_KINDS = Set.of('presenter', 'nav', 'api')

    private static final Attribute<String> CATEGORY = Attribute.of(Category.CATEGORY_ATTRIBUTE.name, String)

    private static final Set<String> PLATFORM_CATEGORIES = Set.of(Category.REGULAR_PLATFORM, Category.ENFORCED_PLATFORM)

    /**
     * Creates the task and sets its description and group.
     */
    CheckFrameworkExportsTask() {
        description = 'Checks that the iOS framework exports only presenter, nav and api modules, or allowed modules'
        group = 'verification'
    }

    /**
     * The path of the module that builds the framework, used in the messages.
     *
     * @return the module path property.
     */
    @Input
    abstract Property<String> getFrameworkProject()

    /**
     * The resolved graph of each framework export configuration of the module.
     *
     * @return the resolved export graphs property.
     */
    @Input
    abstract ListProperty<ResolvedComponentResult> getExportGraphs()

    /**
     * The modules that {@code allowExport} allows, with the reason for each.
     *
     * @return the allowed module paths and their reasons.
     */
    @Input
    abstract MapProperty<String, String> getAllowedExports()

    /**
     * Prints each allowed module and its reason, then fails on each export that is not allowed and
     * on each allowed module that is not exported.
     */
    @TaskAction
    void check() {
        Map<String, String> allowed = allowedExports.get()
        List<String> exported = exportedProjects(exportGraphs.get())

        allowed.each { String path, String reason ->
            logger.lifecycle("Allowed export ${path}: ${reason}".toString())
        }

        List<String> notAllowed = exported.findAll { String path -> !isExportedKind(path) && !allowed.containsKey(path) }
        List<String> notExported = allowed.keySet().findAll { String path -> !exported.contains(path) }.sort()

        String module = frameworkProject.get()
        List<String> problems = new ArrayList<>()
        if (!notAllowed.isEmpty()) {
            problems.add(
                "The iOS framework of ${module} exports modules that are not presenter, nav or api modules:\n${pathLines(notAllowed)}\n".toString() +
                    'Export the presenter, nav or api module that Swift needs instead, or allow the module in the scaffold block with ' +
                    "allowExport(${accessorFor(notAllowed.first())}, \"<reason>\").".toString(),
            )
        }
        if (!notExported.isEmpty()) {
            problems.add(
                "allowExport names modules that the iOS framework of ${module} does not export:\n${pathLines(notExported)}\n".toString() +
                    'Remove these allowExport calls.',
            )
        }
        if (!problems.isEmpty()) {
            throw new GradleException(problems.join('\n\n'))
        }
    }

    private static String pathLines(List<String> paths) {
        return paths.collect { String path -> '  ' + path }.join('\n')
    }

    private static List<String> exportedProjects(List<ResolvedComponentResult> roots) {
        SortedSet<String> paths = new TreeSet<>()
        Set<ResolvedComponentResult> visited = new HashSet<>(roots)
        Deque<ResolvedComponentResult> pending = new ArrayDeque<>(roots)
        while (!pending.isEmpty()) {
            pending.removeFirst().dependencies.each { DependencyResult dependency ->
                if (dependency instanceof ResolvedDependencyResult && !dependency.constraint) {
                    ResolvedComponentResult selected = ((ResolvedDependencyResult) dependency).selected
                    if (!isPlatform(selected) && visited.add(selected)) {
                        if (selected.id instanceof ProjectComponentIdentifier) {
                            paths.add(((ProjectComponentIdentifier) selected.id).projectPath)
                        }
                        pending.addLast(selected)
                    }
                }
            }
        }
        return new ArrayList<String>(paths)
    }

    private static boolean isPlatform(ResolvedComponentResult component) {
        return component.variants.any { variant -> PLATFORM_CATEGORIES.contains(variant.attributes.getAttribute(CATEGORY)) }
    }

    /**
     * Returns the type-safe project accessor that Gradle generates for a project path, such as
     * {@code projects.core.testTags} for {@code ":core:test-tags"}.
     *
     * @param path the Gradle path of a project module, such as {@code :core:test-tags}.
     * @return the accessor, such as {@code projects.core.testTags}.
     */
    static String accessorFor(String path) {
        return 'projects.' + path.substring(1).split(':').collect { String segment -> camelCase(segment) }.join('.')
    }

    private static String camelCase(String segment) {
        List<String> words = segment.split('[-_]').findAll { String word -> !word.isEmpty() }
        return words.first() + words.drop(1).collect { String word -> word.capitalize() }.join('')
    }

    /**
     * Tells whether a module path ends in {@code presenter}, {@code nav} or {@code api}.
     *
     * @param path the Gradle path of a project module, such as {@code :features:home:presenter}.
     * @return {@code true} when the last segment of the path is an exported kind.
     */
    static boolean isExportedKind(String path) {
        return EXPORTED_KINDS.contains(path.substring(path.lastIndexOf(':') + 1))
    }
}
