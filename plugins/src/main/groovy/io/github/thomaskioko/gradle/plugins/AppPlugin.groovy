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

import com.android.build.api.dsl.ApkSigningConfig
import com.android.build.api.dsl.ApplicationBuildType
import com.android.build.api.dsl.ApplicationDefaultConfig
import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.variant.AndroidComponentsExtension
import com.android.build.api.variant.Variant
import com.android.build.api.variant.VariantBuilder
import io.github.thomaskioko.gradle.plugins.extensions.AppExtension
import io.github.thomaskioko.gradle.plugins.extensions.BaseExtension
import io.github.thomaskioko.gradle.plugins.properties.PropertyKeys
import io.github.thomaskioko.gradle.plugins.properties.ScaffoldProperties
import io.github.thomaskioko.gradle.plugins.setup.ModuleRulesSetup
import io.github.thomaskioko.gradle.plugins.setup.SetupDependencyGuard
import io.github.thomaskioko.gradle.plugins.utils.AndroidDisableTasks
import io.github.thomaskioko.gradle.plugins.utils.GradlePropertiesExtensions
import io.github.thomaskioko.gradle.plugins.utils.VersionCatalog
import io.github.thomaskioko.gradle.tasks.release.BumpVersionTask
import io.github.thomaskioko.gradle.tasks.release.ReleaseTask
import kotlin.io.FilesKt
import kotlin.text.StringsKt
import org.gradle.api.Action
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.provider.Provider

/**
 * Configures an Android application module and registers the suite's release tasks.
 *
 * <p>Apply this plugin on the module that produces the user-installable APK or AAB. The plugin
 * applies {@code com.android.application} and chains {@link AndroidPlugin} for the shared Android
 * configuration, registers the {@code app} sub-DSL
 * ({@link io.github.thomaskioko.gradle.plugins.extensions.AppExtension}) on {@code scaffold {}}, and
 * registers the {@code bumpVersion} and {@code release} tasks that drive the project's release
 * workflow.</p>
 *
 * <p>Reads version metadata from the root {@code version.txt} file, applies an optional version suffix
 * from the {@code app.versionSuffix} Gradle property, wires the {@code appAuthRedirectScheme} manifest
 * placeholder, and configures debug and release signing configs. Strips Kotlin builtins, AndroidX
 * version files, and other library metadata from the release packaging step.</p>
 *
 * <h2>Usage</h2>
 * <pre>
 * plugins {
 *   id("io.github.thomaskioko.gradle.plugins.app")
 * }
 *
 * scaffold {
 *   android {
 *     applicationId("com.example.app")
 *   }
 * }
 * </pre>
 */
abstract class AppPlugin implements Plugin<Project> {

    /**
     * Applies the Android application plugin, adds the {@code app {}} block and registers the
     * {@code bumpVersion} and {@code release} tasks.
     *
     * @param target the Android application module the plugin is applied to.
     */
    @Override
    void apply(Project target) {
        target.plugins.apply('com.android.application')
        target.plugins.apply(AndroidPlugin)

        target.extensions.getByType(BaseExtension).extensions.create('app', AppExtension)
        ModuleRulesSetup.markEntryPoint(target)

        if (!GradlePropertiesExtensions.isDebugOnlyBuild(target)) {
            SetupDependencyGuard.setupDependencyGuard(target, 'releaseRuntimeClasspath')
        }

        ScaffoldProperties properties = ScaffoldProperties.scaffoldProperties(target)

        File versionFile = new File(target.rootDir, 'version.txt')
        target.tasks.register('bumpVersion', BumpVersionTask, (BumpVersionTask task) -> {
            task.versionFile.set(versionFile)
            task.bumpType.convention(properties.releaseType)
        })

        File changelogFile = new File(target.rootDir, 'CHANGELOG.md')
        File cliffConfig = new File(target.rootDir, 'cliff.toml')
        target.tasks.register('release', ReleaseTask, (ReleaseTask task) -> {
            task.versionFile.set(versionFile)
            task.changelogFile.set(changelogFile)
            task.cliffConfigFile.set(cliffConfig)
            task.projectDir.set(target.isolated.rootProject.projectDirectory)
            task.bumpType.convention(properties.releaseType)
            task.beta.convention(properties.releaseBeta)
            task.dryRun.convention(properties.releaseDryRun)
        })

        target.extensions.configure(ApplicationExtension, (ApplicationExtension android) -> {
            android.buildFeatures.buildConfig = true

            Map<String, String> versionProps = VersionCatalog.parseKeyValueFile(target, 'version.txt')
            String resolvedVersionName = versionProps.get('VERSION_NUMBER')
            if (resolvedVersionName == null) {
                throw new IllegalArgumentException('VERSION_NUMBER not found in version.txt. Ensure version.txt exists at the project root.')
            }
            String buildNumber = versionProps.get('BUILD_NUMBER')
            Integer resolvedBuildNumber = buildNumber == null ? null : StringsKt.toIntOrNull(buildNumber)
            if (resolvedBuildNumber == null) {
                throw new IllegalArgumentException('BUILD_NUMBER not found or not a valid integer in version.txt.')
            }

            String versionSuffix = properties.appVersionSuffix.get()

            ApplicationDefaultConfig defaultConfig = android.defaultConfig
            defaultConfig.versionCode = resolvedBuildNumber
            defaultConfig.versionName = resolvedVersionName + versionSuffix
            defaultConfig.manifestPlaceholders.put('appAuthRedirectScheme', 'app')

            android.signingConfigs.named('debug', (ApkSigningConfig config) -> {
                File debugKeystore = new File(target.rootDir, 'gradle/debug.keystore')
                if (debugKeystore.exists()) {
                    config.storeFile = debugKeystore
                }
                // enable v4 signing for incremental installs on Android 12
                config.enableV3Signing = true
                config.enableV4Signing = true
            })

            Provider<String> keyStoreFile = properties.releaseStoreFile
            if (keyStoreFile.isPresent()) {
                List<String> missingProps = []
                if (!properties.releaseStorePassword.isPresent()) missingProps.add(PropertyKeys.RELEASE_STORE_PASSWORD)
                if (!properties.releaseKeyAlias.isPresent()) missingProps.add(PropertyKeys.RELEASE_KEY_ALIAS)
                if (!properties.releaseKeyPassword.isPresent()) missingProps.add(PropertyKeys.RELEASE_KEY_PASSWORD)

                if (!missingProps.isEmpty()) {
                    throw new IllegalArgumentException(
                        "Release signing requires these properties in gradle.properties or local.properties: ${missingProps.join(', ')}",
                    )
                }

                android.signingConfigs.register('release', (ApkSigningConfig config) -> {
                    config.storeFile = FilesKt.resolve(target.rootDir, keyStoreFile.get())
                    config.storePassword = properties.releaseStorePassword.get()
                    config.keyAlias = properties.releaseKeyAlias.get()
                    config.keyPassword = properties.releaseKeyPassword.get()
                    config.enableV3Signing = true
                    config.enableV4Signing = true
                })
            }

            android.buildTypes.named('debug', (ApplicationBuildType buildType) -> {
                buildType.applicationIdSuffix = '.debug'
                buildType.signingConfig = android.signingConfigs.getByName('debug')
            })

            android.buildTypes.named('release', (ApplicationBuildType buildType) -> {
                buildType.signingConfig = android.signingConfigs.findByName('release') ?: android.signingConfigs.getByName('debug')
                buildType.ndk.debugSymbolLevel = 'FULL'
                buildType.minifyEnabled = true
                buildType.shrinkResources = true
            })

            android.lint.baseline = target.file('lint-baseline.xml')
        })

        target.extensions.configure(AndroidComponentsExtension, (AndroidComponentsExtension components) -> {
            if (GradlePropertiesExtensions.isDebugOnlyBuild(target)) {
                Action<VariantBuilder> debugOnly = (VariantBuilder variant) -> {
                    variant.enable = variant.buildType == 'debug'
                }
                components.beforeVariants(components.selector().all(), debugOnly)
            }

            Action<Variant> stripMetadata = (Variant variant) -> {
                variant.packaging.resources.excludes.addAll(
                    // produced by Kotlin for each module/library that uses it, they are not needed inside an app
                    'kotlin/*.kotlin_builtins',
                    'kotlin/**/*.kotlin_builtins',
                    'META-INF/*.kotlin_module',
                    // these are part of AndroidX and only contain version information
                    'META-INF/*.version',
                    // these contain build meta data for various Google Play and Firebase libraries
                    'core.properties',
                    'billing.properties',
                    'build-data.properties',
                    'play-services-*.properties',
                    'firebase-*.properties',
                    'transport-*.properties',
                    // metadata with which Kotlin version the app was built
                    'kotlin-tooling-metadata.json',
                    // various license files or other random files that were packaged in some libraries
                    'asm-license.txt',
                    'LICENSE',
                    'LICENSE_OFL',
                    'LICENSE_UNICODE',
                    'LICENSE.txt',
                    'NOTICE',
                    'README.txt',
                    'META-INF/LICENSE.txt',
                    'META-INF/LICENSE-FIREBASE.txt',
                    'META-INF/LICENSE',
                    'META-INF/NOTICE.txt',
                    'META-INF/NOTICE',
                    'META-INF/DEPENDENCIES.txt',
                )
            }
            components.onVariants(components.selector().withBuildType('release'), stripMetadata)
        })

        AndroidDisableTasks.disableAndroidApplicationTasks(target)
    }
}
