/*
 * Copyright 2027 Thomas Kioko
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

import java.nio.file.Files
import javax.inject.Inject
import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.ConfigurableFileTree
import org.gradle.api.file.Directory
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileCollection
import org.gradle.api.file.FileTreeElement
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.Property
import org.gradle.api.specs.Spec
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputFiles
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * Gradle task that writes the Kotlin, Swift and Android resource files from a token file. The design
 * tokens plugin registers it as {@code generateDesignTokens}.
 *
 * <p>The task writes into the source tree, so the files can be committed. Each file it writes names
 * the task in a comment at the top: on the first line, or on the second line of an XML file. It
 * deletes a file with that comment when the token file no longer gives it, and it deletes no other
 * file.</p>
 */
@DisableCachingByDefault(because = 'Writes into the source tree of the repository')
abstract class GenerateDesignTokensTask extends DefaultTask {

    /**
     * Creates the task and sets its description and group.
     */
    GenerateDesignTokensTask() {
        description = 'Generates Kotlin, Swift and Android XML values from the design tokens'
        group = 'build'
    }

    /**
     * The token file.
     *
     * @return the token file property.
     */
    @InputFile
    @PathSensitive(PathSensitivity.NONE)
    abstract RegularFileProperty getTokensFile()

    /**
     * The package of the Kotlin files.
     *
     * @return the package name property.
     */
    @Input
    abstract Property<String> getPackageName()

    /**
     * The folder for the Swift files, relative to {@link #getRootDirectory}. The task writes no
     * Swift file when it is not set.
     *
     * @return the Swift folder property.
     */
    @Input
    @Optional
    abstract Property<String> getSwiftPath()

    /**
     * The folder of the root project.
     *
     * @return the root folder property.
     */
    @Internal
    abstract DirectoryProperty getRootDirectory()

    /**
     * The source folder for the Kotlin files, without the package folders.
     *
     * @return the Kotlin folder property.
     */
    @Internal
    abstract DirectoryProperty getKotlinDirectory()

    /**
     * The Android resource folder.
     *
     * @return the resource folder property.
     */
    @Internal
    abstract DirectoryProperty getResourceDirectory()

    /**
     * Creates the file trees of the folders that the task writes into.
     *
     * @return the object factory of the project.
     */
    @Inject
    protected abstract ObjectFactory getObjects()

    /**
     * The files in the output folders that this task wrote.
     *
     * @return the generated files.
     */
    @OutputFiles
    FileCollection getGeneratedFiles() {
        ConfigurableFileCollection trees = objects.fileCollection().from(
            generatedTree(kotlinDirectory, '**/*.kt'),
            generatedTree(resourceDirectory, "values*/${DesignTokensXmlWriter.FILE_NAME}".toString()),
        )
        if (swiftPath.isPresent()) {
            trees.from(generatedTree(rootDirectory.dir(swiftPath.get()), '*.swift'))
        }
        return trees
    }

    private ConfigurableFileTree generatedTree(Object directory, String pattern) {
        Spec<FileTreeElement> handWritten = { FileTreeElement element ->
            !element.directory && !DesignTokensHeader.isIn(element.file)
        } as Spec<FileTreeElement>
        ConfigurableFileTree tree = objects.fileTree().from(directory)
        tree.include(pattern)
        tree.exclude(handWritten)
        return tree
    }

    /**
     * Reads the token file, writes the generated files and deletes the ones that are no longer
     * generated.
     */
    @TaskAction
    void generate() {
        DesignTokens tokens = DesignTokensReader.read(tokensFile.get().asFile.getText('UTF-8'))
        String pkg = packageName.get()

        Map<File, String> files = [:]
        add(files, kotlinDirectory.get().dir(pkg.replace('.', '/')), DesignTokensKotlinWriter.files(tokens, pkg))
        add(files, resourceDirectory.get(), DesignTokensXmlWriter.files(tokens))
        if (swiftPath.isPresent()) {
            add(files, rootDirectory.get().dir(swiftPath.get()), DesignTokensSwiftWriter.files(tokens))
        }

        generatedFiles.files.findAll { File file -> !files.containsKey(file) }.each { File file -> Files.delete(file.toPath()) }
        files.each { File file, String text ->
            file.parentFile.mkdirs()
            file.setText(text, 'UTF-8')
        }
    }

    private static void add(Map<File, String> files, Directory directory, Map<String, String> texts) {
        texts.each { String path, String text -> files.put(directory.file(path).asFile, text) }
    }
}
