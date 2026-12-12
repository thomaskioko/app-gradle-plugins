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
 * The tasks that Android application and library modules disable.
 */
final class AndroidDisableTasks {

    /**
     * Tasks that are always disabled for Android libraries.
     * Modern AGP consumes library modules as individual elements, not bundled AARs.
     */
    private static final List<String> ANDROID_LIBRARY_TASKS_TO_DISABLE = List.of(
        'assemble',
        'assemble{VARIANT}',
        'bundle{VARIANT}Aar',
    )

    /**
     * Lint tasks disabled for Android libraries.
     * Removes lint reporting from libraries since we have aggregated reporting at the app level.
     */
    private static final List<String> ANDROID_LIBRARY_LINT_TASKS_TO_DISABLE = List.of(
        // report
        'lint',
        'lint{VARIANT}',
        'lintReport{VARIANT}',
        'copy{VARIANT}LintReports',
        // fix
        'lintFix',
        'lintFix{VARIANT}',
        // baseline
        'updateLintBaseline',
        'updateLintBaseline{VARIANT}',
    )

    /**
     * Lint analyze tasks disabled for all variants except one (typically debug is kept).
     * Only run lint analysis on one variant to avoid duplicate work.
     */
    private static final List<String> ANDROID_LIBRARY_LINT_TASKS_TO_DISABLE_EXCEPT_ONE_VARIANT = List.of(
        // analyze
        'lintAnalyze{VARIANT}',
    )

    /**
     * Lint tasks disabled for all variants except one (typically debug is kept) in Android apps.
     */
    private static final List<String> ANDROID_APP_LINT_TASKS_TO_DISABLE_EXCEPT_ONE_VARIANT = List.of(
        // analyze
        'lintAnalyze{VARIANT}',
        // report
        'lint{VARIANT}',
        'lintReport{VARIANT}',
        'copy{VARIANT}LintReports',
        // fix
        'lintFix{VARIANT}',
        // baseline
        'updateLintBaseline{VARIANT}',
    )

    /**
     * Disables all release variant tasks including:
     * - Assembly (APK building)
     * - Bundling (AAB creation)
     * - Installation tasks
     */
    private static final List<String> ANDROID_APP_TASKS_TO_DISABLE_FOR_DEBUG_ONLY = List.of(
        'assemble{VARIANT}',
        'bundle{VARIANT}',
        'install{VARIANT}',
    )

    private AndroidDisableTasks() {
    }

    /**
     * Disables Android application tasks.
     *
     * <p>Always disables:</p>
     * <ul>
     *   <li>Lint tasks for non-debug variants (avoid duplicate work)</li>
     * </ul>
     *
     * <p>When debugOnly=true, additionally disables:</p>
     * <ul>
     *   <li>Release variant assembly, bundling, and installation</li>
     *   <li>Compose compiler reports</li>
     *   <li>Device/connected tests</li>
     * </ul>
     *
     * @param project the project whose tasks are disabled.
     */
    static void disableAndroidApplicationTasks(Project project) {
        // Always disable lint for non-debug variants
        DisableTasksCore.disableAndroidTasks(project, ANDROID_APP_LINT_TASKS_TO_DISABLE_EXCEPT_ONE_VARIANT, DisableTasksCore.DEFAULT_ACTIVE_VARIANT)

        // Conditionally disable builds and tests
        if (GradlePropertiesExtensions.isDebugOnlyBuild(project)) {
            DisableTasksCore.disableAndroidTasks(project, ANDROID_APP_TASKS_TO_DISABLE_FOR_DEBUG_ONLY, DisableTasksCore.DEFAULT_ACTIVE_VARIANT)
            DisableTasksCore.disableTasks(project, DisableTasksCore.COMPOSE_TASKS_TO_DISABLE_FOR_DEBUG_ONLY)
            DisableTasksCore.disableTasks(project, DisableTasksCore.TEST_TASKS_TO_DISABLE_FOR_DEBUG_ONLY)
        }
    }

    /**
     * Disables Android library tasks.
     *
     * <p>Always disables:</p>
     * <ul>
     *   <li>Assembly and AAR bundling for non-debug variants (libraries consumed as individual
     *   elements by AGP)</li>
     *   <li>All lint reporting and fixing tasks (lint is aggregated at app level)</li>
     *   <li>Lint analysis for non-debug variants (avoid duplicate work)</li>
     * </ul>
     *
     * <p>When debugOnly=true, additionally disables:</p>
     * <ul>
     *   <li>Compose compiler reports</li>
     * </ul>
     *
     * @param project the project whose tasks are disabled.
     */
    static void disableAndroidLibraryTasks(Project project) {
        // Always disable AAR tasks for non-debug variants
        DisableTasksCore.disableAndroidTasks(project, ANDROID_LIBRARY_TASKS_TO_DISABLE, DisableTasksCore.DEFAULT_ACTIVE_VARIANT)

        // Always disable lint reports - aggregated at app level
        DisableTasksCore.disableAndroidTasks(project, ANDROID_LIBRARY_LINT_TASKS_TO_DISABLE, DisableTasksCore.DEFAULT_ACTIVE_VARIANT)

        // Always disable lint analysis for non-debug variants
        DisableTasksCore.disableAndroidTasks(project, ANDROID_LIBRARY_LINT_TASKS_TO_DISABLE_EXCEPT_ONE_VARIANT, DisableTasksCore.DEFAULT_ACTIVE_VARIANT)

        // Conditionally disable compose reports
        if (GradlePropertiesExtensions.isDebugOnlyBuild(project)) {
            DisableTasksCore.disableTasks(project, DisableTasksCore.COMPOSE_TASKS_TO_DISABLE_FOR_DEBUG_ONLY)
        }
    }
}
