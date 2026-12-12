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

import com.android.build.api.dsl.ApplicationDefaultConfig
import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.CommonExtension
import com.android.build.api.dsl.CompileOptions
import com.android.build.api.dsl.DefaultConfig
import com.android.build.api.dsl.LibraryExtension
import com.android.build.api.variant.AndroidComponentsExtension
import com.android.build.api.variant.HasAndroidTestBuilder
import com.android.build.api.variant.Variant
import com.android.build.api.variant.VariantBuilder
import io.github.thomaskioko.gradle.plugins.extensions.AndroidExtension
import io.github.thomaskioko.gradle.plugins.extensions.BaseExtension
import io.github.thomaskioko.gradle.plugins.setup.AndroidTestSetupKt
import io.github.thomaskioko.gradle.plugins.setup.DesugarSetupKt
import io.github.thomaskioko.gradle.plugins.setup.LintSetupKt
import io.github.thomaskioko.gradle.plugins.utils.AndroidDisableTasksKt
import io.github.thomaskioko.gradle.plugins.utils.ExtensionsKt
import io.github.thomaskioko.gradle.plugins.utils.VersionCatalogKt
import org.gradle.api.Action
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.Task

/**
 * Configures an Android library or application module with the project's defaults.
 *
 * <p>Apply this plugin on a module that ships Android code. When the module already has
 * {@code com.android.application} applied, the plugin treats it as an application module and skips
 * applying the library plugin. Otherwise it applies {@code com.android.library}. Either way the plugin
 * also applies {@link BasePlugin} and registers the
 * {@link io.github.thomaskioko.gradle.plugins.extensions.AndroidExtension} sub-DSL on
 * {@code scaffold {}}.</p>
 *
 * <p>Defaults applied: shared Android settings from the project's version catalog, unit tests
 * configured to include Android resources and run through the project test setup, the legacy
 * {@code viewBinding}, {@code resValues}, and {@code shaders} build features turned off, core library
 * desugaring wired in when the consumer's catalog declares the desugar artifact, and Android
 * instrumentation tests disabled by default until
 * {@link io.github.thomaskioko.gradle.plugins.extensions.AndroidExtension#enableAndroidTests} is
 * called.</p>
 *
 * <h2>Usage</h2>
 * <pre>
 * plugins {
 *   id("io.github.thomaskioko.gradle.plugins.android")
 * }
 *
 * scaffold {
 *   android {
 *     useCompose()
 *     enableAndroidResources()
 *   }
 * }
 * </pre>
 */
abstract class AndroidPlugin implements Plugin<Project> {

    /**
     * Applies the Android library plugin and adds the {@code android {}} block.
     *
     * @param target the Android module the plugin is applied to.
     */
    @Override
    void apply(Project target) {
        boolean isApplication = target.plugins.hasPlugin('com.android.application')
        if (!isApplication) {
            target.plugins.apply('com.android.library')
        }
        target.plugins.apply(BasePlugin)

        target.extensions.getByType(BaseExtension).extensions.create('android', AndroidExtension)

        androidSetup(target)
        configureUnitTests(target)
        disableAndroidTests(target)
        if (!isApplication) {
            AndroidDisableTasksKt.disableAndroidLibraryTasks(target)
        }
    }

    private static void configureUnitTests(Project project) {
        AndroidTestSetupKt.configureUnitTests(project)

        AndroidComponentsExtension components = project.extensions.getByType(AndroidComponentsExtension)
        Action<Variant> linuxTestWiring = (Variant variant) -> {
            if (variant.buildType == 'debug') {
                project.tasks.named(BasePlugin.LINUX_TEST).configure((Task task) -> {
                    task.dependsOn("test${ExtensionsKt.capitalizeFirst(variant.name)}UnitTest".toString())
                })
            }
        }
        components.onVariants(components.selector().all(), linuxTestWiring)
    }

    private static void disableAndroidTests(Project project) {
        AndroidExtension androidExtension = (AndroidExtension) project.extensions.getByType(BaseExtension).extensions.getByName('android')
        AndroidComponentsExtension components = project.extensions.getByType(AndroidComponentsExtension)
        Action<VariantBuilder> disableTests = (VariantBuilder builder) -> {
            if (builder instanceof HasAndroidTestBuilder && !androidExtension.androidTestsEnabled) {
                ((HasAndroidTestBuilder) builder).androidTest.enable = false
            }
        }
        components.beforeVariants(components.selector().all(), disableTests)
    }

    private static void androidSetup(Project project) {
        boolean isLibrary = project.plugins.hasPlugin('com.android.library')

        LintSetupKt.configureCommonAndroid(project)

        DefaultConfig defaultConfig = project.extensions.getByType(CommonExtension).defaultConfig
        if (defaultConfig instanceof ApplicationDefaultConfig) {
            ((ApplicationDefaultConfig) defaultConfig).targetSdk = Integer.parseInt(VersionCatalogKt.getVersion(project, 'android-target'))
        }

        if (isLibrary) {
            LibraryExtension library = project.extensions.getByType(LibraryExtension)
            library.buildFeatures.viewBinding = false
            library.buildFeatures.resValues = false
            library.buildFeatures.shaders = false
            configureCompileOptions(project, library.compileOptions)
        } else {
            configureCompileOptions(project, project.extensions.getByType(ApplicationExtension).compileOptions)
        }
    }

    private static void configureCompileOptions(Project project, CompileOptions options) {
        DesugarSetupKt.configureCoreLibraryDesugaring(project, options)
        options.sourceCompatibility = VersionCatalogKt.getJavaTargetVersion(project).get()
        options.targetCompatibility = VersionCatalogKt.getJavaTargetVersion(project).get()
    }
}
