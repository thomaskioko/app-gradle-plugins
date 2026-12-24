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

import com.squareup.kotlinpoet.ClassName
import com.squareup.kotlinpoet.FileSpec
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.ParameterizedTypeName
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.TypeSpec
import java.util.regex.Pattern
import javax.inject.Inject
import kotlin.Pair
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.Directory
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.ProjectLayout
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/**
 * Gradle task that generates the {@code StringResourceKey} and {@code PluralsResourceKey} sealed
 * classes from the {@code MR} sources that Moko Resources generates.
 */
@CacheableTask
abstract class MokoResourceGeneratorTask extends DefaultTask {

    private static final String MOKO_RESOURCES_PACKAGE = 'dev.icerock.moko.resources'
    private static final ClassName LAZY_CLASS = new ClassName('kotlin', 'Lazy')
    private static final Pattern PLAIN_KOTLIN_NAME = Pattern.compile('[\\p{L}\\p{Nl}\\p{Nd}_]+')
    private static final Pattern NOT_ALLOWED_IN_KOTLIN_NAME = Pattern.compile('[.;\\[\\]/<>:\\\\\\r\\n]')

    /**
     * Creates the task and sets the default package, source folder and output folder.
     *
     * @param layout the project layout that locates the build directory.
     */
    @Inject
    MokoResourceGeneratorTask(ProjectLayout layout) {
        description = 'Generates resource sealed classes from Moko resources'
        group = 'build'
        resourcePackage.convention('com.thomaskioko.tvmaniac.i18n')
        mokoGeneratedDir.convention(
            resourcePackage.flatMap((String pkg) -> {
                String packagePath = pkg.replace('.', '/')
                (Provider<Directory>) layout.buildDirectory.dir("generated/moko-resources/commonMain/src/${packagePath}".toString())
            }),
        )
        commonMainOutput.convention(layout.buildDirectory.dir('generated/resources'))
    }

    /**
     * The package of the {@code MR} class and of the generated sealed classes.
     *
     * @return the package property.
     */
    @Input
    abstract Property<String> getResourcePackage()

    /**
     * The folder with the {@code MR} sources that Moko Resources generates.
     *
     * @return the source folder property.
     */
    @InputFiles
    @PathSensitive(PathSensitivity.RELATIVE)
    abstract DirectoryProperty getMokoGeneratedDir()

    /**
     * The folder the sealed classes are written to.
     *
     * @return the output folder property.
     */
    @OutputDirectory
    abstract DirectoryProperty getCommonMainOutput()

    /**
     * Reads the string and plural keys from the {@code MR} sources and writes the two sealed classes.
     */
    @TaskAction
    void generate() {
        File outputDir = commonMainOutput.get().asFile
        File sourceDir = mokoGeneratedDir.get().asFile
        String packageName = resourcePackage.get()
        FileFilter kotlinFiles = (File file) -> file.name.endsWith('.kt')
        File[] found = sourceDir.listFiles(kotlinFiles)
        List<File> sources = found == null ? [] : found.toList()

        if (sources.isEmpty()) {
            logger.warn("No Moko generated sources found in ${sourceDir.absolutePath}".toString())
            return
        }

        ClassName mrClass = new ClassName(packageName, 'MR')
        Pair<List<String>, List<String>> keys = readKeys(sources)
        List<FileSpec> files = [
            stringResourceKeyFileSpec(packageName, keys.first, mrClass),
            pluralsResourceKeyFileSpec(packageName, keys.second, mrClass),
        ]

        outputDir.deleteDir()
        outputDir.mkdirs()
        files.each { FileSpec file -> file.writeTo(outputDir) }
    }

    /**
     * Reads the string keys and the plural keys that the {@code MR} sources declare.
     *
     * @param sources the {@code MR} source files.
     * @return the sorted string keys, then the sorted plural keys.
     */
    Pair<List<String>, List<String>> readKeys(List<File> sources) {
        MokoResourceKeys.read(sources)
    }

    /**
     * Turns a snake case resource key into the Pascal case name of its object.
     *
     * @param name the resource key, such as {@code button_error_retry}.
     * @return the object name, such as {@code ButtonErrorRetry}.
     */
    String toPascalCase(String name) {
        name.split('_').collect { String part ->
            part.isEmpty() ? part : Character.toUpperCase(part.charAt(0)).toString() + part.substring(1)
        }.join('')
    }

    /**
     * Builds the {@code StringResourceKey} file.
     *
     * @param packageName the package of the generated class.
     * @param stringKeys the string keys, one object for each.
     * @param mrClass the {@code MR} class the objects read from.
     * @return the file to write.
     */
    FileSpec stringResourceKeyFileSpec(String packageName, List<String> stringKeys, ClassName mrClass) {
        resourceKeyFileSpec(packageName, 'StringResourceKey', 'StringResource', 'strings', stringKeys, mrClass)
    }

    /**
     * Builds the {@code PluralsResourceKey} file.
     *
     * @param packageName the package of the generated class.
     * @param pluralKeys the plural keys, one object for each.
     * @param mrClass the {@code MR} class the objects read from.
     * @return the file to write.
     */
    FileSpec pluralsResourceKeyFileSpec(String packageName, List<String> pluralKeys, ClassName mrClass) {
        resourceKeyFileSpec(packageName, 'PluralsResourceKey', 'PluralsResource', 'plurals', pluralKeys, mrClass)
    }

    private String objectNameOf(String key) {
        String name = toPascalCase(key)
        if (name.isEmpty() || NOT_ALLOWED_IN_KOTLIN_NAME.matcher(key).find()) {
            throw new GradleException("The key '${key}' cannot be a Kotlin object name, even in backticks".toString())
        }
        name
    }

    private void failOnSharedObjectName(List<String> keys) {
        Map<String, List<String>> clashes = keys.groupBy { String key -> objectNameOf(key) }
            .findAll { String name, List<String> sameName -> sameName.size() > 1 }
        if (clashes.isEmpty()) return

        String details = clashes.collect { String name, List<String> sameName ->
            "'${sameName.join("', '")}' (${name})".toString()
        }.join(', ')
        throw new GradleException("These keys give the same Kotlin object name: ${details}. Rename the keys until each object name is unique".toString())
    }

    private static String backtickedUnlessPlain(String name) {
        PLAIN_KOTLIN_NAME.matcher(name).matches() ? name : "`${name}`".toString()
    }

    private FileSpec resourceKeyFileSpec(
        String packageName,
        String className,
        String resourceTypeName,
        String mrAccessor,
        List<String> keys,
        ClassName mrClass
    ) {
        failOnSharedObjectName(keys)

        ClassName resourceType = new ClassName(MOKO_RESOURCES_PACKAGE, resourceTypeName)
        ParameterizedTypeName lazyResourceType = ParameterizedTypeName.get(LAZY_CLASS, resourceType)

        List<TypeSpec> objects = keys.collect { String key ->
            TypeSpec.objectBuilder(backtickedUnlessPlain(objectNameOf(key)))
                .addModifiers(KModifier.DATA)
                .superclass(new ClassName(packageName, className))
                .addSuperclassConstructorParameter("lazy { %T.${mrAccessor}.%N }".toString(), mrClass, backtickedUnlessPlain(key))
                .build()
        }

        FileSpec.builder(packageName, className)
            .addType(
                TypeSpec.classBuilder(className)
                    .addModifiers(KModifier.SEALED)
                    .primaryConstructor(
                        FunSpec.constructorBuilder()
                            .addParameter('resourceProvider', lazyResourceType)
                            .build(),
                    )
                    .addProperty(
                        PropertySpec.builder('resourceId', resourceType)
                            .getter(
                                FunSpec.getterBuilder()
                                    .addStatement('return resourceProvider.value')
                                    .build(),
                            )
                            .build(),
                    )
                    .addProperty(
                        PropertySpec.builder('resourceProvider', lazyResourceType)
                            .initializer('resourceProvider')
                            .addModifiers(KModifier.PRIVATE)
                            .build(),
                    )
                    .addTypes(objects)
                    .build(),
            )
            .build()
    }
}
