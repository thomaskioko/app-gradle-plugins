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

import io.github.thomaskioko.gradle.plugins.extensions.BaseExtension
import io.github.thomaskioko.gradle.plugins.graph.Graph
import io.github.thomaskioko.gradle.plugins.properties.ScaffoldProperties
import io.github.thomaskioko.gradle.plugins.setup.ModuleRulesSetup
import io.github.thomaskioko.gradle.plugins.utils.Extensions
import io.github.thomaskioko.gradle.plugins.utils.VersionCatalog
import kotlin.text.StringsKt
import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.tasks.TaskProvider
import org.gradle.api.tasks.testing.Test
import org.gradle.jvm.tasks.Jar
import org.gradle.jvm.toolchain.JavaToolchainSpec
import org.gradle.jvm.toolchain.JvmVendorSpec
import org.jetbrains.kotlin.gradle.dsl.ExplicitApiMode
import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinCommonCompilerOptions
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmCompilerOptions
import org.jetbrains.kotlin.gradle.dsl.KotlinProjectExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask

/**
 * Common Kotlin and JVM configuration applied to every subproject in the suite.
 *
 * <p>Every other subproject plugin ({@code app}, {@code android}, {@code jvm}, {@code multiplatform})
 * applies this plugin itself, so consumers do not apply it directly. Each module only configures
 * itself, so the plugin works with Gradle's isolated projects turned on.</p>
 *
 * <p>The plugin registers the {@code scaffold {}} extension, applies Spotless, applies the
 * dependency-analysis plugin per subproject so {@code buildHealth} aggregates every module,
 * configures the JVM and Kotlin toolchains, sets the project-wide compiler flags (explicit API mode,
 * language version, progressive mode, opt-ins, JVM target), and turns on reproducible JAR output.
 * It also registers the module's {@link #LINUX_TEST}, {@link #IOS_TEST} and {@link #ALL_TEST}
 * aggregate tasks, its {@code graphDump} and {@code graphUpdate} tasks, and its
 * {@code checkModuleRules} task, which {@code check} and {@link #LINUX_TEST} depend on.</p>
 *
 * <h2>Usage</h2>
 * <pre>
 * // build.gradle.kts (root)
 * plugins {
 *   id("io.github.thomaskioko.gradle.plugins.root")
 * }
 *
 * // module build.gradle.kts
 * plugins {
 *   id("io.github.thomaskioko.gradle.plugins.multiplatform")
 * }
 *
 * scaffold {
 *   addJvmTarget()
 *   addAndroidTarget()
 * }
 * </pre>
 */
abstract class BasePlugin implements Plugin<Project> {

    /**
     * Name of the aggregate task that runs every JVM and Linux-runnable test on the host.
     * Module plugins attach their variant test tasks to this aggregate via {@code dependsOn}.
     */
    public static final String LINUX_TEST = 'linuxTest'

    /**
     * Name of the aggregate task that runs the iOS simulator tests. Only Kotlin
     * Multiplatform modules with iOS targets attach tests to it.
     */
    public static final String IOS_TEST = 'iosTest'

    /**
     * Name of the aggregate task that runs both {@link #LINUX_TEST} and {@link #IOS_TEST} together. Used
     * by CI pipelines that want a single entry point covering every test on every host.
     */
    public static final String ALL_TEST = 'ciTest'

    /**
     * Creates {@code scaffold {}} and applies the formatting, dependency analysis and compiler settings
     * every module in the suite shares.
     *
     * @param target the module the plugin is applied to.
     */
    @Override
    void apply(Project target) {
        target.plugins.apply('io.github.thomaskioko.gradle.plugins.spotless')
        target.plugins.apply('com.autonomousapps.dependency-analysis')

        ScaffoldProperties.scaffoldProperties(target)
        target.extensions.create('scaffold', BaseExtension)

        makeJarsReproducible(target)
        configureJava(target)
        configureKotlin(target)
        configureTests(target)
        ModuleRulesSetup.checkModuleRules(target)
        Graph.configureGraphTasks(target)
    }

    private static void configureTests(Project project) {
        project.tasks.withType(Test).configureEach((Test task) -> {
            task.failOnNoDiscoveredTests.set(false)
        })

        TaskProvider<Task> linuxTest = project.tasks.register(LINUX_TEST)
        TaskProvider<Task> iosTest = project.tasks.register(IOS_TEST)
        project.tasks.register(ALL_TEST, (Task task) -> {
            task.dependsOn(linuxTest, iosTest)
        })
    }

    private static void makeJarsReproducible(Project project) {
        project.tasks.withType(Jar).configureEach((Jar jar) -> {
            jar.reproducibleFileOrder = true
            jar.preserveFileTimestamps = false
        })
    }

    private static void configureJava(Project project) {
        project.extensions.configure(JavaPluginExtension, (JavaPluginExtension java) -> {
            java.toolchain((JavaToolchainSpec toolchain) -> {
                toolchain.languageVersion.set(VersionCatalog.getJavaToolchainVersion(project))
                toolchain.vendor.set(JvmVendorSpec.AZUL)
            })
        })
    }

    private static void configureKotlin(Project project) {
        boolean explicitApiEnabled = ScaffoldProperties.scaffoldProperties(project).explicitApi.get()
        KotlinProjectExtension kotlin = (KotlinProjectExtension) project.extensions.getByName('kotlin')

        kotlin.explicitApi = explicitApiEnabled ? ExplicitApiMode.Strict : ExplicitApiMode.Disabled

        kotlin.jvmToolchain((JavaToolchainSpec toolchain) -> {
            toolchain.languageVersion.set(VersionCatalog.getJavaToolchainVersion(project))
            toolchain.vendor.set(JvmVendorSpec.AZUL)
        })

        boolean isAndroid = kotlin instanceof KotlinAndroidProjectExtension

        Extensions.configureCompilerOptions(kotlin, (KotlinCommonCompilerOptions options) -> {
            String languageVersion = VersionCatalog.getVersionOrNull(project, 'kotlin-language')
            KotlinVersion version = languageVersion == null ? KotlinVersion.getDEFAULT() : KotlinVersion.fromVersion(languageVersion)
            options.languageVersion.set(version)

            // In this mode, some deprecations and bug-fixes for unstable code take effect immediately.
            options.progressiveMode.set(version.compareTo(KotlinVersion.getDEFAULT()) >= 0)

            options.freeCompilerArgs.addAll(
                // https://kotlinlang.org/docs/whatsnew2020.html#data-class-copy-function-to-have-the-same-visibility-as-constructor
                '-Xconsistent-data-class-copy-visibility',
                '-Xcontext-sensitive-resolution',
                '-opt-in=kotlin.time.ExperimentalTime',
                '-opt-in=kotlin.uuid.ExperimentalUuidApi',
            )

            if (options instanceof KotlinJvmCompilerOptions) {
                KotlinJvmCompilerOptions jvmOptions = (KotlinJvmCompilerOptions) options
                jvmOptions.jvmTarget.set(VersionCatalog.getJvmTarget(project))

                jvmOptions.freeCompilerArgs.addAll(
                    '-jvm-default=enable',
                    '-Xassertions=jvm',
                )

                if (!isAndroid) {
                    jvmOptions.freeCompilerArgs.add(
                        VersionCatalog.getJavaTargetVersion(project).map((JavaVersion javaVersion) -> '-Xjdk-release=' + javaVersion.majorVersion),
                    )
                }
            }
        })

        applyReturnValueChecker(project)
    }

    private static void applyReturnValueChecker(Project project) {
        project.tasks.withType(KotlinCompilationTask).configureEach((KotlinCompilationTask task) -> {
            if (!StringsKt.contains(task.name, 'test', true)) {
                task.compilerOptions.freeCompilerArgs.add('-Xreturn-value-checker=check')
            }
        })
    }
}
