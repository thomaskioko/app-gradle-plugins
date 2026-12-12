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

import androidx.baselineprofile.gradle.consumer.BaselineProfileConsumerExtension
import com.android.build.api.dsl.AndroidResources
import com.android.build.api.dsl.ApplicationAndroidResources
import com.android.build.api.dsl.CommonExtension
import com.android.build.api.dsl.LibraryAndroidResources
import com.android.build.api.dsl.LibraryExtension
import com.android.build.api.dsl.ManagedVirtualDevice
import com.android.build.api.dsl.TestOptions
import com.android.build.api.variant.AndroidComponentsExtension
import com.android.build.api.variant.DeviceTest
import com.android.build.api.variant.HasDeviceTests
import com.android.build.api.variant.HasHostTests
import com.android.build.api.variant.HostTest
import com.android.build.api.variant.Variant
import io.github.thomaskioko.gradle.plugins.setup.AndroidTestSetupKt
import io.github.thomaskioko.gradle.plugins.setup.ComposeSetupKt
import io.github.thomaskioko.gradle.plugins.utils.GradlePropertiesExtensionsKt
import io.github.thomaskioko.gradle.plugins.utils.VersionCatalogKt
import org.gradle.api.Action
import org.gradle.api.Project

/**
 * Configures Android-specific options on a module that has registered an Android target.
 *
 * <p>Reachable through {@code scaffold { android { ... } }} after either the {@code android} plugin
 * has applied itself or {@link BaseExtension#addAndroidTarget} has registered the sub-DSL on a
 * multiplatform module. Each method on this class either configures the Android Gradle Plugin's
 * {@code android {}} block or registers an opinionated dependency or plugin (Compose, Roborazzi,
 * baseline profiles).</p>
 *
 * <p>A method with optional arguments has one overload for each trailing argument that can be left
 * out. Kotlin build scripts pass the arguments by position.</p>
 *
 * <h2>Usage</h2>
 * <pre>
 * scaffold {
 *   addAndroidTarget()
 *   android {
 *     useCompose()
 *     enableAndroidResources()
 *     minSdkVersion(24)
 *   }
 * }
 * </pre>
 */
abstract class AndroidExtension {

    private final Project project

    private boolean androidTestsEnabled

    /**
     * Creates the extension for one project. Gradle calls this constructor and passes the project
     * the extension is attached to.
     *
     * @param project the Gradle project this extension is attached to.
     */
    AndroidExtension(Project project) {
        this.project = project
    }

    /**
     * The Gradle project this extension is attached to.
     *
     * @return the project that was passed to the constructor.
     */
    protected final Project getProject() {
        return project
    }

    /**
     * Tells whether {@link #enableAndroidTests} has been called. The Android plugin reads it to
     * decide if instrumentation tests are disabled for a variant.
     *
     * @return {@code true} once {@link #enableAndroidTests} ran.
     */
    @InternalPluginApi
    final boolean getAndroidTestsEnabled() {
        return androidTestsEnabled
    }

    /**
     * Opts a module into instrumentation tests and applies the project's test orchestrator
     * conventions.
     *
     * <p>Leaves {@code defaultConfig.testInstrumentationRunner} as it is and passes {@code true} for
     * {@code clearPackageData}. See {@link #enableAndroidTests(String, boolean)} for what the call
     * sets up.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   addAndroidTarget(false, true)
     *   android {
     *     enableAndroidTests()
     *   }
     * }
     * </pre>
     */
    final void enableAndroidTests() {
        enableAndroidTests(null)
    }

    /**
     * Opts a module into instrumentation tests and applies the project's test orchestrator
     * conventions.
     *
     * <p>Passes {@code true} for {@code clearPackageData}. See
     * {@link #enableAndroidTests(String, boolean)} for what the call sets up.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   addAndroidTarget(false, true)
     *   android {
     *     enableAndroidTests("androidx.test.runner.AndroidJUnitRunner")
     *   }
     * }
     * </pre>
     *
     * @param testInstrumentationRunner fully qualified class name written to
     *   {@code defaultConfig.testInstrumentationRunner}. When {@code null}, any existing value is
     *   left in place.
     */
    final void enableAndroidTests(String testInstrumentationRunner) {
        enableAndroidTests(testInstrumentationRunner, true)
    }

    /**
     * Opts a module into instrumentation tests and applies the project's test orchestrator
     * conventions.
     *
     * <p>Disables animations on the Android emulator, runs tests under the
     * {@code ANDROIDX_TEST_ORCHESTRATOR} execution mode, and adds an {@code androidTestUtil}
     * dependency on {@code androidx-test-orchestrator} resolved from the consumer's version
     * catalog.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   addAndroidTarget(false, true)
     *   android {
     *     enableAndroidTests("androidx.test.runner.AndroidJUnitRunner", false)
     *   }
     * }
     * </pre>
     *
     * @param testInstrumentationRunner fully qualified class name written to
     *   {@code defaultConfig.testInstrumentationRunner}. When {@code null}, any existing value is
     *   left in place.
     * @param clearPackageData pass-through to the orchestrator's {@code clearPackageData} runner
     *   argument. When {@code true}, the orchestrator runs {@code pm clear <pkg>} between tests so
     *   each test starts from a clean app state.
     */
    final void enableAndroidTests(String testInstrumentationRunner, boolean clearPackageData) {
        androidTestsEnabled = true

        project.dependencies.add(
            'androidTestUtil',
            VersionCatalogKt.getDependency(project, 'androidx-test-orchestrator'),
        )

        configureAndroid((CommonExtension android) -> {
            if (testInstrumentationRunner != null) {
                android.defaultConfig.testInstrumentationRunner = testInstrumentationRunner
            }
            android.defaultConfig.testInstrumentationRunnerArguments.put('clearPackageData', Boolean.toString(clearPackageData))
        })

        AndroidTestSetupKt.applyTestOptions(project, (TestOptions options) -> {
            options.animationsDisabled = true
            options.execution = 'ANDROIDX_TEST_ORCHESTRATOR'
        })
    }

    /**
     * Sets {@code defaultConfig.minSdk} on the Android target.
     *
     * <p>Skips the change when {@code minSdkVersion} is {@code null}, which lets a consumer guard
     * the call with an optional version catalog entry without splitting the DSL into two
     * branches.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   android {
     *     minSdkVersion(24)
     *   }
     * }
     * </pre>
     *
     * @param minSdkVersion minimum SDK version to write to {@code defaultConfig.minSdk}. When
     *   {@code null}, the call is a no-op.
     */
    final void minSdkVersion(Integer minSdkVersion) {
        if (minSdkVersion != null) {
            configureAndroid((CommonExtension android) -> {
                android.defaultConfig.minSdk = minSdkVersion
            })
        }
    }

    /**
     * Enables Android resource processing on the target.
     *
     * <p>Use this in modules that ship resources alongside their code, such as feature modules with
     * drawables, strings, or layout XML. For Kotlin Multiplatform Android library targets, the same
     * flag is exposed as {@code addAndroidTarget(true)}.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   android {
     *     enableAndroidResources()
     *   }
     * }
     * </pre>
     */
    final void enableAndroidResources() {
        configureAndroid((CommonExtension android) -> {
            AndroidResources resources = android.androidResources
            if (resources instanceof LibraryAndroidResources) {
                ((LibraryAndroidResources) resources).enable = true
            } else if (!(resources instanceof ApplicationAndroidResources)) {
                throw new UnsupportedOperationException('')
            }
        })
    }

    /**
     * Turns on the Android {@code BuildConfig} build feature for the library target.
     *
     * <p>Required when consumers use {@code com.android.build.gradle.api.BuildConfig} constants
     * generated from {@code defaultConfig.buildConfigField} entries. Off by default to avoid
     * generating an empty {@code BuildConfig} class for modules that do not need one.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   android {
     *     enableBuildConfig()
     *   }
     * }
     * </pre>
     */
    final void enableBuildConfig() {
        project.extensions.configure(LibraryExtension, (LibraryExtension library) -> {
            library.buildFeatures.buildConfig = true
        })
    }

    /**
     * Adds ProGuard or R8 configuration files that are bundled into consumers of this library.
     *
     * <p>Use this for libraries that ship ProGuard rules required by their public API (for example,
     * keep rules for reflection-based serialization). The files are merged into the consumer's
     * release build classpath.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   android {
     *     consumerProguardFiles("consumer-proguard-rules.pro")
     *   }
     * }
     * </pre>
     *
     * @param files paths to ProGuard or R8 configuration files relative to the module's project
     *   directory.
     */
    final void consumerProguardFiles(String... files) {
        configureAndroid((CommonExtension android) -> {
            ((LibraryExtension) android).defaultConfig.consumerProguardFiles(files)
        })
    }

    /**
     * Applies the Compose Compiler Gradle plugin and adds the Compose runtime dependencies.
     *
     * <p>Configures Compose metrics and reports output for release builds when the consumer enables
     * them, and enables Live Edit support in debug builds. The runtime artifacts are resolved from
     * the consumer's version catalog under the {@code androidx-compose-bom} and related
     * aliases.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   android {
     *     useCompose()
     *   }
     * }
     * </pre>
     */
    final void useCompose() {
        ComposeSetupKt.setupCompose(project)
    }

    /**
     * Sets manifest placeholders on every variant of the module.
     *
     * <p>Works on both pure Android library modules and Kotlin Multiplatform Android library
     * targets. Goes through {@code AndroidComponentsExtension.onVariants} rather than the legacy
     * {@code defaultConfig.manifestPlaceholders} DSL because the legacy DSL is not present on
     * {@code KotlinMultiplatformAndroidLibraryExtension}.</p>
     *
     * <p>Apply this when a third-party manifest declares a placeholder that needs a value. AppAuth's
     * {@code ${appAuthRedirectScheme}} is the typical example; the value is fed into the
     * placeholder map below.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   android {
     *     manifestPlaceholders(
     *       mapOf("appAuthRedirectScheme" to "com.example.test"),
     *     )
     *   }
     * }
     * </pre>
     *
     * @param placeholders map of placeholder name to value. Each entry is applied to the main
     *   variant, every host test variant, and every device test variant so the placeholder
     *   resolves in unit and instrumentation builds.
     */
    final void manifestPlaceholders(Map<String, String> placeholders) {
        AndroidComponentsExtension components = project.extensions.getByType(AndroidComponentsExtension)
        Action<Variant> applyPlaceholders = (Variant variant) -> {
            Map<String, String> checked = new LinkedHashMap<>()
            for (Map.Entry<String, String> entry : placeholders.entrySet()) {
                checked.put(String.class.cast(entry.key), String.class.cast(entry.value))
            }
            for (Map.Entry<String, String> entry : checked.entrySet()) {
                variant.manifestPlaceholders.put(entry.key, entry.value)
            }
            // Host tests (KMP `withHostTestBuilder` or AGP unit test) merge their own
            // manifests independently of the main variant, so the placeholders on the main
            // variant do not propagate. Apply them explicitly to every host test component.
            if (variant instanceof HasHostTests) {
                for (HostTest hostTest : ((HasHostTests) variant).hostTests.values()) {
                    for (Map.Entry<String, String> entry : checked.entrySet()) {
                        hostTest.manifestPlaceholders.put(entry.key, entry.value)
                    }
                }
            }
            // Device tests (KMP `withDeviceTestBuilder` or AGP androidTest) also merge their
            // own manifests independently of the main variant. Apply placeholders so
            // dependencies such as AppAuth resolve in instrumentation builds.
            if (variant instanceof HasDeviceTests) {
                for (DeviceTest deviceTest : ((HasDeviceTests) variant).deviceTests.values()) {
                    for (Map.Entry<String, String> entry : checked.entrySet()) {
                        deviceTest.manifestPlaceholders.put(entry.key, entry.value)
                    }
                }
            }
        }
        components.onVariants(components.selector().all(), applyPlaceholders)
    }

    /**
     * Applies the Roborazzi plugin and adds Compose UI test, Robolectric, and Roborazzi
     * dependencies for screenshot testing.
     *
     * <p>The dependencies land in {@code testImplementation} and {@code testRuntimeOnly}, so
     * screenshot tests run on the JVM under Robolectric without needing a device or emulator.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   android {
     *     useRoborazzi()
     *   }
     * }
     * </pre>
     */
    final void useRoborazzi() {
        project.plugins.apply('io.github.takahirom.roborazzi')

        project.dependencies.add('testImplementation', VersionCatalogKt.getDependency(project, 'androidx-compose-ui-test'))
        project.dependencies.add('testImplementation', VersionCatalogKt.getDependency(project, 'robolectric'))
        project.dependencies.add('testRuntimeOnly', VersionCatalogKt.getDependency(project, 'roborazzi'))
    }

    /**
     * Adds Compose UI test and Robolectric dependencies for running Compose UI tests on the JVM.
     *
     * <p>Pairs {@code androidx-compose-ui-test} with the Compose UI test manifest runtime so tests
     * can launch composables under Robolectric. Use this when the module has Compose unit tests but
     * does not need Roborazzi screenshots.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   android {
     *     useComposeTests()
     *   }
     * }
     * </pre>
     */
    final void useComposeTests() {
        project.dependencies.add('testImplementation', VersionCatalogKt.getDependency(project, 'androidx-compose-ui-test'))
        project.dependencies.add('testImplementation', VersionCatalogKt.getDependency(project, 'robolectric'))
        project.dependencies.add('testRuntimeOnly', VersionCatalogKt.getDependency(project, 'androidx-compose-ui-test-manifest'))
    }

    /**
     * Applies the AndroidX baseline profile consumer plugin without a benchmark project.
     *
     * <p>Passes {@code null} for {@code benchmarkProject}, so no {@code baselineProfile}
     * configuration dependency is added. See {@link #useBaselineProfile(Object)} for what the call
     * sets up.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   android {
     *     useBaselineProfile()
     *   }
     * }
     * </pre>
     */
    final void useBaselineProfile() {
        useBaselineProfile(null)
    }

    /**
     * Applies the AndroidX baseline profile consumer plugin and wires the benchmark project that
     * generates the profile.
     *
     * <p>Skips application on debug-only builds because baseline profiles only optimize release
     * builds. Adds {@code androidx-profileinstaller} as a runtime dependency so the profile installs
     * at app startup, and configures the consumer extension to merge the profile into {@code main}
     * and save it in source control.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   android {
     *     useBaselineProfile(project(":benchmark"))
     *   }
     * }
     * </pre>
     *
     * @param benchmarkProject the Gradle project that runs the benchmark and produces the baseline
     *   profile. Pass a {@code Project} instance from {@code project(":path")} or {@code null} to
     *   skip adding the {@code baselineProfile} configuration dependency.
     */
    final void useBaselineProfile(Object benchmarkProject) {
        if (!GradlePropertiesExtensionsKt.isDebugOnlyBuild(project)) {
            project.plugins.apply('androidx.baselineprofile')

            project.dependencies.add('runtimeOnly', VersionCatalogKt.getDependency(project, 'androidx-profileinstaller'))
            if (benchmarkProject != null) {
                project.dependencies.add('baselineProfile', benchmarkProject)
            }

            project.extensions.configure(BaselineProfileConsumerExtension, (BaselineProfileConsumerExtension consumer) -> {
                consumer.mergeIntoMain = true
                consumer.saveInSrc = true
            })
        }
    }

    /**
     * Registers an Android Gradle Plugin managed virtual device for instrumentation tests.
     *
     * <p>Registers a Pixel 6 running API 34 under the name {@code pixel6Api34}, with the system image
     * for the host architecture. See {@link #useManagedDevices(String, String, int, String)} for the
     * images.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   android {
     *     useManagedDevices()
     *   }
     * }
     * </pre>
     */
    final void useManagedDevices() {
        useManagedDevices('pixel6Api34')
    }

    /**
     * Registers an Android Gradle Plugin managed virtual device for instrumentation tests.
     *
     * <p>Uses {@code "Pixel 6"} for {@code device}, {@code 34} for {@code apiLevel}, and the system
     * image for the host architecture.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   android {
     *     useManagedDevices("ciDevice")
     *   }
     * }
     * </pre>
     *
     * @param deviceName identifier under which the device is registered. Reuse the same name across
     *   modules so Gradle deduplicates the device.
     */
    final void useManagedDevices(String deviceName) {
        useManagedDevices(deviceName, 'Pixel 6')
    }

    /**
     * Registers an Android Gradle Plugin managed virtual device for instrumentation tests.
     *
     * <p>Uses {@code 34} for {@code apiLevel} and the system image for the host architecture.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   android {
     *     useManagedDevices("pixel8Api34", "Pixel 8")
     *   }
     * }
     * </pre>
     *
     * @param deviceName identifier under which the device is registered. Reuse the same name across
     *   modules so Gradle deduplicates the device.
     * @param device display name of the device profile (for example {@code Pixel 6}). Must match an
     *   AGP-supported device name.
     */
    final void useManagedDevices(String deviceName, String device) {
        useManagedDevices(deviceName, device, 34)
    }

    /**
     * Registers an Android Gradle Plugin managed virtual device for instrumentation tests.
     *
     * <p>Uses the system image for the host architecture.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   android {
     *     useManagedDevices("pixel6Api35", "Pixel 6", 35)
     *   }
     * }
     * </pre>
     *
     * @param deviceName identifier under which the device is registered. Reuse the same name across
     *   modules so Gradle deduplicates the device.
     * @param device display name of the device profile (for example {@code Pixel 6}). Must match an
     *   AGP-supported device name.
     * @param apiLevel Android API level the device runs.
     */
    final void useManagedDevices(String deviceName, String device, int apiLevel) {
        useManagedDevices(deviceName, device, apiLevel, defaultSystemImageSource())
    }

    /**
     * Registers an Android Gradle Plugin managed virtual device for instrumentation tests.
     *
     * <p>The overloads with fewer parameters register a Pixel 6 running API 34 under the name
     * {@code pixel6Api34}, with a system image picked by host architecture: {@code aosp_atd} on
     * x86_64 hosts (Linux CI runners) and {@code aosp} on arm64 hosts (Apple Silicon), since Google
     * does not publish ATD images for arm64.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   android {
     *     useManagedDevices("pixel6Api34", "Pixel 6", 34, "google")
     *   }
     * }
     * </pre>
     *
     * @param deviceName identifier under which the device is registered. Reuse the same name across
     *   modules so Gradle deduplicates the device.
     * @param device display name of the device profile (for example {@code Pixel 6}). Must match an
     *   AGP-supported device name.
     * @param apiLevel Android API level the device runs.
     * @param systemImageSource system image source identifier (for example {@code aosp_atd} or
     *   {@code google}).
     */
    final void useManagedDevices(String deviceName, String device, int apiLevel, String systemImageSource) {
        AndroidTestSetupKt.applyTestOptions(project, (TestOptions options) -> {
            options.managedDevices.allDevices.register(deviceName, ManagedVirtualDevice, (ManagedVirtualDevice virtualDevice) -> {
                virtualDevice.device = device
                virtualDevice.apiLevel = apiLevel
                virtualDevice.systemImageSource = systemImageSource
            })
        })
    }

    /**
     * Configures the underlying {@link LibraryExtension} directly for options not exposed by this
     * sub-DSL.
     *
     * <p>Use this as an escape hatch when AGP exposes an option that this extension does not wrap.
     * The block receives the same {@code LibraryExtension} that AGP exposes through the
     * {@code android {}} block.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   android {
     *     libraryConfiguration {
     *       buildTypes.getByName("debug").enableUnitTestCoverage = true
     *     }
     *   }
     * }
     * </pre>
     *
     * @param configuration configuration block applied to the project's {@link LibraryExtension}.
     */
    final void libraryConfiguration(Action<? super LibraryExtension> configuration) {
        project.extensions.configure(LibraryExtension, configuration)
    }

    private void configureAndroid(Action<CommonExtension> configuration) {
        project.extensions.configure(CommonExtension, configuration)
    }

    private static String defaultSystemImageSource() {
        String architecture = System.getProperty('os.arch')
        return architecture == 'aarch64' || architecture == 'arm64' ? 'aosp' : 'aosp_atd'
    }
}
