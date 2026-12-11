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

import io.github.thomaskioko.gradle.plugins.extensions.MetricsExtension
import io.github.thomaskioko.gradle.tasks.CollectMetricsTask
import org.gradle.api.Plugin
import org.gradle.api.Project

/**
 * Collects the metric series of a `metrics` branch into the JSON files of a metrics site.
 *
 * Apply this plugin on the root project only. The plugin creates the top-level `metrics {}`
 * extension ([io.github.thomaskioko.gradle.plugins.extensions.MetricsExtension]) and registers
 * `collectMetrics`, which reads each series file under `seriesDir` and writes `overview.json`,
 * `benchmarks.json`, `size.json` and `build-times.json` to `outputDir`. It also reads the job times
 * of one workflow from the GitHub Actions API and writes `ci.json` there.
 *
 * ```kotlin
 * plugins {
 *   id("io.github.thomaskioko.gradle.plugins.metrics")
 * }
 *
 * metrics {
 *   seriesDir.set(layout.projectDirectory.dir("build/metrics-branch"))
 * }
 * ```
 */
public class MetricsPlugin : Plugin<Project> {

    /**
     * Creates `metrics {}` and registers `collectMetrics`.
     *
     * @throws IllegalArgumentException if applied to anything other than the root project.
     */
    override fun apply(target: Project): Unit = with(target) {
        require(path == isolated.rootProject.path) {
            "The metrics plugin applies to the root project only. Apply it in the root build.gradle.kts, not in '$path'."
        }

        val extension = extensions.create("metrics", MetricsExtension::class.java)
        extension.seriesDir.convention(layout.projectDirectory.dir("build/metrics-branch"))
        extension.outputDir.convention(layout.buildDirectory.dir("metrics-site/data"))
        extension.ci.workflow.convention("ci.yml")
        extension.ci.branch.convention("main")
        extension.sections.set(CollectMetricsTask.DEFAULT_SECTIONS)
        extension.ci.days.convention(365)
        extension.ci.cacheDir.convention(layout.projectDirectory.dir(".metrics-cache/ci"))

        tasks.register("collectMetrics", CollectMetricsTask::class.java) { task ->
            task.group = "metrics"
            task.description = "Writes the JSON files of the metrics site from the series files of the metrics branch and the CI job times of GitHub Actions"
            task.seriesDir.set(extension.seriesDir)
            task.outputDir.set(extension.outputDir)
            task.repository.set(extension.ci.repository)
            task.workflow.set(extension.ci.workflow)
            task.branch.set(extension.ci.branch)
            task.sections.set(extension.sections)
            task.workflowGroups.set(extension.ci.workflowGroups)
            task.days.set(extension.ci.days)
            task.cacheDir.set(extension.ci.cacheDir)
            task.githubToken.set(providers.environmentVariable("GITHUB_TOKEN"))
            task.apiUrl.set(providers.environmentVariable("GITHUB_API_URL").orElse("https://api.github.com"))
        }
    }
}
