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

import com.google.devtools.ksp.gradle.KspAATask
import com.google.devtools.ksp.gradle.KspGradleSubplugin
import io.github.thomaskioko.gradle.plugins.BasePlugin
import io.github.thomaskioko.gradle.plugins.properties.PropertyKeys
import io.github.thomaskioko.gradle.plugins.properties.ScaffoldProperties
import io.github.thomaskioko.gradle.plugins.utils.DependencyExtensions
import io.github.thomaskioko.gradle.plugins.utils.GradlePropertiesExtensions
import io.github.thomaskioko.gradle.plugins.utils.VersionCatalog
import org.gradle.api.Action
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.artifacts.Configuration
import org.gradle.api.artifacts.Dependency
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.Directory
import org.gradle.api.file.FileCollection
import org.gradle.api.file.FileTreeElement
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.specs.Spec
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinSourceSet

/**
 * Wires the navigation codegen into a consumer module.
 */
final class CodegenSetup {

    private CodegenSetup() {
    }

    /**
     * Applies Metro when absent, applies KSP, adds the codegen annotations to the implementation
     * dependencies, and registers the navigation processor.
     *
     * @param project the project that receives the codegen.
     */
    static void setupCodegen(Project project) {
        // Codegen relies on Metro's annotation processing; ensure Metro is configured first.
        if (!project.plugins.hasPlugin('dev.zacsweers.metro')) {
            MetroSetup.setupMetro(project)
        }

        DependencyExtensions.addImplementationDependency(project, VersionCatalog.getDependency(project, 'codegen-annotations'))
        Provider<MinimalExternalModuleDependency> processor = VersionCatalog.getDependency(project, 'codegen-processor')
        String target = presenterCodegenTarget(project)
        if (target == null) {
            registerSharedProcessor(project, processor)
            return
        }

        project.plugins.apply('com.google.devtools.ksp')
        KotlinMultiplatformExtension kotlin = project.extensions.getByType(KotlinMultiplatformExtension)
        Provider<Directory> output = KspGradleSubplugin.getKspKotlinOutputDir(project, target + 'Main', target)
        if (target == 'android') {
            project.dependencies.add('kspAndroid', processor)
            kotlin.sourceSets.getByName('commonMain').kotlin.srcDir(output)
            return
        }

        Configuration jvm = project.configurations.getByName('kspJvm')
        boolean linux = project.gradle.startParameter.taskNames == [BasePlugin.LINUX_TEST]
        List<Configuration> processors = [jvm, project.configurations.getByName('ksp')]
        if (linux) {
            // Keep the metadata source directory and task dependencies for any other shared processor.
            processors.add(project.configurations.getByName('kspCommonMainMetadata'))
        }
        if (processors.any((Configuration configuration) -> !configuration.allDependencies.isEmpty())) {
            // The presenter plugin already calls useCodegen(). A module can call it again.
            MinimalExternalModuleDependency existing = processor.get()
            for (Dependency dependency : jvm.dependencies) {
                if (dependency.group == existing.group && dependency.name == existing.name) return
            }
            registerSharedProcessor(project, processor)
            return
        }

        Dependency navigation = project.dependencies.add('kspJvm', processor.get())
        Property<Boolean> useJvm = project.objects.property(Boolean).convention(true)
        // A processor added by the build script may generate JVM-only declarations in
        // the same directory. Switch navigation back to shared generation in that case.
        Action<Dependency> otherProcessor = (Dependency dependency) -> {
            if (useJvm.get() && dependency != navigation) {
                useJvm.set(false)
                jvm.dependencies.remove(navigation)
                registerSharedProcessor(project, processor)
            }
        }
        for (Configuration configuration : processors) {
            configuration.allDependencies.whenObjectAdded(otherProcessor)
        }

        if (linux) {
            configureLinuxCodegen(project, kotlin, output, useJvm)
        }

        // Only commonMain can expose the generated graphs to shared code. Kotlin
        // rejects duplicate source ownership, so exclude the directory KSP adds.
        kotlin.sourceSets.getByName('commonMain').kotlin.srcDir(output.map((Directory dir) -> useJvm.get() ? [dir] : []))
        kotlin.sourceSets.named('jvmMain', (KotlinSourceSet sourceSet) -> {
            Spec<FileTreeElement> generated = (FileTreeElement entry) -> useJvm.get() && entry.file.toPath().startsWith(output.get().asFile.toPath())
            sourceSet.generatedKotlin.exclude(generated)
            sourceSet.kotlin.exclude(generated)
        })
    }

    private static void configureLinuxCodegen(
        Project project,
        KotlinMultiplatformExtension kotlin,
        Provider<Directory> output,
        Provider<Boolean> useJvm
    ) {
        // Wait for the module to declare its other processors and for KSP to add its source roots.
        project.afterEvaluate((Project evaluated) -> {
            if (!useJvm.get()) return

            // Android also compiles the bindings. Keep JVM-only declarations and KSP's own
            // output out of the processor inputs without changing the other KSP tasks.
            FileCollection shared = kotlin.sourceSets.getByName('commonMain').kotlin.filter(
                (File file) -> !file.toPath().startsWith(output.get().asFile.toPath())
            )
            evaluated.tasks.withType(KspAATask).configureEach((KspAATask task) -> {
                if (task.name == 'kspKotlinJvm') {
                    restrictNavigationInputs(task.kspConfig.sourceRoots, shared, useJvm)
                    restrictNavigationInputs(task.kspConfig.javaSourceRoots, shared, useJvm)
                }
            })
            evaluated.tasks.configureEach((Task task) -> {
                if (task.name in ['kspAndroidMain', 'compileAndroidMain']) {
                    task.dependsOn(useJvm.map((Boolean enabled) -> enabled ? ['kspKotlinJvm'] : []))
                }
            })
        })
    }

    private static void restrictNavigationInputs(ConfigurableFileCollection roots, FileCollection shared, Provider<Boolean> useJvm) {
        // A later module callback can still add a processor after KSP created the task.
        // Preserve its original inputs, including source sets outside commonMain.
        List<Object> original = new ArrayList<>(roots.from)
        roots.setFrom(useJvm.map((Boolean enabled) -> enabled ? [shared] : original))
    }

    private static void registerSharedProcessor(Project project, Provider<MinimalExternalModuleDependency> processor) {
        KspSetup.setupKsp(project)
        DependencyExtensions.addKspDependencyForCommonMain(project, processor)
    }

    private static String presenterCodegenTarget(Project project) {
        if (!project.path.endsWith(':presenter') || !project.plugins.hasPlugin('com.android.kotlin.multiplatform.library')) {
            return null
        }

        List<String> tasks = project.gradle.startParameter.taskNames
        if (tasks.size() != 1) return null

        String task = tasks.get(0)
        if (task == BasePlugin.LINUX_TEST) {
            ScaffoldProperties properties = ScaffoldProperties.scaffoldProperties(project)
            if (!properties.linuxTestJvmCodegen.get() || properties.enableIos.get()) return null
            if (GradlePropertiesExtensions.stringProperty(project, PropertyKeys.APP_DEBUG_ONLY).orNull != 'false') return null
            return project.extensions.getByType(KotlinMultiplatformExtension).targets.names.contains('jvm') ? 'jvm' : null
        }
        if (GradlePropertiesExtensions.isIosDebugBuildEnabled(project)) return null

        if (task in [':app:assembleDebug', 'app:assembleDebug']) {
            return 'android'
        }
        // A presenter test can also compile other presenters on its JVM classpath.
        if (task.endsWith(':presenter:jvmTest') || task == 'presenter:jvmTest') {
            KotlinMultiplatformExtension kotlin = project.extensions.getByType(KotlinMultiplatformExtension)
            if (kotlin.targets.names.contains('jvm')) {
                return 'jvm'
            }
        }
        return null
    }
}
