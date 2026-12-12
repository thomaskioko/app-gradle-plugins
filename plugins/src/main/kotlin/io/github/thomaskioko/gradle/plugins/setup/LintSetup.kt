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

import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import com.android.build.api.dsl.Lint
import io.github.thomaskioko.gradle.plugins.utils.addIfNotNull
import io.github.thomaskioko.gradle.plugins.utils.android
import io.github.thomaskioko.gradle.plugins.utils.getBundleDependenciesOrNull
import io.github.thomaskioko.gradle.plugins.utils.getVersion
import io.github.thomaskioko.gradle.plugins.utils.pathBasedAndroidNamespace
import org.gradle.api.Project

internal fun Project.setupStandaloneLint() {
    extensions.configure(Lint::class.java) {
        it.configure(project)
    }
}

internal fun Project.configureCommonAndroid() {
    android {
        namespace = pathBasedAndroidNamespace()
        compileSdk = getVersion("android-compile").toInt()
        defaultConfig.minSdk = getVersion("android-min").toInt()
        lint.configure(project)
    }
}

@Suppress("UnstableApiUsage")
internal fun KotlinMultiplatformAndroidLibraryTarget.configureCommonAndroid(project: Project) {
    namespace = project.pathBasedAndroidNamespace()
    compileSdk = project.getVersion("android-compile").toInt()
    minSdk = project.getVersion("android-min").toInt()
    lint.configure(project)
}

@Suppress("UnstableApiUsage")
internal fun KotlinMultiplatformAndroidLibraryTarget.includeAndroidResourcesInHostTests() {
    withHostTest {
        isIncludeAndroidResources = true
    }
}

@Suppress("UnstableApiUsage")
internal fun KotlinMultiplatformAndroidLibraryTarget.withAndroidJUnitDeviceTests() {
    withDeviceTestBuilder {
        sourceSetTreeName = "test"
    }.configure {
        instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
}

internal fun Lint.configure(project: Project) {
    lintConfig = project.rootDir.resolve("gradle/lint.xml")

    checkReleaseBuilds = false
    checkGeneratedSources = false
    checkTestSources = false
    checkDependencies = true
    ignoreTestSources = true
    abortOnError = true
    warningsAsErrors = true

    // Temporary workaround: Compose lint detector ComposableFlowOperatorDetector crashes with Kotlin metadata 2.1.0
    // Disable the specific check until Compose lint supports metadata 2.1.0
    // See build failure message suggesting: disable "FlowOperatorInvokedInComposition"
    disable.addAll(
        listOf(
            "FlowOperatorInvokedInComposition",
            "StateFlowValueCalledInComposition",
            "UnknownIssueId",
        ),
    )

    project.dependencies.addIfNotNull("lintChecks", project.getBundleDependenciesOrNull("lint"))
}
