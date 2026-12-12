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
package io.github.thomaskioko.gradle.tasks.release

import io.github.thomaskioko.gradle.plugins.utils.Versioning
import org.gradle.api.DefaultTask
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask

@UntrackedTask(because = 'Modifies version.txt in place')
abstract class BumpVersionTask extends DefaultTask {

    BumpVersionTask() {
        description = 'Bumps VERSION_NUMBER (major/minor/patch/beta) and updates BUILD_NUMBER in version.txt'
        group = 'versioning'
    }

    @Internal
    abstract RegularFileProperty getVersionFile()

    @Input
    abstract Property<String> getBumpType()

    @TaskAction
    void bump() {
        File file = versionFile.get().asFile
        if (!file.exists()) {
            throw new IllegalArgumentException("version.txt not found at ${file.path}")
        }

        String content = file.getText('UTF-8')
        Versioning versioning = Versioning.INSTANCE
        String currentVersion = versioning.parseVersion(content, file.path)
        int currentBuild = versioning.parseBuildNumber(content, file.path)
        String type = bumpType.get()

        if (type == 'beta') {
            int newBuild = versioning.nextBeta(currentVersion, currentBuild)
            versioning.writeVersionFile(file, content, currentVersion, newBuild)

            int betaIteration = newBuild - versioning.compute(currentVersion)
            logger.lifecycle("${currentVersion} beta ${betaIteration} (BUILD_NUMBER = ${currentBuild} -> ${newBuild})".toString())
        } else {
            String newVersion = versioning.bump(currentVersion, type)
            int newBuild = versioning.compute(newVersion)
            versioning.writeVersionFile(file, content, newVersion, newBuild)

            logger.lifecycle("${currentVersion} -> ${newVersion} (BUILD_NUMBER = ${newBuild})".toString())
        }
    }
}
