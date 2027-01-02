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
package io.github.thomaskioko.gradle.plugins.extensions

import com.android.build.api.dsl.KotlinMultiplatformAndroidCompilation
import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import com.android.build.api.dsl.Lint
import com.autonomousapps.DependencyAnalysisSubExtension
import com.autonomousapps.extension.Issue
import com.autonomousapps.extension.ProjectIssueHandler
import groovy.transform.PackageScope
import io.github.thomaskioko.gradle.plugins.setup.AndroidTestSetup
import io.github.thomaskioko.gradle.plugins.setup.CodegenSetup
import io.github.thomaskioko.gradle.plugins.setup.FeatureFlagCodegenSetup
import io.github.thomaskioko.gradle.plugins.setup.FrameworkExportsSetup
import io.github.thomaskioko.gradle.plugins.setup.KotlinInjectSetup
import io.github.thomaskioko.gradle.plugins.setup.MetroSetup
import io.github.thomaskioko.gradle.plugins.setup.ModuleRulesSetup
import io.github.thomaskioko.gradle.plugins.setup.PreviewLinkSetup
import io.github.thomaskioko.gradle.plugins.setup.SerializationSetup
import io.github.thomaskioko.gradle.plugins.setup.SetupDependencyGuard
import io.github.thomaskioko.gradle.plugins.utils.Extensions
import io.github.thomaskioko.gradle.plugins.utils.VersionCatalog
import io.github.thomaskioko.gradle.tasks.CheckFrameworkExportsTask
import org.gradle.api.Action
import org.gradle.api.Project
import org.gradle.api.artifacts.ProjectDependency
import org.gradle.api.plugins.ExtensionAware
import org.gradle.api.specs.Spec
import org.jetbrains.kotlin.gradle.dsl.KotlinCommonCompilerOptions
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmCompilerOptions
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinProjectExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinPluginWrapperKt
import org.jetbrains.kotlin.gradle.plugin.mpp.DisableCacheInKotlinVersion
import org.jetbrains.kotlin.gradle.plugin.mpp.Framework
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeCompilation
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.NativeBinary
import org.jetbrains.kotlin.gradle.plugin.mpp.apple.XCFrameworkConfig
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask
import org.jetbrains.kotlin.gradle.tasks.KotlinNativeCompile

/**
 * Top-level receiver for the {@code scaffold {}} DSL exposed by every plugin in this suite.
 *
 * <p>Each method on this class either configures a Kotlin compiler feature (such as opt-in flags),
 * enables an opinionated tool (Metro, Serialization, kotlin-inject, the navigation codegen), or
 * adds a Kotlin Multiplatform target. Sub-DSLs for Android and JVM apps are reachable through
 * {@link #android} once {@link #addAndroidTarget} has registered the Android sub-extension.</p>
 *
 * <p>The methods take Gradle {@link Action} blocks, and a method with optional arguments has one
 * overload for each trailing argument that can be left out. Kotlin build scripts pass the
 * arguments by position, because Kotlin does not allow named arguments on a method that is not
 * written in Kotlin.</p>
 *
 * <h2>Usage</h2>
 * <pre>
 * scaffold {
 *   useMetro()
 *   addJvmTarget()
 *   addAndroidTarget(false, false, false, {
 *     useCompose()
 *     minSdkVersion(24)
 *   })
 *   addIosTargets()
 * }
 * </pre>
 */
abstract class BaseExtension implements ExtensionAware {

    private static final Set<Integer> VISIBLE_TYPES = [
        Character.UPPERCASE_LETTER, Character.LOWERCASE_LETTER, Character.TITLECASE_LETTER,
        Character.MODIFIER_LETTER, Character.OTHER_LETTER,
        Character.NON_SPACING_MARK, Character.ENCLOSING_MARK, Character.COMBINING_SPACING_MARK,
        Character.DECIMAL_DIGIT_NUMBER, Character.LETTER_NUMBER, Character.OTHER_NUMBER,
        Character.CONNECTOR_PUNCTUATION, Character.DASH_PUNCTUATION, Character.START_PUNCTUATION,
        Character.END_PUNCTUATION, Character.INITIAL_QUOTE_PUNCTUATION, Character.FINAL_QUOTE_PUNCTUATION,
        Character.OTHER_PUNCTUATION,
        Character.MATH_SYMBOL, Character.CURRENCY_SYMBOL, Character.MODIFIER_SYMBOL, Character.OTHER_SYMBOL,
    ].collect { Byte type -> type.intValue() }.toSet()

    private static final List<int[]> IGNORABLE_RANGES = [
        [0x00AD, 0x00AD], [0x034F, 0x034F], [0x061C, 0x061C], [0x115F, 0x1160], [0x17B4, 0x17B5],
        [0x180B, 0x180F], [0x200B, 0x200F], [0x202A, 0x202E], [0x2060, 0x206F], [0x3164, 0x3164],
        [0xFE00, 0xFE0F], [0xFEFF, 0xFEFF], [0xFFA0, 0xFFA0], [0xFFF0, 0xFFF8], [0x1BCA0, 0x1BCA3],
        [0x1D173, 0x1D17A], [0xE0000, 0xE0FFF],
    ].collect { List<Integer> range -> [range[0], range[1]] as int[] }

    private static final int BRAILLE_PATTERN_BLANK = 0x2800

    private final Project project

    /**
     * Creates the extension for one project. Gradle calls this constructor and passes the project
     * the extension is attached to.
     *
     * @param project the Gradle project this extension is attached to. Used internally to apply
     *   plugins, register dependencies, and configure the Kotlin Multiplatform extension.
     */
    BaseExtension(Project project) {
        this.project = project
    }

    /**
     * Excludes the named project dependencies from this module's "unused dependencies" check.
     *
     * <p>The call configures this module's own {@code dependencyAnalysis} block, replacing a
     * hand-written {@code dependencyAnalysis { issues { onUnusedDependencies { exclude(...) } } }}
     * block in the module's build script. Appropriate when a module declares a dependency as
     * {@code api(...)} for downstream consumers (for example integration-test fixtures) that its
     * own sources never reference, so the analysis reports the dependency as unused.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   ignoreUnusedDependencies(":data:request-manager:testing")
     * }
     * </pre>
     *
     * @param dependencyPaths Gradle project dependency paths (for example
     *   {@code ":data:request-manager:testing"}) to exclude from this module's unused-dependency
     *   check.
     */
    final void ignoreUnusedDependencies(String... dependencyPaths) {
        project.extensions.configure(DependencyAnalysisSubExtension, (DependencyAnalysisSubExtension analysis) -> {
            analysis.issues((ProjectIssueHandler issues) -> {
                issues.onUnusedDependencies((Issue issue) -> {
                    issue.exclude(dependencyPaths)
                })
            })
        })
    }

    /**
     * Silences every DAGP issue category ({@code onAny}) for this module. Use sparingly.
     *
     * <p>The call configures this module's own {@code dependencyAnalysis} block. Appropriate for a
     * Kotlin/Native-only framework module whose dependencies are entirely consumed by the iOS app
     * and never by another JVM or Android consumer, where DAGP's model genuinely does not apply.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * // ios-framework/build.gradle.kts
     * scaffold {
     *   ignoreAll()
     * }
     * </pre>
     */
    final void ignoreAll() {
        project.extensions.configure(DependencyAnalysisSubExtension, (DependencyAnalysisSubExtension analysis) -> {
            analysis.issues((ProjectIssueHandler issues) -> {
                issues.onAny((Issue issue) -> {
                    issue.severity('ignore')
                })
            })
        })
    }

    /**
     * Adds compiler opt-in entries to every Kotlin compilation in the project.
     *
     * <p>Use this to opt in to experimental APIs without sprinkling {@code @OptIn} annotations
     * across the source set. Each entry is a fully qualified annotation class name.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   optIn(
     *     "kotlinx.coroutines.ExperimentalCoroutinesApi",
     *     "kotlinx.serialization.ExperimentalSerializationApi",
     *   )
     * }
     * </pre>
     *
     * @param classes Fully qualified annotation class names to add to the Kotlin compiler's
     *   {@code optIn} list.
     */
    final void optIn(String... classes) {
        KotlinProjectExtension kotlin = (KotlinProjectExtension) project.extensions.getByName('kotlin')
        Extensions.configureCompilerOptions(kotlin, (KotlinCommonCompilerOptions options) -> {
            options.optIn.addAll(Arrays.copyOf(classes, classes.length))
        })
    }

    /**
     * Applies the Metro Gradle plugin and turns on contribution providers.
     *
     * <p>Call this in a module that participates in a Metro dependency graph. The plugin registers
     * the Metro compiler plugin on every Kotlin compilation in the project and is required for
     * {@code @DependencyGraph}, {@code @Inject}, {@code @Provides}, and contribution annotations to
     * compile.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   useMetro()
     * }
     * </pre>
     */
    final void useMetro() {
        MetroSetup.setupMetro(project)
    }

    /**
     * Applies the dependency-guard plugin and guards the given resolvable configurations. Use this
     * on modules whose shipped dependency set should be baselined, for example a Kotlin
     * Multiplatform framework umbrella. Android application modules guard
     * {@code releaseRuntimeClasspath} automatically.
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   useDependencyGuard("iosArm64CompileKlibraries")
     * }
     * </pre>
     *
     * @param configurations names of the resolvable configurations whose dependency set is guarded.
     */
    final void useDependencyGuard(String... configurations) {
        SetupDependencyGuard.setupDependencyGuard(project, configurations)
    }

    /**
     * Applies the kotlinx.serialization Gradle plugin and adds the runtime dependency.
     *
     * <p>Use this in any module that defines {@code @Serializable} classes. The plugin must be on the
     * build classpath, so the root project declares {@code org.jetbrains.kotlin.plugin.serialization}
     * with {@code apply false}. The runtime artifact is resolved from the consumer's version catalog
     * under the {@code kotlin-serialization-core} alias, and is added to
     * {@code commonMainImplementation} in a Multiplatform module, or to {@code implementation}
     * otherwise.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   useSerialization()
     * }
     * </pre>
     */
    final void useSerialization() {
        SerializationSetup.setupSerialization(project)
    }

    /**
     * Applies the kotlin-inject and kotlin-inject-anvil compiler plugins.
     *
     * <p>Use this in modules that rely on kotlin-inject for dependency injection. Pairs with the
     * runtime and KSP dependencies that the setup helper wires in. Mutually exclusive with
     * {@link #useMetro} in the same module.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   useKotlinInject()
     * }
     * </pre>
     */
    final void useKotlinInject() {
        KotlinInjectSetup.setupKotlinInject(project)
    }

    /**
     * Applies KSP and adds the navigation codegen processor and annotations.
     *
     * <p>The codegen reads {@code @NavDestination}, {@code @ScreenUi}, and {@code @SheetUi}
     * annotations and produces Metro {@code @GraphExtension} graphs plus binding files. See
     * <a href="https://thomaskioko.github.io/app-gradle-plugins/navigation/get-started/">the code generation guide</a>
     * for the full feature list.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   useMetro()
     *   useCodegen()
     * }
     * </pre>
     */
    final void useCodegen() {
        CodegenSetup.setupCodegen(project)
    }

    /**
     * Applies KSP and adds the feature flag codegen processor and annotations.
     *
     * <p>The codegen reads {@code @FeatureFlag}-decorated qualifier annotations and emits one
     * {@code <QualifierBaseName>Binding.kt} per qualifier into the qualifier's package. Each
     * generated file contains a {@code @ContributesTo(AppScope::class)} interface with two
     * {@code @Provides} methods that wire the flag through the consumer's
     * {@code FeatureFlagFactory} and into the {@code Set<FeatureFlag<Boolean>>} multibinding. See
     * <a href="https://thomaskioko.github.io/app-gradle-plugins/feature-flags/">the feature flag guide</a>
     * for the full contract.</p>
     *
     * <p>Independent from {@link #useCodegen}; modules that consume both navigation and feature flag
     * codegen call both functions.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   useMetro()
     *   useFeatureFlagCodegen()
     * }
     * </pre>
     */
    final void useFeatureFlagCodegen() {
        FeatureFlagCodegenSetup.setupFeatureFlagCodegen(project)
    }

    /**
     * Configures the Android sub-DSL after {@link #addAndroidTarget} has registered it.
     *
     * <p>Calling this before {@link #addAndroidTarget} throws an {@code IllegalStateException}. The
     * receiver of the block is an {@link AndroidExtension} that exposes Android-specific options
     * such as {@link AndroidExtension#useCompose}, {@link AndroidExtension#enableAndroidTests}, and
     * {@link AndroidExtension#manifestPlaceholders}.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   addAndroidTarget()
     *   android {
     *     useCompose()
     *     enableAndroidResources()
     *   }
     * }
     * </pre>
     *
     * @param configure configuration block applied to the registered {@link AndroidExtension}.
     */
    final void android(Action<? super AndroidExtension> configure) {
        AndroidExtension androidExtension = extensions.findByType(AndroidExtension)
        if (androidExtension == null) {
            throw new IllegalStateException('Android extension not found. Did you call addAndroidTarget()?')
        }
        configure.execute(androidExtension)
    }

    /**
     * Adds an Android library target with every option left at its default, and registers the
     * Android sub-DSL.
     *
     * <p>Uses {@code false} for {@code enableAndroidResources}, {@code withDeviceTestBuilder} and
     * {@code withJava}, and an empty block for {@code configure} and {@code lintConfiguration}.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   addAndroidTarget()
     * }
     * </pre>
     */
    final void addAndroidTarget() {
        addAndroidTarget(false)
    }

    /**
     * Adds an Android library target and registers the Android sub-DSL.
     *
     * <p>Uses {@code false} for {@code withDeviceTestBuilder} and {@code withJava}, and an empty
     * block for {@code configure} and {@code lintConfiguration}.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   addAndroidTarget(true)
     * }
     * </pre>
     *
     * @param enableAndroidResources enables Android resource processing on the target.
     */
    final void addAndroidTarget(boolean enableAndroidResources) {
        addAndroidTarget(enableAndroidResources, false)
    }

    /**
     * Adds an Android library target and registers the Android sub-DSL.
     *
     * <p>Uses {@code false} for {@code withJava}, and an empty block for {@code configure} and
     * {@code lintConfiguration}.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   addAndroidTarget(true, true)
     * }
     * </pre>
     *
     * @param enableAndroidResources enables Android resource processing on the target.
     * @param withDeviceTestBuilder registers an Android device test builder wired to
     *   {@code androidx.test.runner.AndroidJUnitRunner}.
     */
    final void addAndroidTarget(boolean enableAndroidResources, boolean withDeviceTestBuilder) {
        addAndroidTarget(enableAndroidResources, withDeviceTestBuilder, false)
    }

    /**
     * Adds an Android library target and registers the Android sub-DSL.
     *
     * <p>Uses an empty block for {@code configure} and {@code lintConfiguration}.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   addAndroidTarget(true, false, true)
     * }
     * </pre>
     *
     * @param enableAndroidResources enables Android resource processing on the target.
     * @param withDeviceTestBuilder registers an Android device test builder wired to
     *   {@code androidx.test.runner.AndroidJUnitRunner}.
     * @param withJava enables Java sources on the Android target and aligns the JVM compiler
     *   options to the project's JVM target.
     */
    final void addAndroidTarget(boolean enableAndroidResources, boolean withDeviceTestBuilder, boolean withJava) {
        addAndroidTarget(enableAndroidResources, withDeviceTestBuilder, withJava, (AndroidExtension extension) -> { })
    }

    /**
     * Adds an Android library target and registers the Android sub-DSL.
     *
     * <p>Uses an empty block for {@code lintConfiguration}.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   addAndroidTarget(true, false, false, {
     *     useCompose()
     *     minSdkVersion(24)
     *   })
     * }
     * </pre>
     *
     * @param enableAndroidResources enables Android resource processing on the target.
     * @param withDeviceTestBuilder registers an Android device test builder wired to
     *   {@code androidx.test.runner.AndroidJUnitRunner}.
     * @param withJava enables Java sources on the Android target and aligns the JVM compiler
     *   options to the project's JVM target.
     * @param configure configuration block applied to the registered {@link AndroidExtension}.
     */
    final void addAndroidTarget(
        boolean enableAndroidResources,
        boolean withDeviceTestBuilder,
        boolean withJava,
        Action<? super AndroidExtension> configure
    ) {
        addAndroidTarget(enableAndroidResources, withDeviceTestBuilder, withJava, configure, (Lint lint) -> { })
    }

    /**
     * Adds an Android library target to the Kotlin Multiplatform extension and registers the
     * Android sub-DSL.
     *
     * <p>Configures the Kotlin Multiplatform Android library target with project defaults and
     * registers an {@code android} sub-extension on this receiver. After this call, you can
     * configure Android-specific options inside the {@code configure} block or through a separate
     * {@link #android} call.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   addAndroidTarget(true, true, false, {
     *     useCompose()
     *     minSdkVersion(24)
     *   }, {
     *     abortOnError = false
     *   })
     * }
     * </pre>
     *
     * @param enableAndroidResources enables Android resource processing on the target. Most shared
     *   modules ship code only, so the shorter overloads pass {@code false}.
     * @param withDeviceTestBuilder registers an Android device test builder wired to
     *   {@code androidx.test.runner.AndroidJUnitRunner}. Pass {@code true} for modules that need
     *   instrumentation tests.
     * @param withJava enables Java sources on the Android target and aligns the JVM compiler
     *   options to the project's JVM target. The shorter overloads pass {@code false}.
     * @param configure configuration block applied to the registered {@link AndroidExtension}.
     * @param lintConfiguration configuration block applied to the target's {@link Lint} options.
     */
    final void addAndroidTarget(
        boolean enableAndroidResources,
        boolean withDeviceTestBuilder,
        boolean withJava,
        Action<? super AndroidExtension> configure,
        Action<? super Lint> lintConfiguration
    ) {
        Project currentProject = project
        project.extensions.configure(KotlinMultiplatformExtension, (KotlinMultiplatformExtension multiplatform) -> {
            KotlinMultiplatformAndroidLibraryTarget androidTarget = multiplatform.extensions.findByType(KotlinMultiplatformAndroidLibraryTarget)
            if (androidTarget != null) {
                if (enableAndroidResources) {
                    androidTarget.androidResources.enable = true
                }

                if (withDeviceTestBuilder) {
                    AndroidTestSetup.withAndroidJUnitDeviceTests(androidTarget)
                }

                if (withJava) {
                    androidTarget.withJava()
                    androidTarget.compilations.configureEach((KotlinMultiplatformAndroidCompilation compilation) -> {
                        compilation.compileTaskProvider.configure((KotlinCompilationTask<KotlinJvmCompilerOptions> compileTask) -> {
                            compileTask.compilerOptions.jvmTarget.set(VersionCatalog.getJvmTarget(currentProject))
                        })
                    })
                }

                lintConfiguration.execute(androidTarget.lint)
            }
        })

        AndroidExtension androidExtension = extensions.create('android', AndroidExtension)
        configure.execute(androidExtension)
    }

    /**
     * Adds the JVM target to the Kotlin Multiplatform extension.
     *
     * <p>Use this when a shared module produces a JVM artifact, for example a desktop app, a
     * server, or a CLI tool. The target inherits the JVM compile options from the project's JVM
     * target.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   addJvmTarget()
     * }
     * </pre>
     */
    final void addJvmTarget() {
        project.extensions.configure(KotlinMultiplatformExtension, (KotlinMultiplatformExtension multiplatform) -> {
            multiplatform.jvm()
        })
    }

    /**
     * Adds the iOS targets used by the project: {@code iosArm64} and {@code iosSimulatorArm64}.
     *
     * <p>Uses {@code false} for {@code includeX64}, so the {@code iosX64} target is omitted. Apple
     * Silicon hosts run the simulator on {@code iosSimulatorArm64}.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   addIosTargets()
     * }
     * </pre>
     */
    final void addIosTargets() {
        addIosTargets(false)
    }

    /**
     * Adds the iOS targets used by the project: {@code iosArm64} and {@code iosSimulatorArm64}.
     *
     * <p>Pass {@code true} for {@code includeX64} only when an Intel Mac or CI runner needs to
     * compile or test against the x86_64 simulator.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   addIosTargets(true)
     * }
     * </pre>
     *
     * @param includeX64 adds the {@code iosX64} target alongside the arm64 targets.
     */
    final void addIosTargets(boolean includeX64) {
        project.extensions.configure(KotlinMultiplatformExtension, (KotlinMultiplatformExtension multiplatform) -> {
            multiplatform.iosArm64()
            multiplatform.iosSimulatorArm64()
            if (includeX64) {
                multiplatform.iosX64()
            }
        })
    }

    /**
     * Applies common compiler and linker options to every Kotlin/Native target in the project.
     *
     * <p>Uses the {@code package.name} from the project's Gradle properties as {@code bundleId}, and applies no
     * extra per-target block. Sets the framework {@code bundleId} binary option, links
     * {@code sqlite3}, opts in to the Foreign and Beta interop APIs, picks the custom Kotlin/Native
     * allocator, enables light debug info, and allows expect/actual classes. Run this after
     * {@link #addIosTargets} or {@link #addIosTargetsWithXcFramework}.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   addIosTargets()
     *   configureNativeTargets()
     * }
     * </pre>
     */
    final void configureNativeTargets() {
        configureNativeTargets(null)
    }

    /**
     * Applies common compiler and linker options to every Kotlin/Native target in the project.
     *
     * <p>Applies no extra per-target block. See {@link #configureNativeTargets()} for the options
     * that are set.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   addIosTargets()
     *   configureNativeTargets("com.example.shared")
     * }
     * </pre>
     *
     * @param bundleId bundle identifier written into every framework binary. When {@code null}, the
     *   {@code package.name} from the project's Gradle properties is used.
     */
    final void configureNativeTargets(String bundleId) {
        configureNativeTargets(bundleId, (KotlinNativeTarget target) -> { })
    }

    /**
     * Applies common compiler and linker options to every Kotlin/Native target in the project.
     *
     * <p>See {@link #configureNativeTargets()} for the options that are set.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   addIosTargets()
     *   configureNativeTargets("com.example.shared") {
     *     binaries.all { it.linkerOpts("-lz") }
     *   }
     * }
     * </pre>
     *
     * @param bundleId bundle identifier written into every framework binary. When {@code null}, the
     *   {@code package.name} from the project's Gradle properties is used.
     * @param configure per-target configuration block applied after the common options. Receives
     *   each {@link KotlinNativeTarget} in turn.
     */
    final void configureNativeTargets(String bundleId, Action<? super KotlinNativeTarget> configure) {
        Project currentProject = project
        project.extensions.configure(KotlinMultiplatformExtension, (KotlinMultiplatformExtension multiplatform) -> {
            multiplatform.targets.withType(KotlinNativeTarget).configureEach((KotlinNativeTarget target) -> {
                target.binaries.configureEach((NativeBinary framework) -> {
                    framework.linkerOpts('-lsqlite3')
                    framework.binaryOption(
                        'bundleId',
                        bundleId != null ? bundleId : Extensions.getPackageNameProvider(currentProject).get(),
                    )
                })

                target.compilations.configureEach((KotlinNativeCompilation compilation) -> {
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

                configure.execute(target)
            })
        })
    }

    /**
     * Adds the iOS targets and bundles them into a single static XCFramework.
     *
     * <p>Uses {@code false} for {@code includeX64} and applies no extra per-target block. See
     * {@link #addIosTargetsWithXcFramework(String, boolean, XcFrameworkConfiguration)} for what the
     * call sets up.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   addIosTargetsWithXcFramework("Shared")
     * }
     * </pre>
     *
     * @param frameworkName base name for the produced framework and XCFramework directory.
     */
    final void addIosTargetsWithXcFramework(String frameworkName) {
        addIosTargetsWithXcFramework(frameworkName, false)
    }

    /**
     * Adds the iOS targets and bundles them into a single static XCFramework.
     *
     * <p>Uses {@code false} for {@code includeX64}. See
     * {@link #addIosTargetsWithXcFramework(String, boolean, XcFrameworkConfiguration)} for what the
     * call sets up.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   addIosTargetsWithXcFramework("Shared") { framework ->
     *     framework.export(project(":api"))
     *   }
     * }
     * </pre>
     *
     * @param frameworkName base name for the produced framework and XCFramework directory.
     * @param configure per-target configuration block. Receives the {@link KotlinNativeTarget} as
     *   {@code this} and the target's {@link Framework} as its parameter.
     */
    final void addIosTargetsWithXcFramework(String frameworkName, XcFrameworkConfiguration configure) {
        addIosTargetsWithXcFramework(frameworkName, false, configure)
    }

    /**
     * Adds the iOS targets and bundles them into a single static XCFramework.
     *
     * <p>Applies no extra per-target block. See
     * {@link #addIosTargetsWithXcFramework(String, boolean, XcFrameworkConfiguration)} for what the
     * call sets up.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   addIosTargetsWithXcFramework("Shared", true)
     * }
     * </pre>
     *
     * @param frameworkName base name for the produced framework and XCFramework directory.
     * @param includeX64 adds the {@code iosX64} target alongside the arm64 targets.
     */
    final void addIosTargetsWithXcFramework(String frameworkName, boolean includeX64) {
        addIosTargetsWithXcFramework(frameworkName, includeX64, (KotlinNativeTarget target, Framework framework) -> { })
    }

    /**
     * Adds the iOS targets and bundles them into a single static XCFramework.
     *
     * <p>Calls {@link #addIosTargets(boolean)} first, then registers each iOS target's framework with
     * an {@code XCFrameworkConfig} keyed by {@code frameworkName}. The framework is static
     * ({@code isStatic = true}), which is the configuration the Tv Maniac iOS app expects. Also
     * applies the Kotlin/Native cache workaround from
     * <a href="https://youtrack.jetbrains.com/issue/KT-42254">KT-42254</a> so multiple frameworks
     * can be linked without double runtime injection.</p>
     *
     * <p>Registers the {@code checkFrameworkExports} task, which {@code check} depends on. It fails
     * when the framework exports a project module that is not a {@code presenter}, {@code nav} or
     * {@code api} module, unless {@link #allowExport} allows it.</p>
     *
     * <p>Marks the module as an entry point of the {@code checkModuleRules} task, so the module may use
     * {@code implementation} modules.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   addIosTargetsWithXcFramework("Shared", false) { framework ->
     *     framework.export(project(":api"))
     *   }
     *   configureNativeTargets()
     * }
     * </pre>
     *
     * @param frameworkName base name for the produced framework and XCFramework directory.
     * @param includeX64 adds the {@code iosX64} target alongside the arm64 targets.
     * @param configure per-target configuration block. Receives the {@link KotlinNativeTarget} as
     *   {@code this} and the target's {@link Framework} as its parameter, so additional
     *   {@code export(...)} or compiler options can be added.
     */
    final void addIosTargetsWithXcFramework(String frameworkName, boolean includeX64, XcFrameworkConfiguration configure) {
        addIosTargetsWithXcFramework(frameworkName, includeX64, (Framework ignored) -> false, configure)
    }

    /**
     * Keeps Kotlin/Native's compiler cache defaults for the frameworks selected by {@code useNativeCache}.
     *
     * <p>The selector runs once per binary before {@code configure}. Select only binaries whose
     * executable links a single static Kotlin framework. Other binaries keep the workaround for
     * <a href="https://youtrack.jetbrains.com/issue/KT-42254">KT-42254</a>.</p>
     *
     * @param frameworkName base name of the framework and XCFramework.
     * @param includeX64 adds the Intel simulator target when true.
     * @param useNativeCache selects binaries that can use the compiler cache.
     * @param configure per-target configuration block for the framework.
     */
    final void addIosTargetsWithXcFramework(
        String frameworkName,
        boolean includeX64,
        Spec<Framework> useNativeCache,
        XcFrameworkConfiguration configure
    ) {
        addIosTargets(includeX64)

        Project currentProject = project
        XCFrameworkConfig xcFramework = new XCFrameworkConfig(project, frameworkName)

        project.extensions.configure(KotlinMultiplatformExtension, (KotlinMultiplatformExtension multiplatform) -> {
            multiplatform.targets.withType(KotlinNativeTarget).configureEach((KotlinNativeTarget target) -> {
                target.binaries.framework((Framework framework) -> {
                    framework.baseName = frameworkName
                    framework.setStatic(true)

                    if (useNativeCache.isSatisfiedBy(framework)) {
                        currentProject.logger.info(
                            "Keeping Kotlin/Native cache defaults for $frameworkName on ${target.name} ${framework.buildType.name()}".toString(),
                        )
                    } else {
                        disableFrameworkCache(currentProject, framework)
                    }

                    xcFramework.add(framework)
                    configure.execute(target, framework)
                })
            })
        })

        FrameworkExportsSetup.checkFrameworkExports(project)
        ModuleRulesSetup.markEntryPoint(project)
        PreviewLinkSetup.linkFrameworkForPreviews(project)
    }

    /**
     * Allows the iOS framework of this module to export a project module that is not a
     * {@code presenter}, {@code nav} or {@code api} module.
     *
     * <p>{@link #addIosTargetsWithXcFramework} registers the {@code checkFrameworkExports} task, and
     * {@code check} depends on it. The task fails when the framework exports a project module whose
     * last path segment is not {@code presenter}, {@code nav} or {@code api}, because Kotlin/Native
     * writes each public declaration of an exported module into the framework header. This call
     * allows one such module. The task prints each allowed module and its reason on every run, and
     * fails when no framework of the module exports an allowed module. This call registers the task
     * too, so an entry in a module with no framework fails {@code check}. Library exports are not
     * checked.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   addIosTargetsWithXcFramework("Shared") { framework ->
     *     framework.export(projects.core.testTags)
     *   }
     *   allowExport(projects.core.testTags, "Swift UI tests read the test tags")
     * }
     * </pre>
     *
     * @param module the type-safe project accessor of the exported module, such as {@code projects.core.testTags}.
     * @param reason why Swift needs the module. It must have at least one visible character: a
     *   letter, mark, number, punctuation mark or symbol. Spaces, control characters, format
     *   characters, characters that Unicode marks as default ignorable (such as U+3164 and U+200B),
     *   U+2800 and unassigned code points are not visible.
     * @throws IllegalArgumentException when the reason has no visible character.
     */
    final void allowExport(ProjectDependency module, String reason) {
        String path = module.path
        if (isInvisible(reason)) {
            throw new IllegalArgumentException(
                "allowExport(${CheckFrameworkExportsTask.accessorFor(path)}) needs a reason that says why Swift needs the module.".toString()
            )
        }
        FrameworkExportsSetup.checkFrameworkExports(project).configure((CheckFrameworkExportsTask task) -> {
            task.allowedExports.put(path, reason)
        })
    }

    /**
     * Marks the module as the integration test graph, which may use {@code implementation} and
     * {@code testing} modules.
     *
     * <p>Every module has a {@code checkModuleRules} task, and {@code check} depends on it. The task
     * fails when a project module that the module depends on directly breaks a module rule, such as
     * "only an entry point uses an {@code implementation} module". An entry point skips rules 1 and 2,
     * which are about {@code implementation} and {@code testing} modules, and keeps rules 3 to 7. A
     * module is an entry point when it applies the app plugin, calls
     * {@link #addIosTargetsWithXcFramework}, or calls this method. The call takes no argument and
     * allows no single dependency, so it marks what the module is.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   testGraph()
     * }
     * </pre>
     */
    final void testGraph() {
        ModuleRulesSetup.markEntryPoint(project)
    }

    @PackageScope
    static boolean isInvisible(String text) {
        return text == null || text.codePoints().noneMatch((int codePoint) -> isVisible(codePoint))
    }

    private static boolean isVisible(int codePoint) {
        return VISIBLE_TYPES.contains(Character.getType(codePoint)) &&
            codePoint != BRAILLE_PATTERN_BLANK &&
            !IGNORABLE_RANGES.any { int[] range -> codePoint >= range[0] && codePoint <= range[1] }
    }

    private static void disableFrameworkCache(Project project, Framework framework) {
        DisableCacheInKotlinVersion cacheVersion = nativeCacheVersion(project)
        if (cacheVersion != null) {
            framework.disableNativeCache(
                cacheVersion,
                'Kotlin/Native cache bug causes double runtime injection when linking multiple frameworks. See KT-42254.',
                new URI('https://youtrack.jetbrains.com/issue/KT-42254'),
            )
        } else {
            project.logger.warn(
                "Kotlin ${KotlinPluginWrapperKt.getKotlinPluginVersion(project)} has no DisableCacheInKotlinVersion constant. The Kotlin/Native cache stays enabled for ${framework.baseName}.".toString(),
            )
        }
    }

    private static DisableCacheInKotlinVersion nativeCacheVersion(Project project) {
        String kotlinVersion = KotlinPluginWrapperKt.getKotlinPluginVersion(project)
        int dash = kotlinVersion.indexOf('-')
        String constantName = (dash < 0 ? kotlinVersion : kotlinVersion.substring(0, dash)).replace('.', '_')
        Class<DisableCacheInKotlinVersion> baseClass = DisableCacheInKotlinVersion
        try {
            Object constant = baseClass.classLoader.loadClass(baseClass.name + '$' + constantName).getField('INSTANCE').get(null)
            return constant instanceof DisableCacheInKotlinVersion ? (DisableCacheInKotlinVersion) constant : null
        } catch (Throwable ignored) {
            return null
        }
    }
}
