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

import org.gradle.testfixtures.ProjectBuilder
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GraphTasksTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val classDefs = """
        classDef application fill:#CAFFBF,stroke:#000,stroke-width:2px,color:#000;
        classDef multiplatform fill:#FFD6A5,stroke:#000,stroke-width:2px,color:#000;
        classDef android-library fill:#9BF6FF,stroke:#000,stroke-width:2px,color:#000;
        classDef jvm-library fill:#BDB2FF,stroke:#000,stroke-width:2px,color:#000;
        classDef unknown fill:#FFADAD,stroke:#000,stroke-width:2px,color:#000;
    """.trimIndent()

    private fun dump(projectPath: String, vararg nodeFiles: String): Pair<String, String> {
        val project = ProjectBuilder.builder().build()
        val task = project.tasks.register("graphDump", GraphDumpTask::class.java).get()
        val files = nodeFiles.mapIndexed { index, content ->
            tempFolder.newFile("node$index.txt").also { it.writeText(content) }
        }
        val graph = tempFolder.newFile("graph.txt")
        val legend = tempFolder.newFile("legend.txt")
        task.projectPath.set(projectPath)
        task.nodes.from(files)
        task.output.set(graph)
        task.legend.set(legend)

        task.dump()

        return graph.readText() to legend.readText()
    }

    @Test
    fun `should write the graph of the modules in groups given nested projects`() {
        val (graph, _) = dump(
            ":app",
            "Application\t:app\napi\t:feature:detail\n",
            "Multiplatform\t:feature:detail\nimplementation\t:core\n",
        )

        assertEquals(
            """
            |graph TB
            |  :app[app]:::application
            |  :core[core]:::unknown
            |  subgraph :feature
            |    direction TB
            |    :feature:detail[detail]:::multiplatform
            |  end
            |
            |  :app --> :feature:detail
            |  :feature:detail -.-> :core
            |
            |$classDefs
            |
            """.trimMargin(),
            graph,
        )
    }

    @Test
    fun `should write only the module given a node file with no dependencies`() {
        val (graph, _) = dump(":base", "Jvm\t:base\n")

        assertEquals("graph TB\n  :base[base]:::jvm-library\n\n$classDefs\n", graph)
    }

    @Test
    fun `should leave the unknown type out of the legend given any node file`() {
        val (_, legend) = dump(":base", "Jvm\t:base\n")

        assertEquals(
            """
            |graph TB
            |  application[application]:::application
            |  multiplatform[multiplatform]:::multiplatform
            |  android-library[android-library]:::android-library
            |  jvm-library[jvm-library]:::jvm-library
            |
            |  api["api dependency"] --> implementation["implementation dependency"]
            |
            |$classDefs
            |
            """.trimMargin(),
            legend,
        )
    }

    @Test
    fun `should write the edges in order given edges set out of order`() {
        val project = ProjectBuilder.builder().build()
        val task = project.tasks.register("graphNode", GraphNodeTask::class.java).get()
        val output = tempFolder.newFile("node.txt")
        task.projectPath.set(":feature")
        task.pluginType.set(PluginType.AndroidLibrary)
        task.edges.set(
            setOf(
                GraphEdge("implementation", ":core"),
                GraphEdge("api", ":core"),
                GraphEdge("api", ":base"),
            ),
        )
        task.output.set(output)

        task.write()

        assertEquals("AndroidLibrary\t:feature\napi\t:base\napi\t:core\nimplementation\t:core\n", output.readText())
    }

    @Test
    fun `should create the README and keep the text of the graph given dollar signs and backslashes`() {
        val project = ProjectBuilder.builder().build()
        val task = project.tasks.register("graphUpdate", GraphUpdateTask::class.java).get()
        val readme = tempFolder.root.resolve("README.md")
        val graph = tempFolder.newFile("graph.txt").also { it.writeText("\ngraph TB\n  a$1 \\ b\n\n") }
        val legend = tempFolder.newFile("legend.txt").also { it.writeText("graph LR\n") }
        task.projectPath.set(":feature")
        task.input.set(graph)
        task.legend.set(legend)
        task.output.set(readme)

        task.update()

        val expected = "# `:feature`\n\n## Module dependency graph\n\n<!--region graph-->\n```mermaid\n" +
            "graph TB\n  a$1 \\ b\n```\n\n<details><summary>Graph legend</summary>\n\n```mermaid\n" +
            "graph LR\n```\n\n</details>\n<!--endregion-->\n"
        assertEquals(expected, readme.readText())
    }

    @Test
    fun `should replace only the graph region given an existing README`() {
        val project = ProjectBuilder.builder().build()
        val task = project.tasks.register("graphUpdate", GraphUpdateTask::class.java).get()
        val readme = tempFolder.root.resolve("README.md")
        readme.writeText("# Title\n\ntext\n\n<!--region graph-->\nold\n<!--endregion-->\n\nafter\n")
        val graph = tempFolder.newFile("graph.txt").also { it.writeText("graph TB\n") }
        val legend = tempFolder.newFile("legend.txt").also { it.writeText("graph LR\n") }
        task.projectPath.set(":feature")
        task.input.set(graph)
        task.legend.set(legend)
        task.output.set(readme)

        task.update()

        val expected = "# Title\n\ntext\n\n<!--region graph-->\n```mermaid\ngraph TB\n```\n\n" +
            "<details><summary>Graph legend</summary>\n\n```mermaid\ngraph LR\n```\n\n</details>\n" +
            "<!--endregion-->\n\nafter\n"
        assertEquals(expected, readme.readText())
    }

    @Test
    fun `should remove the margin and the carriage returns given a graph line that starts with a margin`() {
        val project = ProjectBuilder.builder().build()
        val task = project.tasks.register("graphUpdate", GraphUpdateTask::class.java).get()
        val readme = tempFolder.root.resolve("README.md")
        val graph = tempFolder.newFile("graph.txt").also { it.writeText("graph TB\r\n  |A") }
        val legend = tempFolder.newFile("legend.txt").also { it.writeText("graph LR\n") }
        task.projectPath.set(":feature")
        task.input.set(graph)
        task.legend.set(legend)
        task.output.set(readme)

        task.update()

        val expected = "# `:feature`\n\n## Module dependency graph\n\n<!--region graph-->\n```mermaid\n" +
            "graph TB\nA\n```\n\n<details><summary>Graph legend</summary>\n\n```mermaid\n" +
            "graph LR\n```\n\n</details>\n<!--endregion-->\n"
        assertEquals(expected, readme.readText())
    }

    @Test
    fun `should keep the indent of the headings given a project path with a line break`() {
        val project = ProjectBuilder.builder().build()
        val task = project.tasks.register("graphUpdate", GraphUpdateTask::class.java).get()
        val readme = tempFolder.root.resolve("README.md")
        val graph = tempFolder.newFile("graph.txt").also { it.writeText("graph TB\n") }
        val legend = tempFolder.newFile("legend.txt").also { it.writeText("graph LR\n") }
        task.projectPath.set(":a\nb")
        task.input.set(graph)
        task.legend.set(legend)
        task.output.set(readme)

        task.update()

        val indent = " ".repeat(16)
        val expected = "$indent# `:a\nb`\n\n$indent## Module dependency graph\n\n$indent<!--region graph-->\n" +
            "```mermaid\ngraph TB\n```\n\n<details><summary>Graph legend</summary>\n\n```mermaid\n" +
            "graph LR\n```\n\n</details>\n<!--endregion-->\n"
        assertEquals(expected, readme.readText())
    }
}
