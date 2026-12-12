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

import com.android.build.api.variant.AndroidComponentsExtension
import com.android.build.api.variant.Variant
import org.gradle.api.Action
import org.gradle.api.Project
import org.gradle.api.Task

/**
 * The task disabling that the Android, JVM and multiplatform modules share.
 */
final class DisableTasksCore {

    /**
     * Default variant to keep active during debug-only builds.
     */
    public static final String DEFAULT_ACTIVE_VARIANT = 'debug'

    /**
     * Compose compiler reporting tasks disabled when {@code debugOnly=true}. Shared by Android app
     * and KMP.
     */
    public static final List<String> COMPOSE_TASKS_TO_DISABLE_FOR_DEBUG_ONLY = List.of(
        'generateComposeCompilerReports',
        'generateComposeCompilerMetrics',
    )

    /**
     * Device and connected test tasks disabled when {@code debugOnly=true}. Shared by Android app
     * and KMP.
     */
    public static final List<String> TEST_TASKS_TO_DISABLE_FOR_DEBUG_ONLY = List.of(
        'connectedAndroidTest',
        'deviceAndroidTest',
    )

    private DisableTasksCore() {
    }

    /**
     * Disables Android tasks for all variants except the specified variant to keep.
     *
     * <p>The {@code {VARIANT}} placeholder is replaced with the actual variant name (capitalized)
     * to create variant-specific task names. This allows for flexible task disabling across
     * different build types.</p>
     *
     * @param project the project that holds the tasks.
     * @param names the task names to disable, with support for the {@code {VARIANT}} placeholder.
     * @param variantToKeep the variant name to preserve (e.g., "debug"), empty means disable for
     *   all variants.
     */
    static void disableAndroidTasks(Project project, List<String> names, String variantToKeep) {
        project.extensions.configure('androidComponents', (AndroidComponentsExtension components) -> {
            Action<Variant> disableForVariant = (Variant variant) -> {
                if (variant.name != variantToKeep) {
                    List<String> variantAwareNames = new ArrayList<String>()
                    for (String taskName : names) {
                        variantAwareNames.add(taskName.replace('{VARIANT}', Extensions.capitalizeFirst(variant.name)))
                    }
                    disableTasks(project, variantAwareNames)
                }
            }
            components.onVariants(components.selector().all(), disableForVariant)
        })
    }

    /**
     * Disables tasks by name, prefixing each disabled task's description with {@code DISABLED:} so
     * the reason is visible in {@code ./gradlew tasks}.
     *
     * <p>Tolerates names that match no task, since it filters inside {@code tasks.configureEach}
     * rather than resolving through {@code tasks.named}.</p>
     *
     * @param project the project that holds the tasks.
     * @param names the exact task names to disable.
     */
    static void disableTasks(Project project, List<String> names) {
        if (names.isEmpty()) return

        Set<String> taskNamesToDisable = new LinkedHashSet<String>(names)

        project.tasks.configureEach((Task task) -> {
            if (taskNamesToDisable.contains(task.name)) {
                task.enabled = false
                String description = task.description
                task.description = 'DISABLED: ' + (description != null ? description : 'No description')
            }
        })
    }
}
