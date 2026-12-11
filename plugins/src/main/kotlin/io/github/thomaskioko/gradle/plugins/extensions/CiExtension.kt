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
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property

/**
 * The `ci {}` block of `metrics {}`. It selects the workflow whose job times `collectMetrics`
 * reads from the GitHub Actions API and writes to `ci.json`, and the groups of workflows whose job
 * times it writes to a file of each group.
 *
 * The task reads the token from the `GITHUB_TOKEN` environment variable. Without a token, or
 * without a [repository], it writes `ci.json` with an empty `jobs` list and logs one warning.
 *
 * ```kotlin
 * metrics {
 *   ci {
 *     repository.set("thomaskioko/tv-maniac")
 *     workflow.set("ci.yml")
 *     branch.set("main")
 *     workflowGroups.put("releases.json", listOf("release-android.yml", "release-ios.yml"))
 *     days.set(365)
 *     cacheDir.set(layout.projectDirectory.dir(".metrics-cache/ci"))
 *   }
 * }
 * ```
 *
 * @property repository The repository in `owner/name` form. Has no default.
 * @property workflow The file name of the workflow. Defaults to `ci.yml`.
 * @property branch The branch whose runs the task reads. Defaults to `main`.
 * @property workflowGroups Maps an output file name to the file names of the workflows whose jobs the
 *   task writes there, from runs on any branch or tag. Each job name starts with the name of its
 *   workflow, as in `Release Android / build`. Defaults to an empty map.
 * @property days How many days back the task reads runs. Defaults to 365.
 * @property cacheDir Folder that keeps one file for each finished run attempt, so the next build
 *   does not ask the API for it again. Defaults to `.metrics-cache/ci` in the root project.
 */
public abstract class CiExtension {

    public abstract val repository: Property<String>

    public abstract val workflow: Property<String>

    public abstract val branch: Property<String>

    public abstract val workflowGroups: MapProperty<String, List<String>>

    public abstract val days: Property<Int>

    public abstract val cacheDir: DirectoryProperty
}
