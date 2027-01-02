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
        boolean simulator = target == 'iosSimulatorArm64'
        String suffix = target.capitalize()
        Configuration destination = project.configurations.getByName('ksp' + suffix)
        boolean linux = project.gradle.startParameter.taskNames == [BasePlugin.LINUX_TEST]
        // Keep the metadata source directory and task dependencies for any other shared processor.
        List<Configuration> processors = [
            destination,
            project.configurations.getByName('ksp'),
            project.configurations.getByName('kspCommonMainMetadata'),
        ]
        if (processors.any((Configuration configuration) -> !configuration.allDependencies.isEmpty())) {
            // The presenter plugin already calls useCodegen(). A module can call it again.
            MinimalExternalModuleDependency existing = processor.get()
            for (Dependency dependency : destination.dependencies) {
                if (dependency.group == existing.group && dependency.name == existing.name) return
            }
            registerSharedProcessor(project, processor)
            return
        }

        Dependency navigation = project.dependencies.add(destination.name, processor.get())
        Property<Boolean> useTarget = project.objects.property(Boolean).convention(true)
        // A processor added by the build script may generate platform-specific declarations in
        // the same directory. Switch navigation back to shared generation in that case.
        Action<Dependency> otherProcessor = (Dependency dependency) -> {
            if (useTarget.get() && dependency != navigation) {
                useTarget.set(false)
                destination.dependencies.remove(navigation)
                registerSharedProcessor(project, processor)
            }
        }
        for (Configuration configuration : processors) {
            configuration.allDependencies.whenObjectAdded(otherProcessor)
        }

        if (linux || simulator) {
            configureCommonInputs(project, kotlin, output, useTarget, 'kspKotlin' + suffix)
        } else {
            generateBeforeMetadata(project, useTarget, target == 'android' ? 'kspAndroidMain' : 'kspKotlinJvm')
        }

        // Only commonMain can expose the generated graphs to shared code. Kotlin
        // rejects duplicate source ownership, so exclude the directory KSP adds.
        kotlin.sourceSets.getByName('commonMain').kotlin.srcDir(output.map((Directory dir) -> useTarget.get() ? [dir] : []))
        if (target == 'android') return
        kotlin.sourceSets.named(target + 'Main', (KotlinSourceSet sourceSet) -> {
            Spec<FileTreeElement> generated = (FileTreeElement entry) -> useTarget.get() && entry.file.toPath().startsWith(output.get().asFile.toPath())
            sourceSet.generatedKotlin.exclude(generated)
            sourceSet.kotlin.exclude(generated)
        })
    }

    private static void configureCommonInputs(
        Project project,
        KotlinMultiplatformExtension kotlin,
        Provider<Directory> output,
        Provider<Boolean> useTarget,
        String processorTask
    ) {
        // Wait for the module to declare its other processors and for KSP to add its source roots.
        project.afterEvaluate((Project evaluated) -> {
            if (!useTarget.get()) return

            // The bindings belong to commonMain. Ignore platform declarations and KSP's own output.
            FileCollection shared = kotlin.sourceSets.getByName('commonMain').kotlin.filter(
                (File file) -> !file.toPath().startsWith(output.get().asFile.toPath())
            )
            evaluated.tasks.withType(KspAATask).configureEach((KspAATask task) -> {
                if (task.name == processorTask) {
                    restrictNavigationInputs(task.kspConfig.sourceRoots, shared, useTarget)
                    restrictNavigationInputs(task.kspConfig.javaSourceRoots, shared, useTarget)
                }
            })
            if (processorTask == 'kspKotlinJvm') {
                // The Linux job also consumes the JVM bindings on Android.
                generateBefore(evaluated, useTarget, processorTask, ['kspAndroidMain', 'compileAndroidMain'])
            } else {
                generateBeforeMetadata(evaluated, useTarget, processorTask)
            }
        })
    }

    private static void generateBeforeMetadata(Project project, Provider<Boolean> useTarget, String processorTask) {
        // A downstream presenter with another processor still needs the shared metadata of this one.
        generateBefore(project, useTarget, processorTask, ['kspCommonMainKotlinMetadata', 'compileCommonMainKotlinMetadata'])
    }

    private static void generateBefore(Project project, Provider<Boolean> useTarget, String processorTask, List<String> consumers) {
        project.tasks.configureEach((Task task) -> {
            if (task.name in consumers) {
                task.dependsOn(useTarget.map((Boolean enabled) -> enabled ? [processorTask] : []))
            }
        })
    }

    private static void restrictNavigationInputs(ConfigurableFileCollection roots, FileCollection shared, Provider<Boolean> useTarget) {
        // A later module callback can still add a processor after KSP created the task.
        // Preserve its original inputs, including source sets outside commonMain.
        List<Object> original = new ArrayList<>(roots.from)
        roots.setFrom(useTarget.map((Boolean enabled) -> enabled ? [shared] : original))
    }

    private static void registerSharedProcessor(Project project, Provider<MinimalExternalModuleDependency> processor) {
        KspSetup.setupKsp(project)
        DependencyExtensions.addKspDependencyForCommonMain(project, processor)
    }

    private static boolean isDebugSimulatorRequest(Project project, String task) {
        if (project.providers.systemProperty('idea.sync.active').orNull == 'true' ||
            project.providers.gradleProperty('android.injected.build.model.only').orNull == 'true') return false
        if (task.endsWith(':linkDebugFrameworkIosSimulatorArm64')) return true
        if (!task.endsWith(':embedAndSignAppleFrameworkForXcode')) return false

        // Xcode uses one task name for device, simulator and release builds.
        return project.providers.environmentVariable('PLATFORM_NAME').orNull == 'iphonesimulator' &&
            project.providers.environmentVariable('SDK_NAME').orNull?.startsWith('iphonesimulator') &&
            project.providers.environmentVariable('ARCHS').orNull?.trim() == 'arm64' &&
            project.providers.environmentVariable('CONFIGURATION').orNull == 'Debug' &&
            project.providers.environmentVariable('IS_MACCATALYST').orNull != 'YES'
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
        if (GradlePropertiesExtensions.isIosDebugBuildEnabled(project)) {
            ScaffoldProperties properties = ScaffoldProperties.scaffoldProperties(project)
            if (!properties.enableIos.get() || !properties.iosSimulatorCodegen.get()) return null
            if (!isDebugSimulatorRequest(project, task)) return null
            KotlinMultiplatformExtension kotlin = project.extensions.getByType(KotlinMultiplatformExtension)
            return kotlin.targets.names.contains('iosSimulatorArm64') ? 'iosSimulatorArm64' : null
        }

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
