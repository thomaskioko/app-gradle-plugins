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
package io.github.thomaskioko.gradle.plugins.setup

import io.github.thomaskioko.gradle.tasks.RethrowCopyError
import java.nio.file.Files
import kotlin.io.FilesKt
import kotlin.text.StringsKt
import org.gradle.api.Action
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.logging.Logger
import org.jetbrains.kotlin.gradle.plugin.mpp.apple.SymbolicLinkToFrameworkTask

/**
 * Links the iOS framework of a module for the SwiftUI previews of a Swift package.
 *
 * <p>Xcode builds the previews of a package in a products folder of their own. The Kotlin Gradle
 * plugin links the framework only in the products folder of the app, so a package preview cannot
 * find it.</p>
 */
final class PreviewLinkSetup {

    private static final String LINK_TASK_PREFIX = 'symbolicLinkToAssemble'
    private static final String LINK_TASK_MIDDLE = 'AppleFrameworkForXcode'
    private static final String CONFIGURED = 'io.github.thomaskioko.previewLink'

    private PreviewLinkSetup() {
    }

    /**
     * Makes each task that links a simulator framework for Xcode also link it for the previews, and
     * copy its resource bundles there. A release archive has no simulator framework, so it is not
     * affected.
     *
     * @param project the module that builds the framework.
     */
    static void linkFrameworkForPreviews(Project project) {
        if (project.extensions.extraProperties.has(CONFIGURED)) return
        project.extensions.extraProperties.set(CONFIGURED, true)

        project.tasks.named((String name) -> isSimulatorLinkTask(name)).configureEach((Task task) -> {
            String binary = task.name.substring(LINK_TASK_PREFIX.length())
            String configuration = StringsKt.substringBefore(binary, LINK_TASK_MIDDLE, binary)
            String target = StringsKt.substringAfter(binary, LINK_TASK_MIDDLE, binary)
            File frameworkDir = project.layout.buildDirectory
                .dir("bin/${target.uncapitalize()}/${configuration.toLowerCase(Locale.ROOT)}Framework")
                .get().asFile

            task.dependsOn(StringsKt.removePrefix(task.name, 'symbolicLinkTo').uncapitalize())
            // Xcode can delete the preview folder while the link in the products folder stays.
            task.outputs.upToDateWhen { false }
            task.doLast(new LinkAction(frameworkDir))
        })
    }

    private static boolean isSimulatorLinkTask(String name) {
        return name.startsWith(LINK_TASK_PREFIX) && name.contains(LINK_TASK_MIDDLE) &&
            StringsKt.substringAfter(name, LINK_TASK_MIDDLE, '').contains('Simulator')
    }

    /**
     * Links a framework, and copies its resource bundles, to the products folder of the previews.
     * It logs a warning and links nothing when the framework is not in the derived data folder of
     * Xcode, because only previews need the link.
     *
     * @param framework the framework in {@code {derived data}/Build/Products/{configuration}-{platform}}.
     * @param frameworkDir the folder that holds the resource bundles of the framework.
     * @param schemeName the scheme to use when the name of the derived data folder has none, or {@code null}.
     * @param logger the logger that records the link or the warning.
     */
    static void link(File framework, File frameworkDir, String schemeName, Logger logger) {
        File productsDir = framework.parentFile
        File buildDir = productsDir?.parentFile?.parentFile
        File derivedData = buildDir?.parentFile
        if (derivedData == null || productsDir.parentFile.name != 'Products' || buildDir.name != 'Build' || !productsDir.name.contains('-')) {
            logger.warn('No preview link: {} is not in Build/Products/<configuration>-<platform>.', framework)
            return
        }
        String scheme = derivedData.name.contains('-') ? StringsKt.substringBeforeLast(derivedData.name, '-', derivedData.name) : schemeName
        if (scheme == null) {
            logger.warn('No preview link: {} has no scheme name, and SCHEME_NAME is not set.', derivedData)
            return
        }

        String platform = StringsKt.substringAfterLast(productsDir.name, '-', productsDir.name)
        File previewDir = new File(buildDir, "Intermediates.noindex/Previews/$platform/$scheme/Products/${productsDir.name}")
        Files.createDirectories(previewDir.toPath())
        File link = new File(previewDir, framework.name)
        delete(link)
        Files.createSymbolicLink(link.toPath(), framework.toPath())
        for (File bundle : frameworkDir.listFiles()) {
            if (FilesKt.getExtension(bundle) != 'bundle') continue
            File copy = new File(previewDir, bundle.name)
            delete(copy)
            FilesKt.copyRecursively(bundle, copy, true, new RethrowCopyError())
        }
        logger.lifecycle('Preview link: {} -> {}', link, framework)
    }

    private static void delete(File file) {
        // deleteDir() follows a link and empties the folder behind it.
        if (Files.isSymbolicLink(file.toPath()) || !file.directory) {
            Files.deleteIfExists(file.toPath())
        } else {
            file.deleteDir()
        }
    }

    private static final class LinkAction implements Action<Task>, Serializable {

        private static final long serialVersionUID = 1L

        private final File frameworkDir

        private LinkAction(File frameworkDir) {
            this.frameworkDir = frameworkDir
        }

        @Override
        void execute(Task task) {
            File framework = ((SymbolicLinkToFrameworkTask) task).frameworkSymbolicLinkPath
            link(framework, frameworkDir, System.getenv('SCHEME_NAME'), task.logger)
        }
    }
}
