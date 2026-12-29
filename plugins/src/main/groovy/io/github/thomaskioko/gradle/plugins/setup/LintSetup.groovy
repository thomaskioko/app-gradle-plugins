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
package io.github.thomaskioko.gradle.plugins.setup

import com.android.build.api.dsl.CommonExtension
import com.android.build.api.dsl.CompileSdkReleaseSpec
import com.android.build.api.dsl.CompileSdkSpec
import com.android.build.api.dsl.KotlinMultiplatformAndroidHostTest
import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import com.android.build.api.dsl.Lint
import io.github.thomaskioko.gradle.plugins.utils.Extensions
import io.github.thomaskioko.gradle.plugins.utils.VersionCatalog
import kotlin.Unit
import kotlin.jvm.functions.Function1
import org.gradle.api.Project

/**
 * Lint and common Android settings for Android modules.
 */
final class LintSetup {

    private LintSetup() {
    }

    /**
     * Configures the standalone {@code lint} extension of a project that has no Android plugin.
     *
     * @param project the project whose {@link Lint} extension is configured.
     */
    static void setupStandaloneLint(Project project) {
        project.extensions.configure(Lint, (Lint lint) -> {
            configure(lint, project)
        })
    }

    /**
     * Sets the namespace, the compile SDK and the minimum SDK of the Android extension from the
     * project path and the version catalog, and configures its lint options.
     *
     * @param project the project whose Android extension is configured.
     */
    static void configureCommonAndroid(Project project) {
        CommonExtension android = project.extensions.getByType(CommonExtension)
        android.namespace = Extensions.pathBasedAndroidNamespace(project)
        android.compileSdk(new CatalogCompileSdk(VersionCatalog.getVersion(project, 'android-compile')))
        android.defaultConfig.minSdk = Integer.parseInt(VersionCatalog.getVersion(project, 'android-min'))
        configure(android.lint, project)
    }

    /**
     * Sets the namespace, the compile SDK and the minimum SDK of the Android library target of a
     * Kotlin Multiplatform project from the project path and the version catalog, and configures
     * its lint options.
     *
     * @param target the Android library target to configure.
     * @param project the project that owns the target.
     */
    static void configureCommonAndroid(KotlinMultiplatformAndroidLibraryTarget target, Project project) {
        target.namespace = Extensions.pathBasedAndroidNamespace(project)
        target.compileSdk(new CatalogCompileSdk(VersionCatalog.getVersion(project, 'android-compile')))
        target.minSdk = Integer.parseInt(VersionCatalog.getVersion(project, 'android-min'))
        configure(target.lint, project)
    }

    /**
     * Includes Android resources in the host tests of a Kotlin Multiplatform Android library.
     *
     * @param target the Android library target to configure.
     */
    static void includeAndroidResourcesInHostTests(KotlinMultiplatformAndroidLibraryTarget target) {
        target.withHostTest(new IncludeAndroidResources())
    }

    /**
     * Applies the lint settings of this project suite: the {@code gradle/lint.xml} configuration
     * of the root project, strict error handling, and the lint check bundle of the version catalog.
     *
     * @param lint the lint options to change.
     * @param project the project whose root directory holds the lint configuration and whose
     *   dependencies receive the lint checks.
     */
    static void configure(Lint lint, Project project) {
        lint.lintConfig = new File(project.rootDir, 'gradle/lint.xml')

        lint.checkReleaseBuilds = false
        lint.checkGeneratedSources = false
        lint.checkTestSources = false
        lint.checkDependencies = true
        lint.ignoreTestSources = true
        lint.abortOnError = true
        lint.warningsAsErrors = true

        // Temporary workaround: Compose lint detector ComposableFlowOperatorDetector crashes with Kotlin metadata 2.1.0
        // Disable the specific check until Compose lint supports metadata 2.1.0
        // See build failure message suggesting: disable "FlowOperatorInvokedInComposition"
        lint.disable.addAll(
            [
                'FlowOperatorInvokedInComposition',
                'StateFlowValueCalledInComposition',
                'UnknownIssueId',
            ],
        )

        VersionCatalog.addIfNotNull(project.dependencies, 'lintChecks', VersionCatalog.getBundleDependenciesOrNull(project, 'lint'))
    }
}

/**
 * Includes Android resources in the host tests, as the function type of the Android Gradle plugin
 * requires.
 */
final class IncludeAndroidResources implements Function1<KotlinMultiplatformAndroidHostTest, Unit> {

    /**
     * Turns on Android resources for the host tests.
     *
     * @param hostTest the host test configuration.
     * @return the Kotlin {@code Unit} value.
     */
    @Override
    Unit invoke(KotlinMultiplatformAndroidHostTest hostTest) {
        hostTest.includeAndroidResources = true
        return Unit.INSTANCE
    }
}

/**
 * Sets the compile SDK from a version such as {@code 37} or {@code 37.1}, as the function type of
 * the Android Gradle plugin requires.
 */
final class CatalogCompileSdk implements Function1<CompileSdkSpec, Unit> {

    private final int major
    private final Integer minor

    /**
     * Reads the major version and the optional minor version.
     *
     * @param version the major version, or the major and minor versions with a dot between them.
     * @throws NumberFormatException when a part of the version is not a whole number.
     */
    CatalogCompileSdk(String version) {
        String[] parts = version.split('\\.', 2)
        major = Integer.parseInt(parts[0])
        minor = parts.length == 2 ? Integer.valueOf(parts[1]) : null
    }

    /**
     * Selects the released SDK of the version.
     *
     * @param spec the compile SDK to set.
     * @return the Kotlin {@code Unit} value.
     */
    @Override
    Unit invoke(CompileSdkSpec spec) {
        spec.version = spec.release(major, (CompileSdkReleaseSpec release) -> {
            release.minorApiLevel = minor
            return Unit.INSTANCE
        })
        return Unit.INSTANCE
    }
}
