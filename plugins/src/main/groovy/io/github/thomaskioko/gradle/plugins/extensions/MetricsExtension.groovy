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

import org.gradle.api.Action
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.tasks.Nested

/**
 * The {@code metrics {}} block that configures the {@code collectMetrics} task.
 *
 * <p>The task reads one JSON file for each series from {@link #getSeriesDir()}, the checkout of the
 * {@code metrics} branch, and writes the JSON files of the site sections to {@link #getOutputDir()}.
 * It also writes {@code ci.json} with the job times of the workflow that {@link #getCi()} selects.</p>
 *
 * <h2>Usage</h2>
 * <pre>
 * metrics {
 *   seriesDir.set(layout.projectDirectory.dir("build/metrics-branch"))
 *   outputDir.set(layout.buildDirectory.dir("metrics-site/data"))
 *   ci {
 *     repository.set("thomaskioko/tv-maniac")
 *   }
 * }
 * </pre>
 */
abstract class MetricsExtension {

    /**
     * Folder that holds the series files, such as {@code performance/benchmarks.json}. A missing
     * folder or file gives an empty series. Defaults to {@code build/metrics-branch} in the root project.
     */
    abstract DirectoryProperty getSeriesDir()

    /**
     * Folder that receives {@code overview.json}, {@code ci.json}, one file for each section and one
     * for each workflow group. Defaults to {@code build/metrics-site/data} in the root project.
     */
    abstract DirectoryProperty getOutputDir()

    /**
     * Maps a section file name to the series files it holds. {@code overview.json} holds every series
     * of every section. Starts with {@code benchmarks.json}, {@code size.json} and
     * {@code build-times.json}; {@code put} adds a section, and {@code set} replaces them all.
     */
    abstract MapProperty<String, List<String>> getSections()

    /**
     * The workflow whose job times {@code collectMetrics} writes to {@code ci.json}.
     */
    @Nested
    abstract CiExtension getCi()

    /**
     * Configures the {@link #getCi()} block.
     *
     * @param action receives the {@link CiExtension} to configure.
     */
    final void ci(Action<? super CiExtension> action) {
        action.execute(getCi())
    }
}
