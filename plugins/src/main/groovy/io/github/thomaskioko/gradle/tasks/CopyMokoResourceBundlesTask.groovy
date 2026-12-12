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
package io.github.thomaskioko.gradle.tasks

import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import kotlin.io.FilesKt
import kotlin.io.OnErrorAction
import kotlin.jvm.functions.Function2
import kotlin.text.StringsKt
import org.gradle.api.file.FileCollection
import org.gradle.api.logging.Logger

/**
 * Copies .bundle resource directories from klib dependencies to an output directory.
 * This ensures moko-resources bundles are available at runtime for iOS test binaries,
 * not just for modules that directly apply the moko-resources plugin.
 */
final class CopyMokoResourceBundlesTask {

    private static final String RESOURCES_PREFIX = 'default/resources/'

    private CopyMokoResourceBundlesTask() {
    }

    /**
     * Finds the {@code .bundle} directories in the klibs and copies each one into the output folder.
     *
     * @param klibs the klib archives and unpacked klib folders to search.
     * @param outputDir the folder the bundles are copied into.
     * @param tempDir the folder the resources of packed klibs are extracted into.
     * @param logger the logger that records each copied bundle.
     */
    static void copyBundles(FileCollection klibs, File outputDir, File tempDir, Logger logger) {
        List<File> existing = new ArrayList<>()
        for (File klib : klibs.files) {
            if (klib.exists()) {
                existing.add(klib)
            }
        }
        List<File> bundles = new ArrayList<>()
        for (File klib : existing) {
            bundles.addAll(findBundles(klib, tempDir))
        }
        RethrowCopyError rethrow = new RethrowCopyError()
        for (File bundle : bundles) {
            File destination = new File(outputDir, bundle.name)
            FilesKt.copyRecursively(bundle, destination, true, rethrow)
            logger.info('Copied bundle {} to {}', bundle.name, destination)
        }
    }

    private static List<File> findBundles(File file, File tempDir) {
        if (file.isFile() && FilesKt.getExtension(file) == 'klib') {
            return findBundlesInPackedKlib(file, tempDir)
        }
        if (file.isDirectory()) {
            File resourcesDir = new File(file, 'default/resources')
            if (resourcesDir.isDirectory()) {
                return bundleDirectories(resourcesDir)
            }
        }
        return new ArrayList<File>()
    }

    private static List<File> findBundlesInPackedKlib(File klibFile, File tempDir) {
        File extractDir = new File(tempDir, FilesKt.getNameWithoutExtension(klibFile))

        try (ZipFile zf = new ZipFile(klibFile)) {
            boolean hasResources = false
            Enumeration<? extends ZipEntry> entries = zf.entries()
            while (entries.hasMoreElements()) {
                if (entries.nextElement().name.startsWith(RESOURCES_PREFIX)) {
                    hasResources = true
                    break
                }
            }
            if (!hasResources) return new ArrayList<File>()

            extractDir.mkdirs()
            Enumeration<? extends ZipEntry> resourceEntries = zf.entries()
            while (resourceEntries.hasMoreElements()) {
                ZipEntry entry = resourceEntries.nextElement()
                if (!entry.name.startsWith(RESOURCES_PREFIX)) continue
                File target = new File(extractDir, StringsKt.removePrefix(entry.name, RESOURCES_PREFIX))
                if (entry.isDirectory()) {
                    target.mkdirs()
                } else {
                    target.parentFile.mkdirs()
                    try (InputStream input = zf.getInputStream(entry); OutputStream output = new FileOutputStream(target)) {
                        input.transferTo(output)
                    }
                }
            }
        }

        return bundleDirectories(extractDir)
    }

    private static List<File> bundleDirectories(File directory) {
        List<File> bundles = new ArrayList<>()
        File[] children = directory.listFiles()
        if (children == null) return bundles
        for (File child : children) {
            if (child.isDirectory() && FilesKt.getExtension(child) == 'bundle') {
                bundles.add(child)
            }
        }
        return bundles
    }
}

/**
 * Rethrows each error of a recursive copy, as Kotlin's {@code copyRecursively} does by default.
 */
final class RethrowCopyError implements Function2<File, IOException, OnErrorAction> {

    /**
     * Throws the error of the copy.
     *
     * @param file the file that failed to copy.
     * @param exception the error of the copy.
     * @return never returns.
     */
    @Override
    OnErrorAction invoke(File file, IOException exception) {
        throw exception
    }
}
