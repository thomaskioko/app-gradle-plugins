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

import org.gradle.api.file.DirectoryProperty

/**
 * The `metrics {}` block that configures the `collectMetrics` task.
 *
 * The task reads one JSON file for each series from [seriesDir], the checkout of the `metrics`
 * branch, and writes the JSON files of the site sections to [outputDir].
 *
 * ```kotlin
 * metrics {
 *   seriesDir.set(layout.projectDirectory.dir("build/metrics-branch"))
 *   outputDir.set(layout.buildDirectory.dir("metrics-site/data"))
 * }
 * ```
 *
 * @property seriesDir Folder that holds the series files, such as `performance/benchmarks.json`.
 *   A missing folder or file gives an empty series. Defaults to `build/metrics-branch` in the
 *   root project.
 * @property outputDir Folder that receives `overview.json`, `benchmarks.json`, `size.json` and
 *   `build-times.json`. Defaults to `build/metrics-site/data` in the root project.
 */
public abstract class MetricsExtension {

    public abstract val seriesDir: DirectoryProperty

    public abstract val outputDir: DirectoryProperty
}
