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
package io.github.thomaskioko.gradle.plugins

import com.autonomousapps.DependencyAnalysisExtension
import com.autonomousapps.extension.BundleHandler
import com.autonomousapps.extension.DependenciesHandler
import com.autonomousapps.extension.Issue
import com.autonomousapps.extension.IssueHandler
import com.autonomousapps.extension.ProjectIssueHandler
import com.osacky.doctor.DoctorExtension
import com.osacky.doctor.JavaHomeHandler
import io.github.thomaskioko.gradle.plugins.analysis.AnalysisExclusions
import io.github.thomaskioko.gradle.plugins.properties.ScaffoldPropertiesKt
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.AppliedPlugin
import org.gradle.buildconfiguration.tasks.UpdateDaemonJvm
import org.gradle.jvm.toolchain.JvmVendorSpec

/**
 * Configures the root project for the suite. Required on every consumer build.
 *
 * <p>Apply this plugin on the root {@code build.gradle.kts} before any other plugin in the suite. The
 * plugin checks that it is being applied to the root project and throws otherwise.</p>
 *
 * <p>The plugin applies {@code com.autonomousapps.dependency-analysis} at the root for the aggregate
 * {@code buildHealth} task and the DSL configuration; {@code BasePlugin} re-applies the plugin on every
 * subproject so per-project analysis contributes to the aggregate. It sets the JVM vendor on the
 * daemon toolchain task, configures dependency analysis with the project's exclusion list and
 * Compose bundles, and configures Gradle Doctor when the consumer applies it. It never reads or
 * configures another project, so it works with Gradle's isolated projects turned on.</p>
 *
 * <h2>Usage</h2>
 * <pre>
 * // root build.gradle.kts
 * plugins {
 *   id("io.github.thomaskioko.gradle.plugins.root")
 * }
 * </pre>
 */
abstract class RootPlugin implements Plugin<Project> {

    /**
     * Configures dependency analysis, the daemon toolchain and Gradle Doctor on the root project.
     *
     * @param target the root project the plugin is applied to.
     * @throws IllegalArgumentException if applied to anything other than the root project.
     */
    @Override
    void apply(Project target) {
        if (target.path != target.isolated.rootProject.path) {
            throw new IllegalArgumentException('Root plugin should only be applied on the root project!')
        }

        target.plugins.apply('com.autonomousapps.dependency-analysis')

        ScaffoldPropertiesKt.scaffoldProperties(target)
        configureDaemonToolchainTask(target)
        configureDependencyAnalysis(target)
        configureGradleDoctor(target)
    }

    private static void configureDaemonToolchainTask(Project project) {
        project.tasks.withType(UpdateDaemonJvm).configureEach((UpdateDaemonJvm task) -> {
            task.vendor.set(JvmVendorSpec.AZUL)
        })
    }

    private static void configureGradleDoctor(Project project) {
        project.pluginManager.withPlugin('com.osacky.doctor', (AppliedPlugin plugin) -> {
            project.extensions.configure(DoctorExtension, (DoctorExtension doctor) -> {
                // Do not allow building all apps simultaneously. This is likely not what the user intended.
                doctor.allowBuildingAllAndroidAppsSimultaneously.set(false)

                // Warn if using Android Jetifier. It slows down builds.
                doctor.warnWhenJetifierEnabled.set(true)

                // The level at which to warn when a build spends more than this percent garbage collecting.
                doctor.getGCWarningThreshold().set(0.10f)

                doctor.javaHome((JavaHomeHandler handler) -> {
                    // Ensure that we are using JAVA_HOME to build with this Gradle.
                    handler.ensureJavaHomeMatches.set(true)

                    // Ensure we have JAVA_HOME set.
                    handler.ensureJavaHomeIsSet.set(true)

                    // Fail on any `JAVA_HOME` issues.
                    handler.failOnError.set(ScaffoldPropertiesKt.scaffoldProperties(project).javaToolchainsStrict)
                })
            })
        })
    }

    private static void configureDependencyAnalysis(Project project) {
        project.extensions.configure(DependencyAnalysisExtension, (DependencyAnalysisExtension analysis) -> {
            analysis.useTypesafeProjectAccessors(true)

            analysis.issues((IssueHandler issues) -> {
                issues.all((ProjectIssueHandler handler) -> {
                    handler.onAny((Issue issue) -> { issue.severity('fail') })
                    handler.onIncorrectConfiguration((Issue issue) -> {
                        issue.exclude(AnalysisExclusions.incorrectConfiguration.toArray(new String[0]))
                    })
                    handler.onUnusedDependencies((Issue issue) -> {
                        issue.exclude(AnalysisExclusions.unusedDependencies.toArray(new String[0]))
                    })
                    handler.onUsedTransitiveDependencies((Issue issue) -> { issue.severity('warn') })
                    handler.onCompileOnly((Issue issue) -> { issue.severity('warn') })
                    handler.onRuntimeOnly((Issue issue) -> { issue.severity('warn') })
                    handler.onUnusedAnnotationProcessors((Issue issue) -> { issue.severity('warn') })
                    handler.onModuleStructure((Issue issue) -> { issue.severity('warn') })
                    handler.onDuplicateClassWarnings((Issue issue) -> { issue.severity('warn') })

                    AnalysisExclusions.ignoredIncorrectConfigurationSourceSets.each { String sourceSetName ->
                        handler.sourceSet(sourceSetName, (ProjectIssueHandler perSourceSet) -> {
                            perSourceSet.onIncorrectConfiguration((Issue issue) -> { issue.severity('ignore') })
                        })
                    }

                    AnalysisExclusions.ignoredUsedTransitiveSourceSets.each { String sourceSetName ->
                        handler.sourceSet(sourceSetName, (ProjectIssueHandler perSourceSet) -> {
                            perSourceSet.onUsedTransitiveDependencies((Issue issue) -> { issue.severity('ignore') })
                        })
                    }

                    AnalysisExclusions.ignoredUnusedDependencySourceSets.each { String sourceSetName ->
                        handler.sourceSet(sourceSetName, (ProjectIssueHandler perSourceSet) -> {
                            perSourceSet.onUnusedDependencies((Issue issue) -> { issue.severity('ignore') })
                        })
                    }
                })
            })

            analysis.structure((DependenciesHandler structure) -> {
                structure.ignoreKtx(true)

                structure.bundle('androidx-compose-runtime', (BundleHandler bundle) -> {
                    bundle.primary('androidx.compose.runtime:runtime')
                    bundle.includeGroup('androidx.compose.runtime')
                })
                structure.bundle('androidx-compose-ui', (BundleHandler bundle) -> {
                    bundle.primary('androidx.compose.ui:ui')
                    bundle.includeGroup('androidx.compose.ui')
                    bundle.includeDependency('androidx.compose.runtime:runtime-saveable')
                })
                structure.bundle('androidx-compose-foundation', (BundleHandler bundle) -> {
                    bundle.primary('androidx.compose.foundation:foundation')
                    bundle.includeGroup('androidx.compose.animation')
                    bundle.includeGroup('androidx.compose.foundation')
                })
                structure.bundle('androidx-compose-material-icons', (BundleHandler bundle) -> {
                    bundle.primary('androidx.compose.material:material-icons-core')
                    bundle.includeDependency('androidx.compose.material:material-icons-extended')
                })
                structure.bundle('androidx-compose-material3', (BundleHandler bundle) -> {
                    bundle.primary('androidx.compose.material3:material3')
                    bundle.includeGroup('androidx.compose.material3')
                })

                structure.bundle('coil', (BundleHandler bundle) -> {
                    bundle.primary('io.coil-kt:coil-compose')
                    bundle.includeGroup('io.coil-kt')
                })
            })
        })
    }
}
