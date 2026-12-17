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
import org.gradle.api.artifacts.result.ResolvedVariantResult
import org.gradle.api.attributes.Attribute
import org.gradle.api.attributes.Category
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask

/**
 * Gradle task that fails when a project module that a module depends on directly breaks one of seven
 * module rules. {@code BasePlugin} registers it as {@code checkModuleRules} in each module, and
 * {@code check} and {@code linuxTest} depend on it.
 *
 * <p>The task reads the direct dependencies of each compile classpath of the module, so a module that
 * only gets another module through an {@code api()} dependency of a third module is not checked for it.
 * The layer of a module is the last segment of its path. The feature of a module is the second segment
 * when the first segment is {@code features}, and its group is the first segment. The rules are:</p>
 *
 * <ol>
 *   <li>Only an entry point uses an {@code implementation} module, in main code and in tests.</li>
 *   <li>A {@code testing} module is used only from a test source set, by another {@code testing}
 *       module, or by an entry point.</li>
 *   <li>An {@code api} module uses no {@code implementation}, {@code testing}, {@code presenter},
 *       {@code nav} or {@code ui} module, and no module of the {@code domain} group.</li>
 *   <li>A {@code presenter} module uses no {@code ui} module, and no {@code presenter} module of
 *       another feature.</li>
 *   <li>A {@code ui} module uses no module of the {@code data}, {@code domain} or {@code api} group,
 *       and no {@code ui} module of another feature.</li>
 *   <li>A {@code nav} module uses no {@code presenter}, {@code ui} or {@code implementation}
 *       module.</li>
 *   <li>A module of the {@code domain} group uses no {@code presenter}, {@code nav} or {@code ui}
 *       module.</li>
 * </ol>
 *
 * <p>Rules 3 to 7 apply to main configurations only. An entry point skips rules 1 and 2 and keeps rules
 * 3 to 7. The task has no way to allow one dependency.</p>
 */
@UntrackedTask(because = 'It has no output: it only passes or fails from the resolved graphs')
abstract class CheckModuleRulesTask extends DefaultTask {

    private static final List<String> RULES = List.of(
        'Only an entry point uses an implementation module.',
        'A testing module is used only from a test source set, by another testing module or by an entry point.',
        'An api module uses no implementation, testing, presenter, nav, ui or domain module.',
        'A presenter module uses no ui module, and no presenter module of another feature.',
        'A ui module uses no data, domain or api module, and no ui module of another feature.',
        'A nav module uses no presenter, ui or implementation module.',
        'A domain module uses no presenter, nav or ui module.',
    )

    private static final Set<String> API_FORBIDDEN_LAYERS = Set.of('implementation', 'testing', 'presenter', 'nav', 'ui')

    private static final Set<String> UI_FORBIDDEN_GROUPS = Set.of('data', 'domain', 'api')

    private static final Set<String> NAV_FORBIDDEN_LAYERS = Set.of('presenter', 'ui', 'implementation')

    private static final Set<String> DOMAIN_FORBIDDEN_LAYERS = Set.of('presenter', 'nav', 'ui')

    private static final String DOMAIN_GROUP = 'domain'

    private static final String FEATURES_GROUP = 'features'

    private static final Attribute<String> CATEGORY = Attribute.of(Category.CATEGORY_ATTRIBUTE.name, String)

    private static final Set<String> PLATFORM_CATEGORIES = Set.of(Category.REGULAR_PLATFORM, Category.ENFORCED_PLATFORM)

    /**
     * Creates the task, sets its description and group, and sets {@link #getEntryPoint} to
     * {@code false}.
     */
    CheckModuleRulesTask() {
        description = 'Checks that the project modules that this module depends on keep the module rules'
        group = 'verification'
        entryPoint.convention(false)
    }

    /**
     * The path of the module that the task checks, such as {@code :features:home:presenter}.
     *
     * @return the module path property.
     */
    @Input
    abstract Property<String> getModulePath()

    /**
     * Tells whether the module is an entry point. An entry point skips rules 1 and 2 and keeps rules
     * 3 to 6.
     *
     * @return the entry point property.
     */
    @Input
    abstract Property<Boolean> getEntryPoint()

    /**
     * The resolved graph of each compile classpath of the module, by configuration name.
     *
     * @return the resolved compile graphs property.
     */
    @Input
    abstract MapProperty<String, ResolvedComponentResult> getCompileGraphs()

    /**
     * Fails with one line for each rule that a direct project dependency of a compile classpath
     * breaks.
     */
    @TaskAction
    void check() {
        String module = modulePath.get()
        boolean entry = entryPoint.get()
        SortedSet<String> violations = new TreeSet<>()
        compileGraphs.get().each { String configuration, ResolvedComponentResult root ->
            boolean testConfiguration = isTestConfiguration(configuration)
            root.dependencies.each { DependencyResult dependency ->
                if (dependency instanceof ResolvedDependencyResult && !dependency.constraint) {
                    ResolvedComponentResult selected = ((ResolvedDependencyResult) dependency).selected
                    if (selected.id instanceof ProjectComponentIdentifier && !isPlatform(((ResolvedDependencyResult) dependency).resolvedVariant)) {
                        String target = ((ProjectComponentIdentifier) selected.id).projectPath
                        brokenRules(module, target, testConfiguration, entry).each { int rule ->
                            violations.add(
                                "  ${module} (${configuration}) -> ${target} breaks rule ${rule}: ${RULES.get(rule - 1)}".toString(),
                            )
                        }
                    }
                }
            }
        }

        if (!violations.isEmpty()) {
            throw new GradleException("${module} breaks the module rules:\n${violations.join('\n')}".toString())
        }
    }

    /**
     * Returns the numbers of the rules that a dependency breaks.
     *
     * @param from the path of the module that declares the dependency.
     * @param to the path of the module that it depends on.
     * @param testConfiguration {@code true} when the dependency is in a test compile classpath.
     * @param entryPoint {@code true} when the module is an entry point, which skips rules 1 and 2.
     * @return the rule numbers, from 1 to 7, in order. The list is empty when the dependency keeps every rule.
     */
    static List<Integer> brokenRules(String from, String to, boolean testConfiguration, boolean entryPoint) {
        List<Integer> broken = new ArrayList<>()
        if (from == to) {
            return broken
        }

        String fromLayer = layerOf(from)
        String toLayer = layerOf(to)
        String fromFeature = featureOf(from)
        String toFeature = featureOf(to)
        boolean otherFeature = toFeature != null && toFeature != fromFeature

        if (toLayer == 'implementation' && !entryPoint) {
            broken.add(1)
        }
        if (toLayer == 'testing' && !testConfiguration && fromLayer != 'testing' && !entryPoint) {
            broken.add(2)
        }
        if (testConfiguration) {
            return broken
        }
        if (fromLayer == 'api' && (API_FORBIDDEN_LAYERS.contains(toLayer) || groupOf(to) == DOMAIN_GROUP)) {
            broken.add(3)
        }
        if (fromLayer == 'presenter' && (toLayer == 'ui' || (toLayer == 'presenter' && otherFeature))) {
            broken.add(4)
        }
        if (fromLayer == 'ui' && (UI_FORBIDDEN_GROUPS.contains(groupOf(to)) || (toLayer == 'ui' && otherFeature))) {
            broken.add(5)
        }
        if (fromLayer == 'nav' && NAV_FORBIDDEN_LAYERS.contains(toLayer)) {
            broken.add(6)
        }
        if (groupOf(from) == DOMAIN_GROUP && DOMAIN_FORBIDDEN_LAYERS.contains(toLayer)) {
            broken.add(7)
        }
        return broken
    }

    private static boolean isTestConfiguration(String configuration) {
        return configuration.contains('Test') || configuration.startsWith('test')
    }

    private static String layerOf(String path) {
        return path.substring(path.lastIndexOf(':') + 1)
    }

    private static String groupOf(String path) {
        return segmentsOf(path).first()
    }

    private static String featureOf(String path) {
        List<String> segments = segmentsOf(path)
        return segments.size() >= 3 && segments.first() == FEATURES_GROUP ? segments.get(1) : null
    }

    private static List<String> segmentsOf(String path) {
        return List.of(path.substring(1).split(':'))
    }

    private static boolean isPlatform(ResolvedVariantResult variant) {
        String category = variant.attributes.getAttribute(CATEGORY)
        return category != null && PLATFORM_CATEGORIES.contains(category)
    }
}
