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
package io.github.thomaskioko.gradle.plugins.utils

import org.gradle.api.Project

/**
 * The tasks that Kotlin Multiplatform modules disable.
 */
final class KmpDisableTasks {

    /**
     * Disables cross-platform test execution and Maven publication tasks.
     */
    private static final List<String> KMP_TASKS_TO_DISABLE_FOR_DEBUG_ONLY = List.of(
        'allTests',
        'publishAllPublicationsToMavenLocalRepository',
    )

    /**
     * iOS-specific tasks disabled when iOS targets are not enabled.
     */
    private static final List<String> IOS_TASKS_TO_DISABLE = List.of(
        // iOS linking tasks (final framework creation)
        'linkDebugFrameworkIosArm64',
        'linkReleaseFrameworkIosArm64',
        'linkDebugFrameworkIosSimulatorArm64',
        'linkReleaseFrameworkIosSimulatorArm64',
        // iOS test execution tasks
        'iosArm64Test',
        'iosSimulatorArm64Test',
        // iOS assembly tasks
        'assembleIosArm64',
        'assembleIosSimulatorArm64',
        // iOS XCFramework tasks
        'assembleDebugXCFramework',
        'assembleReleaseXCFramework',
        'assembleXCFramework',
    )

    private KmpDisableTasks() {
    }

    /**
     * Disables Kotlin Multiplatform tasks when in debug-only mode.
     *
     * <p>When debugOnly=true, disables:</p>
     * <ul>
     *   <li>All platform tests (keeps only unit tests)</li>
     *   <li>Maven publication tasks</li>
     *   <li>Compose compiler reports</li>
     *   <li>Device/connected tests</li>
     * </ul>
     *
     * <p>When iOS targets are not enabled, additionally disables:</p>
     * <ul>
     *   <li>iOS linking, assembly, and framework tasks</li>
     * </ul>
     *
     * @param project the project whose tasks are disabled.
     */
    static void disableMultiplatformTasks(Project project) {
        if (GradlePropertiesExtensions.isDebugOnlyBuild(project)) {
            DisableTasksCore.disableTasks(project, KMP_TASKS_TO_DISABLE_FOR_DEBUG_ONLY)
            DisableTasksCore.disableTasks(project, DisableTasksCore.COMPOSE_TASKS_TO_DISABLE_FOR_DEBUG_ONLY)
            DisableTasksCore.disableTasks(project, DisableTasksCore.TEST_TASKS_TO_DISABLE_FOR_DEBUG_ONLY)
        }

        // Disable iOS tasks when iOS targets are not enabled
        if (!GradlePropertiesExtensions.isIosDebugBuildEnabled(project)) {
            DisableTasksCore.disableTasks(project, IOS_TASKS_TO_DISABLE)
        }
    }
}
