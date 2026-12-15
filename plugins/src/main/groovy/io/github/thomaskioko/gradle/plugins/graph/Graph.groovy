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
package io.github.thomaskioko.gradle.plugins.graph

import groovy.transform.EqualsAndHashCode
import java.nio.charset.StandardCharsets
import java.util.concurrent.Callable
import java.util.regex.MatchResult
import java.util.regex.Matcher
import java.util.regex.Pattern
import kotlin.collections.CollectionsKt
import kotlin.io.FilesKt
import kotlin.text.StringsKt
import org.gradle.api.DefaultTask
import org.gradle.api.NamedDomainObjectProvider
import org.gradle.api.Project
import org.gradle.api.Transformer
import org.gradle.api.artifacts.Configuration
import org.gradle.api.artifacts.ConsumableConfiguration
import org.gradle.api.artifacts.Dependency
import org.gradle.api.artifacts.DependencyScopeConfiguration
import org.gradle.api.artifacts.ProjectDependency
import org.gradle.api.artifacts.ResolvableConfiguration
import org.gradle.api.attributes.AttributeContainer
import org.gradle.api.attributes.Category
import org.gradle.api.attributes.Usage
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.RegularFile
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.gradle.api.provider.SetProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.TaskProvider

/**
 * Registers the tasks that print the module dependency graph of a project.
 *
 * <p>The module plugins call {@link #configureGraphTasks} once for each module. The registered
 * {@code graphNode} task writes the plugin type and direct module dependencies of the module,
 * {@code graphDump} collects the nodes of the whole dependency tree into a Mermaid file, and
 * {@code graphUpdate} writes that graph into the {@code README.md} of the module.</p>
 */
final class Graph {

    private static final Pattern IGNORED_PROJECTS = Pattern.compile('.*:testing$')

    private static final List<String> SUPPORTED_CONFIGURATIONS = List.of('commonMainApi', 'commonMainImplementation', 'api', 'implementation')

    private static final String MODULE_GRAPH_ATTRIBUTE = 'io.github.thomaskioko.module-graph'

    private Graph() {
    }

    /**
     * Registers {@code graphNode}, {@code graphDump} and {@code graphUpdate} on the module, and the
     * configurations that carry the node files between modules. Does nothing for a {@code testing}
     * module.
     *
     * @param project the module to register the graph tasks on.
     */
    static void configureGraphTasks(Project project) {
        if (IGNORED_PROJECTS.matcher(project.path).matches()) return

        Callable<Set<GraphEdge>> collectEdges = () -> {
            Set<GraphEdge> found = new LinkedHashSet<>()
            for (String name : SUPPORTED_CONFIGURATIONS) {
                Configuration configuration = project.configurations.findByName(name)
                if (configuration == null) continue
                for (ProjectDependency dependency : configuration.dependencies.withType(ProjectDependency)) {
                    if (!IGNORED_PROJECTS.matcher(dependency.path).matches()) {
                        found.add(new GraphEdge(normalizeConfiguration(configuration.name), dependency.path))
                    }
                }
            }
            return found
        }
        Provider<Set<GraphEdge>> edges = project.provider(collectEdges)

        TaskProvider<GraphNodeTask> nodeTask = project.tasks.register('graphNode', GraphNodeTask, (GraphNodeTask task) -> {
            task.projectPath.set(project.path)
            Callable<PluginType> pluginType = () -> {
                for (PluginType type : PluginType.values()) {
                    if (project.pluginManager.hasPlugin(type.id)) return type
                }
                return PluginType.Unknown
            }
            task.pluginType.set(project.provider(pluginType))
            task.edges.set(edges)
            task.output.set(project.layout.buildDirectory.file('mermaid/node.txt'))
        })

        NamedDomainObjectProvider<DependencyScopeConfiguration> graphDependencies = project.configurations.dependencyScope('moduleGraph', (DependencyScopeConfiguration scope) -> {
            Transformer<List<Dependency>, Set<GraphEdge>> toDependencies = (Set<GraphEdge> set) -> {
                List<Dependency> dependencies = new ArrayList<>()
                for (GraphEdge edge : set) {
                    dependencies.add(project.dependencies.project(Map.of('path', edge.target)))
                }
                return dependencies
            }
            scope.dependencies.addAllLater(edges.map(toDependencies))
        })

        Transformer<Provider<RegularFile>, GraphNodeTask> nodeOutput = (GraphNodeTask node) -> node.output
        project.configurations.consumable('moduleGraphElements', (ConsumableConfiguration elements) -> {
            elements.extendsFrom(graphDependencies.get())
            moduleGraph(elements.attributes, project)
            elements.outgoing.artifact(nodeTask.flatMap(nodeOutput))
        })
        NamedDomainObjectProvider<ResolvableConfiguration> graphClasspath = project.configurations.resolvable('moduleGraphClasspath', (ResolvableConfiguration classpath) -> {
            classpath.extendsFrom(graphDependencies.get())
            moduleGraph(classpath.attributes, project)
        })

        TaskProvider<GraphDumpTask> dumpTask = project.tasks.register('graphDump', GraphDumpTask, (GraphDumpTask task) -> {
            task.projectPath.set(project.path)
            task.nodes.from(nodeTask.flatMap(nodeOutput), graphClasspath)
            task.output.set(project.layout.buildDirectory.file('mermaid/graph.txt'))
            task.legend.set(project.layout.buildDirectory.file('mermaid/legend.txt'))
        })
        Transformer<Provider<RegularFile>, GraphDumpTask> dumpOutput = (GraphDumpTask dump) -> dump.output
        Transformer<Provider<RegularFile>, GraphDumpTask> dumpLegend = (GraphDumpTask dump) -> dump.legend
        project.tasks.register('graphUpdate', GraphUpdateTask, (GraphUpdateTask task) -> {
            task.projectPath.set(project.path)
            task.input.set(dumpTask.flatMap(dumpOutput))
            task.legend.set(dumpTask.flatMap(dumpLegend))
            task.output.set(project.layout.projectDirectory.file('README.md'))
        })
    }

    private static String normalizeConfiguration(String name) {
        return name == 'api' || name.endsWith('Api') ? 'api' : 'implementation'
    }

    private static void moduleGraph(AttributeContainer attributes, Project project) {
        attributes.attribute(Usage.USAGE_ATTRIBUTE, project.objects.named(Usage, MODULE_GRAPH_ATTRIBUTE))
        attributes.attribute(Category.CATEGORY_ATTRIBUTE, project.objects.named(Category, MODULE_GRAPH_ATTRIBUTE))
    }
}

/**
 * Maps a convention-plugin id to the Mermaid class and node style used for modules applying it.
 * Declaration order is match priority: an application module also applies the android plugin, so the
 * application entry must come first.
 */
enum PluginType {

    /** An application module. */
    Application(
        'io.github.thomaskioko.gradle.plugins.app',
        'application',
        'fill:#CAFFBF,stroke:#000,stroke-width:2px,color:#000',
    ),
    /** A Kotlin Multiplatform module. */
    Multiplatform(
        'io.github.thomaskioko.gradle.plugins.multiplatform',
        'multiplatform',
        'fill:#FFD6A5,stroke:#000,stroke-width:2px,color:#000',
    ),
    /** An Android library module. */
    AndroidLibrary(
        'io.github.thomaskioko.gradle.plugins.android',
        'android-library',
        'fill:#9BF6FF,stroke:#000,stroke-width:2px,color:#000',
    ),
    /** A JVM library module. */
    Jvm(
        'io.github.thomaskioko.gradle.plugins.jvm',
        'jvm-library',
        'fill:#BDB2FF,stroke:#000,stroke-width:2px,color:#000',
    ),
    /** A module that applies none of the convention plugins. */
    Unknown(
        '?',
        'unknown',
        'fill:#FFADAD,stroke:#000,stroke-width:2px,color:#000',
    )

    /** The id of the convention plugin that marks a module as this type. */
    final String id

    /** The Mermaid class name of the nodes of this type. */
    final String ref

    /** The Mermaid style of the nodes of this type. */
    final String style

    /**
     * Creates a plugin type.
     *
     * @param id the id of the convention plugin that marks a module as this type.
     * @param ref the Mermaid class name of the nodes of this type.
     * @param style the Mermaid style of the nodes of this type.
     */
    PluginType(String id, String ref, String style) {
        this.id = id
        this.ref = ref
        this.style = style
    }
}

/**
 * One direct module dependency, as the {@code graphNode} task records it.
 */
@EqualsAndHashCode
final class GraphEdge implements Serializable {

    /** Either {@code api} or {@code implementation}. */
    final String configuration

    /** The project path of the module that is depended on. */
    final String target

    /**
     * Creates an edge.
     *
     * @param configuration either {@code api} or {@code implementation}.
     * @param target the project path of the module that is depended on.
     */
    GraphEdge(String configuration, String target) {
        this.configuration = configuration
        this.target = target
    }
}

/**
 * A module as {@code graphDump} reads it from a node file.
 */
final class GraphNode {

    /** The project path of the module. */
    final String path

    /** The convention plugin type of the module. */
    final PluginType pluginType

    /** The direct module dependencies of the module. */
    final List<GraphEdge> edges

    /**
     * Creates a node.
     *
     * @param path the project path of the module.
     * @param pluginType the convention plugin type of the module.
     * @param edges the direct module dependencies of the module.
     */
    GraphNode(String path, PluginType pluginType, List<GraphEdge> edges) {
        this.path = path
        this.pluginType = pluginType
        this.edges = edges
    }
}

/**
 * A dependency between two modules, with the project path of each end.
 */
final class Edge {

    /** The project path of the module that declares the dependency. */
    final String from

    /** Either {@code api} or {@code implementation}. */
    final String configuration

    /** The project path of the module that is depended on. */
    final String to

    /**
     * Creates an edge.
     *
     * @param from the project path of the module that declares the dependency.
     * @param configuration either {@code api} or {@code implementation}.
     * @param to the project path of the module that is depended on.
     */
    Edge(String from, String configuration, String to) {
        this.from = from
        this.configuration = configuration
        this.to = to
    }
}

/**
 * Writes the plugin type and the direct module dependencies of one module to a node file.
 */
@CacheableTask
abstract class GraphNodeTask extends DefaultTask {

    /** Creates the task and sets its description. */
    GraphNodeTask() {
        description = "Writes this module's plugin type and direct module dependencies for graphDump."
    }

    /**
     * The project path of the module.
     *
     * @return the project path property.
     */
    @Input
    abstract Property<String> getProjectPath()

    /**
     * The convention plugin type of the module.
     *
     * @return the plugin type property.
     */
    @Input
    abstract Property<PluginType> getPluginType()

    /**
     * The direct module dependencies of the module.
     *
     * @return the edges property.
     */
    @Input
    abstract SetProperty<GraphEdge> getEdges()

    /**
     * The node file the task writes.
     *
     * @return the output file property.
     */
    @OutputFile
    abstract RegularFileProperty getOutput()

    /**
     * Writes the plugin type and project path, then one line for each dependency sorted by target
     * and configuration.
     */
    @TaskAction
    void write() {
        List<GraphEdge> sortedEdges = new ArrayList<>(edges.get())
        Comparator<GraphEdge> byTargetThenConfiguration = (GraphEdge left, GraphEdge right) -> {
            int byTarget = left.target.compareTo(right.target)
            return byTarget != 0 ? byTarget : left.configuration.compareTo(right.configuration)
        }
        Collections.sort(sortedEdges, byTargetThenConfiguration)

        StringBuilder text = new StringBuilder()
        text.append(pluginType.get().name()).append('\t').append(projectPath.get()).append('\n')
        for (GraphEdge edge : sortedEdges) {
            text.append(edge.configuration).append('\t').append(edge.target).append('\n')
        }
        FilesKt.writeText(output.get().asFile, text.toString(), StandardCharsets.UTF_8)
    }
}

/**
 * Collects the node files of a module and its dependencies into a Mermaid graph and its legend.
 */
@CacheableTask
abstract class GraphDumpTask extends DefaultTask {

    /** Creates the task and sets its description. */
    GraphDumpTask() {
        description = "Dumps this module's dependency graph to a Mermaid file."
    }

    /**
     * The project path of the module.
     *
     * @return the project path property.
     */
    @Input
    abstract Property<String> getProjectPath()

    /**
     * The node files of the module and of the modules it depends on.
     *
     * @return the node file collection.
     */
    @InputFiles
    @PathSensitive(PathSensitivity.NONE)
    abstract ConfigurableFileCollection getNodes()

    /**
     * The Mermaid graph file the task writes.
     *
     * @return the output file property.
     */
    @OutputFile
    abstract RegularFileProperty getOutput()

    /**
     * The Mermaid legend file the task writes.
     *
     * @return the legend file property.
     */
    @OutputFile
    abstract RegularFileProperty getLegend()

    /**
     * Reads the node files and writes the graph and its legend.
     */
    @TaskAction
    void dump() {
        List<GraphNode> graphNodes = new ArrayList<>()
        for (File file : nodes.files) {
            graphNodes.add(readNode(file))
        }
        Map<String, PluginType> plugins = new LinkedHashMap<>()
        Set<Edge> edges = new LinkedHashSet<>()
        for (GraphNode node : graphNodes) {
            plugins.put(node.path, node.pluginType)
        }
        for (GraphNode node : graphNodes) {
            for (GraphEdge edge : node.edges) {
                edges.add(new Edge(node.path, edge.configuration, edge.target))
            }
        }
        FilesKt.writeText(output.get().asFile, mermaid(plugins, edges), StandardCharsets.UTF_8)
        FilesKt.writeText(legend.get().asFile, legendMermaid(), StandardCharsets.UTF_8)
    }

    private static GraphNode readNode(File file) {
        List<String> lines = FilesKt.readLines(file, StandardCharsets.UTF_8)
        String[] header = CollectionsKt.first(lines).split('\t', -1)
        String pluginType = header[0]
        String path = header[1]
        List<GraphEdge> edges = new ArrayList<>()
        for (String line : lines.subList(1, lines.size())) {
            String[] parts = line.split('\t', -1)
            edges.add(new GraphEdge(parts[0], parts[1]))
        }
        return new GraphNode(path, PluginType.valueOf(pluginType), edges)
    }

    private String mermaid(Map<String, PluginType> plugins, Set<Edge> edges) {
        StringBuilder text = new StringBuilder()
        appendLine(text, 'graph TB')
        Set<String> moduleNodes = new LinkedHashSet<>()
        for (Edge edge : edges) {
            moduleNodes.add(edge.from)
            moduleNodes.add(edge.to)
        }
        moduleNodes.add(projectPath.get())

        Map<String, List<String>> groups = new LinkedHashMap<>()
        for (String node : moduleNodes) {
            String group = StringsKt.substringBeforeLast(node, ':', '')
            List<String> members = groups.get(group)
            if (members == null) {
                members = new ArrayList<>()
                groups.put(group, members)
            }
            members.add(node)
        }
        for (Map.Entry<String, List<String>> entry : new TreeMap<>(groups).entrySet()) {
            String group = entry.key
            if (!group.isEmpty()) {
                appendLine(text, '  subgraph ' + group)
                appendLine(text, '    direction TB')
                for (String member : sorted(entry.value)) {
                    appendLine(text, alias(plugins, member, 4))
                }
                appendLine(text, '  end')
            } else {
                for (String member : sorted(entry.value)) {
                    appendLine(text, alias(plugins, member, 2))
                }
            }
        }
        if (!edges.isEmpty()) appendLine(text, '')

        List<Edge> sortedEdges = new ArrayList<>(edges)
        Comparator<Edge> byFromToConfiguration = (Edge left, Edge right) -> {
            int byFrom = left.from.compareTo(right.from)
            if (byFrom != 0) return byFrom
            int byTo = left.to.compareTo(right.to)
            return byTo != 0 ? byTo : left.configuration.compareTo(right.configuration)
        }
        Collections.sort(sortedEdges, byFromToConfiguration)
        for (Edge edge : sortedEdges) {
            appendLine(text, link(edge, 2))
        }
        appendLine(text, '')
        for (PluginType type : PluginType.values()) {
            appendLine(text, classDef(type))
        }
        return text.toString()
    }

    private static String legendMermaid() {
        StringBuilder text = new StringBuilder()
        appendLine(text, 'graph TB')
        for (PluginType type : PluginType.values()) {
            if (type != PluginType.Unknown) {
                appendLine(text, '  ' + type.ref + '[' + type.ref + ']:::' + type.ref)
            }
        }
        appendLine(text, '')
        appendLine(text, '  api["api dependency"] --> implementation["implementation dependency"]')
        appendLine(text, '')
        for (PluginType type : PluginType.values()) {
            appendLine(text, classDef(type))
        }
        return text.toString()
    }

    private static void appendLine(StringBuilder text, String line) {
        text.append(line).append('\n')
    }

    private static List<String> sorted(List<String> values) {
        List<String> copy = new ArrayList<>(values)
        Collections.sort(copy)
        return copy
    }

    private static String alias(Map<String, PluginType> plugins, String path, int indent) {
        PluginType type = plugins.get(path)
        String ref = type != null ? type.ref : PluginType.Unknown.ref
        return ' '.repeat(indent) + path + '[' + StringsKt.substringAfterLast(path, ':', path) + ']:::' + ref
    }

    private static String link(Edge edge, int indent) {
        String arrow = edge.configuration == 'api' ? '-->' : '-.->'
        return ' '.repeat(indent) + edge.from + ' ' + arrow + ' ' + edge.to
    }

    private static String classDef(PluginType type) {
        return 'classDef ' + type.ref + ' ' + type.style + ';'
    }
}

/**
 * Writes the dependency graph of a module into the region of its {@code README.md} that the
 * {@code <!--region graph-->} and {@code <!--endregion-->} comments mark.
 */
@CacheableTask
abstract class GraphUpdateTask extends DefaultTask {

    private static final Pattern REGION = Pattern.compile('(<!--region graph-->)(.*?)(<!--endregion-->)', Pattern.DOTALL)

    /** Creates the task and sets its description. */
    GraphUpdateTask() {
        description = "Writes this module's dependency graph into its README.md."
    }

    /**
     * The project path of the module.
     *
     * @return the project path property.
     */
    @Input
    abstract Property<String> getProjectPath()

    /**
     * The Mermaid graph file that {@code graphDump} wrote.
     *
     * @return the graph file property.
     */
    @InputFile
    @PathSensitive(PathSensitivity.NONE)
    abstract RegularFileProperty getInput()

    /**
     * The Mermaid legend file that {@code graphDump} wrote.
     *
     * @return the legend file property.
     */
    @InputFile
    @PathSensitive(PathSensitivity.NONE)
    abstract RegularFileProperty getLegend()

    /**
     * The {@code README.md} the task updates. The task creates it when it does not exist.
     *
     * @return the README file property.
     */
    @OutputFile
    abstract RegularFileProperty getOutput()

    /**
     * Replaces the graph region of the README with the graph and its legend.
     */
    @TaskAction
    void update() {
        File readme = output.get().asFile
        if (!readme.exists()) {
            FilesKt.writeText(
                readme,
                StringsKt.trimIndent(
                    '\n' +
                        '                # `' + projectPath.get() + '`\n' +
                        '\n' +
                        '                ## Module dependency graph\n' +
                        '\n' +
                        '                <!--region graph--> <!--endregion-->\n' +
                        '                ',
                ) + '\n',
                StandardCharsets.UTF_8,
            )
        }
        String graph = StringsKt.trim((CharSequence) FilesKt.readText(input.get().asFile, StandardCharsets.UTF_8)).toString()
        String legendGraph = StringsKt.trim((CharSequence) FilesKt.readText(legend.get().asFile, StandardCharsets.UTF_8)).toString()
        String text = FilesKt.readText(readme, StandardCharsets.UTF_8)
        String updated = REGION.matcher(text).replaceAll((MatchResult match) -> {
            String start = match.group(1)
            String end = match.group(3)
            String template =
                '\n' +
                '            |' + start + '\n' +
                '            |```mermaid\n' +
                '            |' + graph + '\n' +
                '            |```\n' +
                '            |\n' +
                '            |<details><summary>Graph legend</summary>\n' +
                '            |\n' +
                '            |```mermaid\n' +
                '            |' + legendGraph + '\n' +
                '            |```\n' +
                '            |\n' +
                '            |</details>\n' +
                '            |' + end + '\n' +
                '            '
            String replacement = StringsKt.trimMargin(template, '|')
            return Matcher.quoteReplacement(replacement)
        })
        FilesKt.writeText(readme, updated, StandardCharsets.UTF_8)
    }
}
