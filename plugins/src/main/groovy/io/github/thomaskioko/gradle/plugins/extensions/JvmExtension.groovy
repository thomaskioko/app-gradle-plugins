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

import io.github.thomaskioko.gradle.plugins.setup.LintSetupKt
import org.gradle.api.Project

/**
 * Configures JVM-specific options on a module that has applied the {@code jvm} plugin.
 *
 * <p>Reachable through {@code scaffold {}} once the {@code jvm} convention plugin is applied. Use
 * this for pure JVM modules; multiplatform modules with a JVM target use
 * {@link BaseExtension#addJvmTarget} instead.</p>
 *
 * <h2>Usage</h2>
 * <pre>
 * scaffold {
 *   useAndroidLint()
 * }
 * </pre>
 */
abstract class JvmExtension {

    private final Project project

    /**
     * Creates the extension for one project. Gradle calls this constructor and passes the project
     * the extension is attached to.
     *
     * @param project the Gradle project this extension is attached to.
     */
    JvmExtension(Project project) {
        this.project = project
    }

    /**
     * Applies the standalone Android Lint plugin ({@code com.android.lint}) to the JVM module.
     *
     * <p>Use this when a JVM-only module ships custom lint rules or runs the project's lint
     * baselines without an Android target. The setup helper wires the lint plugin's reporting,
     * baseline, and {@code lintOptions} configuration to the project's defaults.</p>
     *
     * <h2>Usage</h2>
     * <pre>
     * scaffold {
     *   useAndroidLint()
     * }
     * </pre>
     */
    final void useAndroidLint() {
        project.plugins.apply('com.android.lint')

        LintSetupKt.setupStandaloneLint(project)
    }
}
