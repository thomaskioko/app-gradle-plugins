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
import javax.inject.Inject
import kotlin.io.FilesKt
import kotlin.text.StringsKt
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFile
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask
import org.gradle.process.ExecOperations
import org.gradle.process.ExecResult
import org.gradle.process.ExecSpec

/**
 * Gradle task that makes a release: it raises the version, writes the changelog with
 * {@code git-cliff}, commits, tags and pushes. A beta bump raises only the build number, commits
 * and pushes. With {@code dryRun}, it prints the next version, the tag and the changelog preview,
 * and changes nothing. {@code AppPlugin} registers it as {@code release}.
 */
@UntrackedTask(because = 'Modifies version.txt, CHANGELOG.md and creates git commit + tag')
abstract class ReleaseTask extends DefaultTask {

    private static final List<String> VALID_TYPES = ['major', 'minor', 'patch', 'beta'].asImmutable()
    private static final String GIT_CLIFF_INSTALL = 'Install it: brew install git-cliff\nSee: https://git-cliff.org/docs/installation'

    private final ExecOperations execOperations

    /**
     * Creates the task and sets its description and group.
     *
     * @param execOperations the service that runs {@code git} and {@code git-cliff}.
     */
    @Inject
    ReleaseTask(ExecOperations execOperations) {
        this.execOperations = execOperations
        description = 'Bumps version, updates changelog, commits, and tags.'
        group = 'versioning'
    }

    /**
     * The {@code version.txt} file that holds {@code VERSION_NUMBER} and {@code BUILD_NUMBER}.
     *
     * @return the version file property.
     */
    @Internal
    abstract RegularFileProperty getVersionFile()

    /**
     * The {@code CHANGELOG.md} file that {@code git-cliff} writes.
     *
     * @return the changelog file property.
     */
    @Internal
    abstract RegularFileProperty getChangelogFile()

    /**
     * The {@code cliff.toml} file passed to {@code git-cliff} when it exists.
     *
     * @return the configuration file property.
     */
    @Internal
    abstract RegularFileProperty getCliffConfigFile()

    /**
     * The folder of the root project, which holds the git repository.
     *
     * @return the project folder property.
     */
    @Internal
    abstract DirectoryProperty getProjectDir()

    /**
     * The part of the version to raise: {@code major}, {@code minor}, {@code patch} or {@code beta}.
     *
     * @return the bump type property.
     */
    @Input
    abstract Property<String> getBumpType()

    /**
     * Whether the release is a beta release, which may come from a branch other than {@code main}
     * and gets a tag with the branch name.
     *
     * @return the beta property.
     */
    @Input
    abstract Property<Boolean> getBeta()

    /**
     * Whether to print what the release would do and change nothing.
     *
     * @return the dry run property.
     */
    @Input
    abstract Property<Boolean> getDryRun()

    /**
     * Checks the repository, then makes the release, or prints it for a dry run.
     *
     * @throws IllegalArgumentException if the bump type is not valid, a check fails, or
     *   {@code git-cliff} fails.
     * @throws IllegalStateException if {@code git-cliff} is not on the {@code PATH}.
     */
    @TaskAction
    void release() {
        requireGitCliff()

        if (!VALID_TYPES.contains(bumpType.get())) {
            throw new IllegalArgumentException("Invalid bump type '${bumpType.get()}'. Must be one of: ${VALID_TYPES.join(', ')}")
        }

        File file = versionFile.get().asFile
        if (!file.exists()) {
            throw new IllegalArgumentException("version.txt not found at ${file.path}")
        }

        String content = file.getText('UTF-8')
        Versioning versioning = Versioning.INSTANCE
        String currentVersion = versioning.parseVersion(content, file.path)
        int currentBuild = versioning.parseBuildNumber(content, file.path)
        String type = bumpType.get()
        String branch = currentBranch()

        if (type == 'beta') {
            int newBuild = versioning.nextBeta(currentVersion, currentBuild)

            if (dryRun.get()) {
                lifecycle("${currentVersion} beta (BUILD_NUMBER = ${currentBuild} -> ${newBuild})")
                lifecycle('Dry run complete. No files modified, no commits created.')
                return
            }

            versioning.writeVersionFile(file, content, currentVersion, newBuild)
            git('add', file.absolutePath)
            git('commit', '-m', "chore: bump beta build number to ${newBuild}".toString())
            git('push', 'origin', branch)

            lifecycle("${currentVersion} beta (BUILD_NUMBER = ${currentBuild} -> ${newBuild})")
            lifecycle("Pushed to origin/${branch}.")
            return
        }

        boolean isBeta = beta.get()
        String newVersion = versioning.bump(currentVersion, type)
        int newBuild = versioning.compute(newVersion)
        String tag = buildTag(newVersion, isBeta, branch)

        runChecks(FilesKt.toRelativeString(file, projectDir.get().asFile), tag, isBeta, branch)

        List<String> recentTags = recentReleaseTags()
        if (!recentTags.isEmpty()) {
            lifecycle("Recent releases: ${recentTags.join(', ')}")
        }

        if (dryRun.get()) {
            printDryRun(currentVersion, newVersion, tag)
            return
        }

        versioning.writeVersionFile(file, content, newVersion, newBuild)

        File changelog = changelogFile.get().asFile
        generateChangelog(changelog, tag)

        git('add', file.absolutePath)
        git('add', changelog.absolutePath)
        git('commit', '-m', "release: ${tag}".toString())
        git('tag', '-a', tag, '-m', "Release ${tag}".toString())
        git('push', 'origin', branch, '--tags')

        lifecycle("${currentVersion} -> ${newVersion} (BUILD_NUMBER = ${newBuild})")
        lifecycle("Pushed ${tag} to origin/${branch}.")
    }

    /**
     * Builds the git tag of a release.
     *
     * @param versionName the new version, such as {@code 0.2.0}.
     * @param isBeta whether the release is a beta release.
     * @param branch the branch the release is made from; a beta tag carries its name.
     * @return {@code v0.2.0}, or {@code v0.2.0-beta.feature-auth} for a beta release from {@code feature/auth}.
     */
    static String buildTag(String versionName, boolean isBeta, String branch) {
        return isBeta ? "v${versionName}-beta.${sanitizeBranchForTag(branch)}".toString() : "v${versionName}".toString()
    }

    /**
     * Turns a branch name into text that a git tag accepts.
     *
     * @param branch the branch name, such as {@code fix/bug~1:test}.
     * @return the name with each other character replaced by a hyphen, runs of hyphens merged, and
     *   no hyphen at either end, such as {@code fix-bug-1-test}.
     */
    static String sanitizeBranchForTag(String branch) {
        return branch.replaceAll('[^a-zA-Z0-9._-]', '-').replaceAll('-{2,}', '-').replaceAll('^-|-$', '')
    }

    /**
     * Reads the paths from one line of {@code git status --porcelain}.
     *
     * @param line the status line, such as {@code R  old.kt -> new.kt}.
     * @return the path, or the old and the new path of a rename; empty for a line of fewer than three characters.
     */
    static List<String> parsePorcelainPaths(String line) {
        if (line.length() < 3) {
            return []
        }
        String path = line.substring(3)
        return path.contains(' -> ') ? path.split(' -> ', -1).toList() : [path]
    }

    private void lifecycle(Object message) {
        logger.lifecycle(message.toString())
    }

    private void printDryRun(String currentVersion, String newVersion, String tag) {
        lifecycle("${currentVersion} → ${newVersion}")
        lifecycle("Tag: ${tag}")

        String preview = previewChangelog(tag)
        if (!StringsKt.isBlank(preview)) {
            lifecycle('Changelog preview:')
            lifecycle(preview)
        }

        lifecycle('Dry run complete. No files modified, no commits or tags created.')
    }

    private void runChecks(String versionFilePath, String tag, boolean isBeta, String branch) {
        if (!isBeta && branch != 'main') {
            throw new IllegalArgumentException("Must be on 'main' branch to release, currently on '${branch}'.")
        }

        List<String> dirty = StringsKt.lines(gitOutput('status', '--porcelain')).findAll { String line ->
            !StringsKt.isBlank(line) && !parsePorcelainPaths(line).contains(versionFilePath)
        }
        if (!dirty.isEmpty()) {
            throw new IllegalArgumentException(
                "Working tree has uncommitted changes:\n${dirty.join('\n')}\nCommit or stash them before releasing.",
            )
        }

        git('fetch', '--tags')
        ExecResult fetchResult = execOperations.exec((ExecSpec process) -> {
            process.commandLine('git', 'fetch', 'origin', branch)
            process.ignoreExitValue = true
        })
        if (fetchResult.exitValue != 0) {
            lifecycle("Remote branch 'origin/${branch}' not found, pushing branch to origin.")
            git('push', '-u', 'origin', branch)
        }

        String missingCommits = gitOutput('rev-list', '--count', "HEAD..origin/${branch}".toString())
        if (missingCommits != '0') {
            throw new IllegalArgumentException("Local branch is ${missingCommits} commit(s) behind origin/${branch}. Pull before releasing.")
        }

        String existing = gitOutput('tag', '--list', tag)
        if (!StringsKt.isBlank(existing)) {
            throw new IllegalArgumentException("Tag '${tag}' already exists. Choose a different version or delete the existing tag.")
        }
    }

    private List<String> recentReleaseTags() {
        return StringsKt.lines(gitOutput('tag', '--list', 'v*', '--sort=-version:refname'))
            .findAll { String line -> !StringsKt.isBlank(line) }
            .take(5)
    }

    private void requireGitCliff() {
        ByteArrayOutputStream output = new ByteArrayOutputStream()
        ByteArrayOutputStream errOutput = new ByteArrayOutputStream()
        ExecResult result
        try {
            result = execOperations.exec((ExecSpec process) -> {
                process.commandLine('git-cliff', '--version')
                process.standardOutput = output
                process.errorOutput = errOutput
                process.ignoreExitValue = true
            })
        } catch (IllegalArgumentException e) {
            throw e
        } catch (Exception e) {
            throw new IllegalStateException("git-cliff is required but not found on PATH. ${GIT_CLIFF_INSTALL}", e)
        }
        if (result.exitValue != 0) {
            throw new IllegalArgumentException("git-cliff is required but returned exit code ${result.exitValue}. ${GIT_CLIFF_INSTALL}")
        }
    }

    private List<String> cliffConfigArgs() {
        RegularFile settings = cliffConfigFile.orNull
        File settingsFile = settings?.asFile
        return settingsFile != null && settingsFile.exists() ? ['--config', settingsFile.absolutePath] : []
    }

    private String previewChangelog(String tag) {
        ByteArrayOutputStream output = new ByteArrayOutputStream()
        ByteArrayOutputStream errOutput = new ByteArrayOutputStream()
        List<String> command = ['git-cliff']
        command.addAll(cliffConfigArgs())
        command.addAll(['--unreleased', '--tag', tag, '--strip', 'header'])
        ExecResult result = execOperations.exec((ExecSpec process) -> {
            process.commandLine(command)
            process.standardOutput = output
            process.errorOutput = errOutput
            process.ignoreExitValue = true
        })
        if (result.exitValue != 0) {
            String stderr = trimmed(errOutput)
            logger.warn("git-cliff preview failed (exit ${result.exitValue}): ${stderr}".toString())
            return ''
        }
        return trimmed(output)
    }

    private void generateChangelog(File file, String tag) {
        ByteArrayOutputStream errOutput = new ByteArrayOutputStream()
        List<String> command = ['git-cliff']
        command.addAll(cliffConfigArgs())
        command.addAll(['--tag', tag, '-o', file.absolutePath])
        ExecResult result = execOperations.exec((ExecSpec process) -> {
            process.commandLine(command)
            process.errorOutput = errOutput
            process.ignoreExitValue = true
        })
        if (result.exitValue != 0) {
            throw new IllegalArgumentException("git-cliff failed (exit ${result.exitValue}): ${trimmed(errOutput)}")
        }
    }

    private String currentBranch() {
        return gitOutput('rev-parse', '--abbrev-ref', 'HEAD')
    }

    private String gitOutput(String... args) {
        ByteArrayOutputStream output = new ByteArrayOutputStream()
        List<String> command = ['git']
        command.addAll(args)
        execOperations.exec((ExecSpec process) -> {
            process.commandLine(command)
            process.standardOutput = output
        })
        return trimmed(output)
    }

    private void git(String... args) {
        List<String> command = ['git']
        command.addAll(args)
        execOperations.exec((ExecSpec process) -> {
            process.commandLine(command)
        })
    }

    private static String trimmed(ByteArrayOutputStream stream) {
        return StringsKt.trim((CharSequence) stream.toString()).toString()
    }
}
