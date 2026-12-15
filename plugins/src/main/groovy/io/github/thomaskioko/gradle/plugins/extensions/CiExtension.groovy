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
 * The {@code ci {}} block of {@code metrics {}}. It selects the workflow whose job times
 * {@code collectMetrics} reads from the GitHub Actions API and writes to {@code ci.json}, and the
 * groups of workflows whose job times it writes to a file of each group.
 *
 * <p>The task reads the token from the {@code GITHUB_TOKEN} environment variable. Without a token, or
 * without a {@link #getRepository()}, it writes {@code ci.json} with an empty {@code jobs} list and
 * logs one warning.</p>
 *
 * <h2>Usage</h2>
 * <pre>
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
 * </pre>
 */
abstract class CiExtension {

    /**
     * The repository in {@code owner/name} form. Has no default.
     */
    abstract Property<String> getRepository()

    /**
     * The file name of the workflow. Defaults to {@code ci.yml}.
     */
    abstract Property<String> getWorkflow()

    /**
     * The branch whose runs the task reads. Defaults to {@code main}.
     */
    abstract Property<String> getBranch()

    /**
     * Maps an output file name to the file names of the workflows whose jobs the task writes there,
     * from runs on any branch or tag. Each job name starts with the name of its workflow, as in
     * {@code Release Android / build}. Defaults to an empty map.
     */
    abstract MapProperty<String, List<String>> getWorkflowGroups()

    /**
     * How many days back the task reads runs. Defaults to 365.
     */
    abstract Property<Integer> getDays()

    /**
     * Folder that keeps one file for each finished run attempt, so the next build does not ask the
     * API for it again. Defaults to {@code .metrics-cache/ci} in the root project.
     */
    abstract DirectoryProperty getCacheDir()
}
