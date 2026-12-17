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

import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import com.android.build.api.variant.AndroidComponentsExtension
import com.android.build.api.variant.DeviceTest
import com.android.build.api.variant.HasDeviceTests
import com.android.build.api.variant.HasHostTests
import com.android.build.api.variant.HostTest
import com.android.build.api.variant.Variant
import io.github.thomaskioko.gradle.plugins.setup.LintSetup
import io.github.thomaskioko.gradle.plugins.setup.TestSetup
import io.github.thomaskioko.gradle.plugins.utils.Extensions
import io.github.thomaskioko.gradle.plugins.utils.KmpDisableTasks
import io.github.thomaskioko.gradle.plugins.utils.VersionCatalog
import io.github.thomaskioko.gradle.tasks.CopyMokoResourceBundlesTask
import kotlin.text.StringsKt
import org.gradle.api.Action
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.testing.Test
import org.jetbrains.kotlin.gradle.dsl.KotlinCommonCompilerOptions
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinProjectExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation
import org.jetbrains.kotlin.gradle.plugin.KotlinTargetWithTests
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeCompilation
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.NativeBinary
import org.jetbrains.kotlin.gradle.tasks.KotlinNativeCompile
import org.jetbrains.kotlin.gradle.tasks.KotlinNativeLink

/**
 * Configures a Kotlin Multiplatform module with the project's default targets and settings.
 *
 * <p>Apply this plugin on a shared module that ships JVM, Android, and iOS code. The plugin applies
 * {@code org.jetbrains.kotlin.multiplatform}, the Android KMP library plugin, and chains
 * {@link BasePlugin}. It then enables the default source set hierarchy template, registers the JVM
 * target, {@code iosArm64}, and {@code iosSimulatorArm64}, applies the project's common Android
 * configuration, sets up host tests when {@code commonTest} or {@code androidHostTest} source sets
 * exist, wires core library desugaring when the consumer declares the artifact, applies the
 * project's iOS compiler and linker options to every native target, hooks variant tests into the
 * {@link BasePlugin#LINUX_TEST} and {@link BasePlugin#IOS_TEST} aggregates, and copies Moko
 * resource bundles next to every Kotlin Native binary so iOS tests can resolve localized
 * strings.</p>
 *
 * <p>Most modules can stop here. Modules that need additional iOS targets, an XCFramework, or
 * iOS-specific compiler tweaks should call into the {@code scaffold {}} DSL
 * ({@link io.github.thomaskioko.gradle.plugins.extensions.BaseExtension}) for those options.</p>
 *
 * <h2>Usage</h2>
 * <pre>
 * plugins {
 *   id("io.github.thomaskioko.gradle.plugins.multiplatform")
 * }
 *
 * scaffold {
 *   useMetro()
 *   addAndroidTarget(false, false, false, {
 *     useCompose()
 *   })
 * }
 * </pre>
 */
abstract class KotlinMultiplatformPlugin implements Plugin<Project> {

    /**
     * Applies the Kotlin Multiplatform plugin and leaves the target list to the module, which
     * declares it through {@code scaffold {}}.
     *
     * @param target the shared module the plugin is applied to.
     */
    @Override
    void apply(Project target) {
        applyTo(target, true)
    }

    /**
     * Applies the same setup as {@link #apply}, and applies the Android KMP library plugin only when
     * {@code withAndroidTarget} is {@code true}. Without the Android target, the module keeps the JVM and
     * iOS targets, and the Android steps are skipped, so a module that has an Android target can
     * still depend on it.
     *
     * <p>This method is for the type plugins of this suite. A module applies the plugin by its id,
     * and that keeps the Android target.</p>
     *
     * @param target the shared module to configure.
     * @param withAndroidTarget whether the module gets an Android target.
     */
    static void applyTo(Project target, boolean withAndroidTarget) {
        target.plugins.apply('org.jetbrains.kotlin.multiplatform')
        if (withAndroidTarget) {
            target.plugins.apply('com.android.kotlin.multiplatform.library')
        }
        target.plugins.apply(BasePlugin)

        KotlinMultiplatformExtension multiplatform = target.extensions.getByType(KotlinMultiplatformExtension)
        multiplatform.applyDefaultHierarchyTemplate()

        KotlinMultiplatformAndroidLibraryTarget androidTarget = multiplatform.extensions.findByType(KotlinMultiplatformAndroidLibraryTarget)
        if (androidTarget != null) {
            LintSetup.configureCommonAndroid(androidTarget, target)

            boolean hasCommonTest = target.file('src/commonTest').exists()
            boolean hasAndroidHostTest = target.file('src/androidHostTest').exists()
            if (hasCommonTest || hasAndroidHostTest) {
                LintSetup.includeAndroidResourcesInHostTests(androidTarget)
            }

            Provider<MinimalExternalModuleDependency> desugarLibrary = VersionCatalog.getDependencyOrNull(target, 'android-desugarJdkLibs')
            VersionCatalog.addIfNotNull(target.dependencies, 'coreLibraryDesugaring', desugarLibrary)
            androidTarget.enableCoreLibraryDesugaring = desugarLibrary != null
        }

        multiplatform.jvm()

        multiplatform.iosArm64()
        multiplatform.iosSimulatorArm64()

        multiplatform.targets.withType(KotlinNativeTarget).configureEach((KotlinNativeTarget nativeTarget) -> {
            nativeTarget.binaries.configureEach((NativeBinary framework) -> {
                framework.linkerOpts('-lsqlite3')
                framework.binaryOption('bundleId', Extensions.getPackageNameProvider(target).get())
            })

            nativeTarget.compilations.configureEach((KotlinNativeCompilation compilation) -> {
                compilation.compileTaskProvider.configure((KotlinNativeCompile compileTask) -> {
                    compileTask.compilerOptions.freeCompilerArgs.addAll(
                        '-opt-in=kotlinx.cinterop.ExperimentalForeignApi',
                        '-opt-in=kotlinx.cinterop.BetaInteropApi',
                        '-Xallocator=custom',
                        '-Xadd-light-debug=enable',
                        '-Xexpect-actual-classes',
                    )
                })
            })
        })

        KotlinProjectExtension kotlin = (KotlinProjectExtension) target.extensions.getByName('kotlin')
        Extensions.configureCompilerOptions(kotlin, (KotlinCommonCompilerOptions options) -> {
            options.freeCompilerArgs.add('-Xexpect-actual-classes')
            options.optIn.add('kotlin.time.ExperimentalTime')
        })

        target.tasks.withType(Test).configureEach((Test task) -> {
            TestSetup.setupTests(task)
        })
        configureMultiplatformTests(target)
        if (withAndroidTarget) {
            configureAndroidHostTests(target)
            configureTestManifestPlaceholders(target)
        }
        KmpDisableTasks.disableMultiplatformTasks(target)

        configureMokoResourceBundleCopy(target)
    }

    private static void configureAndroidHostTests(Project project) {
        if (!project.file('src/androidHostTest').exists()) return

        project.tasks.named(BasePlugin.LINUX_TEST).configure((Task task) -> {
            task.dependsOn('testAndroidHostTest')
        })
    }

    private static void configureTestManifestPlaceholders(Project project) {
        AndroidComponentsExtension components = project.extensions.getByType(AndroidComponentsExtension)
        Action<Variant> placeholders = (Variant variant) -> {
            if (variant instanceof HasHostTests) {
                for (HostTest hostTest : ((HasHostTests) variant).hostTests.values()) {
                    hostTest.manifestPlaceholders.put('appAuthRedirectScheme', 'tvmaniac-test')
                }
            }
            if (variant instanceof HasDeviceTests) {
                for (DeviceTest deviceTest : ((HasDeviceTests) variant).deviceTests.values()) {
                    deviceTest.manifestPlaceholders.put('appAuthRedirectScheme', 'tvmaniac-test')
                }
            }
        }
        components.onVariants(components.selector().all(), placeholders)
    }

    private static void configureMultiplatformTests(Project project) {
        KotlinMultiplatformExtension multiplatform = project.extensions.getByType(KotlinMultiplatformExtension)
        multiplatform.targets.withType(KotlinTargetWithTests).configureEach((KotlinTargetWithTests<?, ?> testTarget) -> {
            testTarget.compilations.configureEach((KotlinCompilation<?> compilation) -> {
                if (StringsKt.contains(compilation.name, 'test', true)) {
                    String aggregateTaskName = testTarget.name == 'iosSimulatorArm64' ? BasePlugin.IOS_TEST : BasePlugin.LINUX_TEST
                    String testTaskName = testTarget.name + Extensions.capitalizeFirst(compilation.name)
                    project.tasks.named(aggregateTaskName).configure((Task task) -> {
                        task.dependsOn(testTaskName)
                    })
                }
            })
        })
    }

    private static void configureMokoResourceBundleCopy(Project project) {
        DirectoryProperty buildDir = project.layout.buildDirectory
        project.tasks.withType(KotlinNativeLink).configureEach((KotlinNativeLink linkTask) -> {
            File tempDir = buildDir.dir("tmp/mokoResourceBundles/${linkTask.name}".toString()).get().asFile
            linkTask.doLast('copyMokoResourceBundles', (Task task) -> {
                CopyMokoResourceBundlesTask.copyBundles(
                    linkTask.libraries.plus(linkTask.sources),
                    linkTask.outputFile.get().parentFile,
                    tempDir,
                    linkTask.logger,
                )
            })
        })
    }
}
