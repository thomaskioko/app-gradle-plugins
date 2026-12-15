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

import com.squareup.kotlinpoet.FileSpec
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.TypeName
import com.squareup.kotlinpoet.TypeNames
import com.squareup.kotlinpoet.TypeSpec
import java.util.regex.Pattern
import javax.inject.Inject
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.ProjectLayout
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction

/**
 * Gradle task that generates a BuildConfig.kt file with compile-time constants.
 *
 * <p>This task reads configuration from the BuildConfigExtension and generates a Kotlin object
 * with public constants. All values are embedded at compile-time.</p>
 */
@CacheableTask
abstract class BuildConfigGeneratorTask extends DefaultTask {

    private static final Pattern PACKAGE_NAME = Pattern.compile('^[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)*$')

    /**
     * Creates the task and points its output at the generated sources folder of the build.
     *
     * @param layout the project layout that locates the build directory.
     */
    @Inject
    BuildConfigGeneratorTask(ProjectLayout layout) {
        description = 'Generates BuildConfig.kt with compile-time constants'
        group = 'build'
        outputDirectory.convention(layout.buildDirectory.dir('generated/buildconfig/commonMain/kotlin'))
    }

    /**
     * The package name for the generated BuildConfig class.
     *
     * @return the package name property.
     */
    @Input
    abstract Property<String> getPackageName()

    /**
     * Custom string fields to add to BuildConfig.
     *
     * @return the string fields, by name.
     */
    @Input
    abstract MapProperty<String, String> getStringFields()

    /**
     * Custom boolean fields to add to BuildConfig.
     *
     * @return the boolean fields, by name.
     */
    @Input
    abstract MapProperty<String, Boolean> getBooleanFields()

    /**
     * Custom int fields to add to BuildConfig.
     *
     * @return the int fields, by name.
     */
    @Input
    abstract MapProperty<String, Integer> getIntFields()

    /**
     * Keys of {@code buildConfigField} that neither {@code local.properties} nor the environment sets.
     *
     * @return the missing keys.
     */
    @Input
    abstract ListProperty<String> getMissingKeys()

    /**
     * Output directory for the generated BuildConfig.kt file. Defaults to
     * {@code build/generated/buildconfig/commonMain/kotlin}.
     *
     * @return the output directory property.
     */
    @OutputDirectory
    abstract DirectoryProperty getOutputDirectory()

    /**
     * Writes {@code BuildConfig.kt}, after it checks the package name and the missing keys.
     */
    @TaskAction
    void generate() {
        File outputDir = outputDirectory.get().asFile
        String pkg = packageName.get()

        if (!PACKAGE_NAME.matcher(pkg).matches()) {
            throw new IllegalArgumentException(
                "Invalid package name: '${pkg}'. Package names must start with a lowercase letter and contain only lowercase letters, numbers, underscores, and dots.".toString(),
            )
        }

        List<String> missing = missingKeys.getOrElse([])
        if (!missing.isEmpty()) {
            throw new IllegalStateException(missing.join(', ') + ' not found in local.properties or environment variables')
        }

        outputDir.deleteDir()
        outputDir.mkdirs()

        TypeSpec.Builder buildConfigBuilder = TypeSpec.objectBuilder('BuildConfig')
            .addKdoc(kdoc(pkg))

        stringFields.get().each { String name, String value ->
            buildConfigBuilder.addProperty(constant(name, TypeNames.STRING).initializer('%S', value).build())
        }
        booleanFields.get().each { String name, Boolean value ->
            buildConfigBuilder.addProperty(constant(name, TypeNames.BOOLEAN).initializer('%L', value).build())
        }
        intFields.get().each { String name, Integer value ->
            buildConfigBuilder.addProperty(constant(name, TypeNames.INT).initializer('%L', value).build())
        }

        FileSpec.builder(pkg, 'BuildConfig')
            .addType(buildConfigBuilder.build())
            .indent('    ')
            .build()
            .writeTo(outputDir)
    }

    private static PropertySpec.Builder constant(String name, TypeName type) {
        PropertySpec.builder(name, type).addModifiers(KModifier.CONST)
    }

    private static String kdoc(String pkg) {
        [
            'Build configuration constants generated at compile-time.',
            '',
            'DO NOT EDIT - This file is auto-generated by BuildConfigGeneratorTask.',
            '',
            'To modify these values, update your build.gradle.kts:',
            '```',
            'buildConfig {',
            "    packageName.set(\"${pkg}\")".toString(),
            '    stringField("FIELD_NAME", "value")',
            '    booleanField("FIELD_NAME", true)',
            '    intField("FIELD_NAME", 42)',
            '}',
            '```',
        ].join('\n')
    }
}
