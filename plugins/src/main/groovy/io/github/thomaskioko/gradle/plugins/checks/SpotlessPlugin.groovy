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
package io.github.thomaskioko.gradle.plugins.checks

import com.diffplug.gradle.spotless.FormatExtension
import com.diffplug.gradle.spotless.KotlinExtension
import com.diffplug.gradle.spotless.KotlinGradleExtension
import com.diffplug.gradle.spotless.SpotlessExtension
import io.github.thomaskioko.gradle.plugins.properties.ScaffoldProperties
import io.github.thomaskioko.gradle.plugins.utils.VersionCatalog
import kotlin.text.StringsKt
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.Task

/**
 * Applies Spotless with the project's ktlint configuration.
 *
 * <p>{@link io.github.thomaskioko.gradle.plugins.BasePlugin} applies it to every module. Apply it on the
 * root project as well so Spotless also checks the root build scripts. The plugin applies
 * {@code com.diffplug.spotless} and configures Kotlin ({@code src/**&#47;*.kt}), Kotlin Gradle scripts
 * ({@code *.kts}), and XML targets.</p>
 *
 * <p>With {@code app.enableLintRules=true} in {@code gradle.properties}, ktlint also runs the suite's
 * navigation, preview, code generation, Swift export and color rules from the
 * {@code io.github.thomaskioko.gradle.plugins:lint-rules} artifact. The plugin reads its own version
 * from the jar manifest's {@code Implementation-Version} attribute and asks for the same version of the
 * rules, so bumping the plugin also bumps the rules. Further ktlint rule sets come from the
 * module's own {@link #CUSTOM_RULE_SETS_KEY} extra. The DSL configuration is deferred until
 * {@code afterEvaluate} so the module's build script can register its rule sets before Spotless reads
 * them.</p>
 *
 * <p>Spotless is skipped entirely on benchmark modules, where running the formatter has no value
 * and adds noise to the build graph.</p>
 */
final class SpotlessPlugin implements Plugin<Project> {

    /**
     * Key under the module's own {@code extra} where a build script registers Maven coordinates of
     * custom ktlint rule sets, as a list or a comma-separated string. {@link SpotlessPlugin} reads
     * it during {@code afterEvaluate} and passes it to ktlint through Spotless's
     * {@code customRuleSets(...)} step. The suite's own rules need no entry here; they come from
     * {@code app.enableLintRules}.
     */
    public static final String CUSTOM_RULE_SETS_KEY = 'app.spotless.customRuleSets'

    /**
     * Applies Spotless and configures its formats once the project is evaluated, so the build
     * script can still register its rule sets first.
     *
     * @param project the module the plugin is applied to.
     * @throws GradleException if {@code app.enableLintRules} is {@code true} and the plugin jar
     *   carries no {@code Implementation-Version}.
     */
    @Override
    void apply(Project project) {
        project.pluginManager.apply('com.diffplug.spotless')

        if (shouldSkipSpotlessForProject(project)) {
            project.tasks.configureEach((Task task) -> {
                if (task.name.startsWith('spotless')) {
                    task.enabled = false
                }
            })
            return
        }

        project.afterEvaluate((Project evaluated) -> {
            String ktlintVersion = VersionCatalog.getLibs(project).findVersion('ktlint').get().requiredVersion
            List<String> customRuleSets = readCustomKtlintRuleSets(project)

            project.extensions.configure(SpotlessExtension, (SpotlessExtension extension) -> {
                extension.kotlin((KotlinExtension kotlin) -> {
                    var ktlintStep = kotlin.ktlint(ktlintVersion)
                    if (!customRuleSets.isEmpty()) {
                        ktlintStep.customRuleSets(customRuleSets)
                    }
                    ktlintStep.editorConfigOverride([android: 'true'] as Map<String, Object>)
                    kotlin.target('src/**/*.kt')
                })

                extension.kotlinGradle((KotlinGradleExtension kotlinGradle) -> {
                    var ktlintStep = kotlinGradle.ktlint(ktlintVersion)
                    if (!customRuleSets.isEmpty()) {
                        ktlintStep.customRuleSets(customRuleSets)
                    }
                    kotlinGradle.target('*.kts')
                })

                extension.format('xml', (FormatExtension xml) -> {
                    xml.target('src/**/*.xml')
                })
            })
        })
    }

    private static boolean shouldSkipSpotlessForProject(Project project) {
        return project.name == 'benchmark' || project.path.contains(':benchmark')
    }

    private static List<String> readCustomKtlintRuleSets(Project project) {
        Object value = project.extensions.extraProperties.properties.get(CUSTOM_RULE_SETS_KEY)
        List<String> moduleRuleSets = []
        if (value instanceof List) {
            ((List) value).each { Object item ->
                if (item instanceof String) {
                    moduleRuleSets.add((String) item)
                }
            }
        } else if (value instanceof String) {
            ((String) value).split(',', -1).each { String part ->
                String trimmed = StringsKt.trim((CharSequence) part).toString()
                if (!trimmed.isEmpty()) {
                    moduleRuleSets.add(trimmed)
                }
            }
        }
        if (!ScaffoldProperties.scaffoldProperties(project).enableLintRules.get()) {
            return moduleRuleSets
        }
        return [lintRulesCoordinate()] + moduleRuleSets
    }

    private static String lintRulesCoordinate() {
        String version = SpotlessPlugin.getPackage()?.implementationVersion
        if (version == null || StringsKt.isBlank(version)) {
            throw new GradleException(
                "app.enableLintRules needs the plugin version, and the plugin jar has no " +
                    "'Implementation-Version' in its manifest.",
            )
        }
        return "io.github.thomaskioko.gradle.plugins:lint-rules:${version}"
    }
}
