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
import com.android.build.api.variant.TestAndroidComponentsExtension
import io.github.thomaskioko.gradle.plugins.extensions.AndroidExtension
import io.github.thomaskioko.gradle.plugins.setup.configureCommonAndroid
import io.github.thomaskioko.gradle.plugins.setup.configureCoreLibraryDesugaring
import io.github.thomaskioko.gradle.plugins.utils.baseExtension
import io.github.thomaskioko.gradle.plugins.utils.isDebugOnlyBuild
import org.gradle.api.Plugin
import org.gradle.api.Project

/**
 * Configures a benchmark module that produces an Android baseline profile for an app.
 *
 * Apply this plugin on a `com.android.test` benchmark module paired with the consumer app
 * module. The plugin applies `com.android.test`, chains [BasePlugin], and registers the
 * `benchmark` sub-DSL ([io.github.thomaskioko.gradle.plugins.extensions.AndroidExtension]) on
 * `scaffold {}`. It points the test module at the app module via `targetProjectPath = ":app"`,
 * sets `androidx.test.runner.AndroidJUnitRunner` as the instrumentation runner, and applies the
 * project's common Android settings.
 *
 * In every mode the plugin also turns on core library desugaring and adds the `android-desugarJdkLibs`
 * library of the version catalog to `coreLibraryDesugaring`, when the catalog declares it. It sets the
 * instrumentation runner argument `androidx.benchmark.suppressErrors` to `EMULATOR`, so Macrobenchmark
 * runs on the managed emulator.
 *
 * On non-debug builds the plugin also applies `androidx.baselineprofile`, configures the producer
 * extension to run on the registered Pixel 6 managed device, disables connected devices, and
 * forwards the target app ID into the instrumentation runner arguments so the produced profile
 * targets the right package. Skipped entirely when the project is in debug-only mode.
 *
 * ```kotlin
 * plugins {
 *   id("io.github.thomaskioko.gradle.plugins.baseline.profile")
 * }
 * ```
 */
public class BaselineProfilePlugin : Plugin<Project> {
    /**
     * Applies the Android test plugin, points the module at the application it profiles and adds
     * the `benchmark {}` block.
     */
    override fun apply(target: Project) {
        target.plugins.apply("com.android.test")
        target.plugins.apply(BasePlugin::class.java)

        target.baseExtension.extensions.create("benchmark", AndroidExtension::class.java)

        target.configureCommonAndroid()
        target.basicTestConfiguration()

        // Only configure baseline profiling when not in debug-only mode
        if (!target.isDebugOnlyBuild()) {
            target.plugins.apply("androidx.baselineprofile")
            target.fullComponentsConfiguration()
        }
    }

    private fun Project.basicTestConfiguration() {
        extensions.configure(TestExtension::class.java) { extension ->
            extension.defaultConfig.testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
            extension.targetProjectPath = ":app"
            extension.compileOptions { configureCoreLibraryDesugaring(this) }
            extension.defaultConfig.testInstrumentationRunnerArguments["androidx.benchmark.suppressErrors"] = "EMULATOR"
        }
    }

    @Suppress("UnstableApiUsage")
    private fun Project.fullComponentsConfiguration() {
        extensions.configure(BaselineProfileProducerExtension::class.java) {
            it.managedDevices += "pixel6Api34"
            it.useConnectedDevices = false
            it.enableEmulatorDisplay = false
        }

        extensions.configure(TestAndroidComponentsExtension::class.java) { components ->
            components.onVariants { variant ->
                val artifactsLoader = variant.artifacts.getBuiltArtifactsLoader()
                variant.instrumentationRunnerArguments.put(
                    "targetAppId",
                    variant.testedApks.map { artifactsLoader.load(it)?.applicationId },
                )
            }
        }
    }
}
