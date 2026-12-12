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

import androidx.baselineprofile.gradle.producer.BaselineProfileProducerExtension
import com.android.build.api.dsl.TestExtension
import com.android.build.api.variant.BuiltArtifactsLoader
import com.android.build.api.variant.TestAndroidComponentsExtension
import com.android.build.api.variant.TestVariant
import io.github.thomaskioko.gradle.plugins.extensions.AndroidExtension
import io.github.thomaskioko.gradle.plugins.extensions.BaseExtension
import io.github.thomaskioko.gradle.plugins.setup.DesugarSetupKt
import io.github.thomaskioko.gradle.plugins.setup.LintSetupKt
import io.github.thomaskioko.gradle.plugins.utils.GradlePropertiesExtensionsKt
import org.gradle.api.Action
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.file.Directory

/**
 * Configures a benchmark module that produces an Android baseline profile for an app.
 *
 * <p>Apply this plugin on a {@code com.android.test} benchmark module paired with the consumer app
 * module. The plugin applies {@code com.android.test}, chains {@link BasePlugin}, and registers the
 * {@code benchmark} sub-DSL ({@link AndroidExtension}) on {@code scaffold {}}. It points the test
 * module at the app module via {@code targetProjectPath = ":app"}, sets
 * {@code androidx.test.runner.AndroidJUnitRunner} as the instrumentation runner, and applies the
 * project's common Android settings.</p>
 *
 * <p>In every mode the plugin also turns on core library desugaring and adds the
 * {@code android-desugarJdkLibs} library of the version catalog to {@code coreLibraryDesugaring},
 * when the catalog declares it. It sets the instrumentation runner argument
 * {@code androidx.benchmark.suppressErrors} to {@code EMULATOR}, so Macrobenchmark runs on the
 * managed emulator.</p>
 *
 * <p>On non-debug builds the plugin also applies {@code androidx.baselineprofile}, configures the
 * producer extension to run on the registered Pixel 6 managed device, disables connected devices,
 * and forwards the target app ID into the instrumentation runner arguments so the produced profile
 * targets the right package. Skipped entirely when the project is in debug-only mode.</p>
 *
 * <h2>Usage</h2>
 * <pre>
 * plugins {
 *   id("io.github.thomaskioko.gradle.plugins.baseline.profile")
 * }
 * </pre>
 */
final class BaselineProfilePlugin implements Plugin<Project> {

    /**
     * Applies the Android test plugin, points the module at the application it profiles and adds
     * the {@code benchmark {}} block.
     *
     * @param target the benchmark module the plugin is applied to.
     */
    @Override
    void apply(Project target) {
        target.plugins.apply('com.android.test')
        target.plugins.apply(BasePlugin)

        target.extensions.getByType(BaseExtension).extensions.create('benchmark', AndroidExtension)

        LintSetupKt.configureCommonAndroid(target)
        basicTestConfiguration(target)

        if (!GradlePropertiesExtensionsKt.isDebugOnlyBuild(target)) {
            target.plugins.apply('androidx.baselineprofile')
            fullComponentsConfiguration(target)
        }
    }

    private static void basicTestConfiguration(Project project) {
        project.extensions.configure(TestExtension, (TestExtension extension) -> {
            extension.defaultConfig.testInstrumentationRunner = 'androidx.test.runner.AndroidJUnitRunner'
            extension.targetProjectPath = ':app'
            DesugarSetupKt.configureCoreLibraryDesugaring(project, extension.compileOptions)
            extension.defaultConfig.testInstrumentationRunnerArguments.put('androidx.benchmark.suppressErrors', 'EMULATOR')
        })
    }

    private static void fullComponentsConfiguration(Project project) {
        project.extensions.configure(BaselineProfileProducerExtension, (BaselineProfileProducerExtension extension) -> {
            extension.managedDevices.add('pixel6Api34')
            extension.useConnectedDevices = false
            extension.enableEmulatorDisplay = false
        })

        project.extensions.configure(TestAndroidComponentsExtension, (TestAndroidComponentsExtension components) -> {
            Action<TestVariant> forwardTargetAppId = (TestVariant variant) -> {
                BuiltArtifactsLoader artifactsLoader = variant.artifacts.builtArtifactsLoader
                variant.instrumentationRunnerArguments.put(
                    'targetAppId',
                    variant.testedApks.map((Directory apks) -> artifactsLoader.load(apks)?.applicationId),
                )
            }
            components.onVariants(components.selector().all(), forwardTargetAppId)
        })
    }
}
