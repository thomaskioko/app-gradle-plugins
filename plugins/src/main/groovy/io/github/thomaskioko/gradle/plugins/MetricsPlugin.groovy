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
 * Collects the metric series of a {@code metrics} branch into the JSON files of a metrics site.
 *
 * <p>Apply this plugin on the root project only. The plugin creates the top-level {@code metrics {}}
 * extension ({@link io.github.thomaskioko.gradle.plugins.extensions.MetricsExtension}) and registers
 * {@code collectMetrics}, which reads each series file under {@code seriesDir} and writes
 * {@code overview.json}, {@code benchmarks.json}, {@code size.json} and {@code build-times.json} to
 * {@code outputDir}. It also reads the job times of one workflow from the GitHub Actions API and
 * writes {@code ci.json} there.</p>
 *
 * <h2>Usage</h2>
 * <pre>
 * plugins {
 *   id("io.github.thomaskioko.gradle.plugins.metrics")
 * }
 *
 * metrics {
 *   seriesDir.set(layout.projectDirectory.dir("build/metrics-branch"))
 * }
 * </pre>
 */
final class MetricsPlugin implements Plugin<Project> {

    /**
     * Creates {@code metrics {}} and registers {@code collectMetrics}.
     *
     * @param target the root project the plugin is applied to.
     * @throws IllegalArgumentException if applied to anything other than the root project.
     */
    @Override
    void apply(Project target) {
        if (target.path != target.isolated.rootProject.path) {
            throw new IllegalArgumentException(
                "The metrics plugin applies to the root project only. Apply it in the root build.gradle.kts, not in '${target.path}'.",
            )
        }

        MetricsExtension extension = target.extensions.create('metrics', MetricsExtension)
        extension.seriesDir.convention(target.layout.projectDirectory.dir('build/metrics-branch'))
        extension.outputDir.convention(target.layout.buildDirectory.dir('metrics-site/data'))
        extension.ci.workflow.convention('ci.yml')
        extension.ci.branch.convention('main')
        extension.sections.set(CollectMetricsTask.DEFAULT_SECTIONS)
        extension.ci.days.convention(365)
        extension.ci.cacheDir.convention(target.layout.projectDirectory.dir('.metrics-cache/ci'))

        target.tasks.register('collectMetrics', CollectMetricsTask, (CollectMetricsTask task) -> {
            task.group = 'metrics'
            task.description = 'Writes the JSON files of the metrics site from the series files of the metrics branch and the CI job times of GitHub Actions'
            task.seriesDir.set(extension.seriesDir)
            task.outputDir.set(extension.outputDir)
            task.repository.set(extension.ci.repository)
            task.workflow.set(extension.ci.workflow)
            task.branch.set(extension.ci.branch)
            task.sections.set(extension.sections)
            task.workflowGroups.set(extension.ci.workflowGroups)
            task.days.set(extension.ci.days)
            task.cacheDir.set(extension.ci.cacheDir)
            task.githubToken.set(target.providers.environmentVariable('GITHUB_TOKEN'))
            task.apiUrl.set(target.providers.environmentVariable('GITHUB_API_URL').orElse('https://api.github.com'))
        })
    }
}
