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

import io.github.thomaskioko.gradle.plugins.BasePlugin
import io.github.thomaskioko.gradle.tasks.CheckModuleRulesTask
import java.util.concurrent.Callable
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.artifacts.Configuration
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.tasks.TaskProvider
import org.gradle.language.base.plugins.LifecycleBasePlugin

/**
 * Registers the {@code checkModuleRules} task in a module, and marks the module as an entry point.
 */
final class ModuleRulesSetup {

    static final String TASK_NAME = 'checkModuleRules'

    private static final String COMPILE_CLASSPATH = 'compileclasspath'

    private static final String NATIVE_COMPILE_KLIBRARIES = 'CompileKlibraries'

    private ModuleRulesSetup() {
    }

    /**
     * Registers the task once, gives it the resolved graph of each compile classpath of the module, and
     * makes {@code check} and {@link BasePlugin#LINUX_TEST} depend on it.
     *
     * <p>The task collects the compile classpaths when Gradle reads its inputs, which is after every
     * plugin has added its configurations, so it also sees a configuration that nothing else realizes.
     * A compile classpath is a resolvable configuration whose name contains
     * {@code compileClasspath}, in any letter case, or a Kotlin/Native configuration whose name ends in
     * {@code CompileKlibraries}.</p>
     *
     * @param project the module to check.
     * @return the task.
     */
    static TaskProvider<CheckModuleRulesTask> checkModuleRules(Project project) {
        if (project.tasks.names.contains(TASK_NAME)) {
            return project.tasks.named(TASK_NAME, CheckModuleRulesTask)
        }

        TaskProvider<CheckModuleRulesTask> task = project.tasks.register(TASK_NAME, CheckModuleRulesTask, (CheckModuleRulesTask check) -> {
            check.modulePath.set(project.path)
        })
        task.configure((CheckModuleRulesTask check) -> check.compileGraphs.putAll(project.provider(compileGraphs(project))))
        project.plugins.withType(LifecycleBasePlugin).configureEach((LifecycleBasePlugin ignored) -> {
            project.tasks.named(LifecycleBasePlugin.CHECK_TASK_NAME).configure((Task check) -> check.dependsOn(task))
        })
        project.tasks.named(BasePlugin.LINUX_TEST).configure((Task linuxTest) -> linuxTest.dependsOn(task))
        return task
    }

    /**
     * Marks the module as an entry point, so the task skips rules 1 and 2 in it.
     *
     * @param project the module that is an entry point.
     */
    static void markEntryPoint(Project project) {
        checkModuleRules(project).configure((CheckModuleRulesTask check) -> check.entryPoint.set(true))
    }

    private static Callable<Map<String, ResolvedComponentResult>> compileGraphs(Project project) {
        return () -> {
            Map<String, ResolvedComponentResult> graphs = new TreeMap<>()
            project.configurations.names.findAll { String name -> isCompileConfigurationName(name) }.each { String name ->
                Configuration configuration = project.configurations.getByName(name)
                if (configuration.canBeResolved) {
                    graphs.put(name, configuration.incoming.resolutionResult.rootComponent.get())
                }
            }
            return graphs
        }
    }

    private static boolean isCompileConfigurationName(String name) {
        return name.toLowerCase(Locale.ROOT).contains(COMPILE_CLASSPATH) || name.endsWith(NATIVE_COMPILE_KLIBRARIES)
    }
}
