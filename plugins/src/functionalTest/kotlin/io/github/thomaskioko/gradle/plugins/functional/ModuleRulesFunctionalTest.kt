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
package io.github.thomaskioko.gradle.plugins.functional

import org.gradle.testkit.runner.TaskOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ModuleRulesFunctionalTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `should fail with rule 1 given a presenter module that uses an implementation module`() {
        val project = fixture(PRESENTER to listOf(main(IMPLEMENTATION)))

        val build = project.runner("$PRESENTER:checkModuleRules").buildAndFail()

        assertOutputContains(build.output, "$PRESENTER (compileClasspath) -> $IMPLEMENTATION breaks rule 1")
        assertOutputContains(build.output, "Only an entry point uses an implementation module")
        assertEquals(TaskOutcome.FAILED, build.task("$PRESENTER:checkModuleRules")?.outcome)
    }

    @Test
    fun `should pass given a presenter module that uses an api module`() {
        val project = fixture(PRESENTER to listOf(main(DATA_API)))

        val build = project.runner("$PRESENTER:checkModuleRules").build()

        assertEquals(TaskOutcome.SUCCESS, build.task("$PRESENTER:checkModuleRules")?.outcome)
    }

    @Test
    fun `should report rules 1 and 6 given a nav module that uses an implementation module`() {
        val project = fixture(NAV to listOf(main(IMPLEMENTATION)))

        val build = project.runner("$NAV:checkModuleRules").buildAndFail()

        assertOutputContains(build.output, "$NAV (compileClasspath) -> $IMPLEMENTATION breaks rule 1")
        assertOutputContains(build.output, "$NAV (compileClasspath) -> $IMPLEMENTATION breaks rule 6")
    }

    @Test
    fun `should fail with rule 2 given a presenter module that uses a testing module in main code`() {
        val project = fixture(PRESENTER to listOf(main(TESTING)))

        val build = project.runner("$PRESENTER:checkModuleRules").buildAndFail()

        assertOutputContains(build.output, "$PRESENTER (compileClasspath) -> $TESTING breaks rule 2")
        assertOutputNotContains(build.output, "$PRESENTER (testCompileClasspath) -> $TESTING")
    }

    @Test
    fun `should pass given a presenter module that uses a testing module in a test source set`() {
        val project = fixture(PRESENTER to listOf(test(TESTING)))

        val build = project.runner("$PRESENTER:checkModuleRules").build()

        assertEquals(TaskOutcome.SUCCESS, build.task("$PRESENTER:checkModuleRules")?.outcome)
    }

    @Test
    fun `should pass given a testing module that uses another testing module in main code`() {
        val project = fixture(TESTING to listOf(main(OTHER_TESTING)))

        val build = project.runner("$TESTING:checkModuleRules").build()

        assertEquals(TaskOutcome.SUCCESS, build.task("$TESTING:checkModuleRules")?.outcome)
    }

    @Test
    fun `should fail with rule 3 given an api module that uses a presenter module`() {
        val project = fixture(DATA_API to listOf(main(PRESENTER)))

        val build = project.runner("$DATA_API:checkModuleRules").buildAndFail()

        assertOutputContains(build.output, "$DATA_API (compileClasspath) -> $PRESENTER breaks rule 3")
        assertOutputNotContains(build.output, "breaks rule 1")
    }

    @Test
    fun `should pass given an api module that uses another api module`() {
        val project = fixture(DATA_API to listOf(main(I18N_API)))

        val build = project.runner("$DATA_API:checkModuleRules").build()

        assertEquals(TaskOutcome.SUCCESS, build.task("$DATA_API:checkModuleRules")?.outcome)
    }

    @Test
    fun `should pass given an api module that uses a presenter module in a test source set`() {
        val project = fixture(DATA_API to listOf(test(PRESENTER)))

        val build = project.runner("$DATA_API:checkModuleRules").build()

        assertEquals(TaskOutcome.SUCCESS, build.task("$DATA_API:checkModuleRules")?.outcome)
    }

    @Test
    fun `should fail with rule 4 given a presenter module that uses a presenter module of another feature`() {
        val project = fixture(PRESENTER to listOf(main(SETTINGS_PRESENTER)))

        val build = project.runner("$PRESENTER:checkModuleRules").buildAndFail()

        assertOutputContains(build.output, "$PRESENTER (compileClasspath) -> $SETTINGS_PRESENTER breaks rule 4")
    }

    @Test
    fun `should pass given a presenter module that uses a presenter module of the same feature`() {
        val project = fixture(PRESENTER to listOf(main(MORE_PRESENTER)))

        val build = project.runner("$PRESENTER:checkModuleRules").build()

        assertEquals(TaskOutcome.SUCCESS, build.task("$PRESENTER:checkModuleRules")?.outcome)
    }

    @Test
    fun `should fail with rule 5 given a ui module that uses a domain module`() {
        val project = fixture(UI to listOf(main(DOMAIN_THEME)))

        val build = project.runner("$UI:checkModuleRules").buildAndFail()

        assertOutputContains(build.output, "$UI (compileClasspath) -> $DOMAIN_THEME breaks rule 5")
    }

    @Test
    fun `should fail with rule 5 given a ui module that uses an api module of the data group`() {
        val project = fixture(UI to listOf(main(DATA_API)))

        val build = project.runner("$UI:checkModuleRules").buildAndFail()

        assertOutputContains(build.output, "$UI (compileClasspath) -> $DATA_API breaks rule 5")
    }

    @Test
    fun `should fail with rule 5 given a ui module that uses the ui module of another feature`() {
        val project = fixture(UI to listOf(main(SETTINGS_UI)))

        val build = project.runner("$UI:checkModuleRules").buildAndFail()

        assertOutputContains(build.output, "$UI (compileClasspath) -> $SETTINGS_UI breaks rule 5")
    }

    @Test
    fun `should pass given a ui module that uses an i18n api module and a navigation ui module`() {
        val project = fixture(UI to listOf(main(I18N_API), main(NAVIGATION_API), main(NAVIGATION_UI)))

        val build = project.runner("$UI:checkModuleRules").build()

        assertEquals(TaskOutcome.SUCCESS, build.task("$UI:checkModuleRules")?.outcome)
    }

    @Test
    fun `should pass given a ui module that uses a domain module in a test source set`() {
        val project = fixture(UI to listOf(test(DOMAIN_THEME)))

        val build = project.runner("$UI:checkModuleRules").build()

        assertEquals(TaskOutcome.SUCCESS, build.task("$UI:checkModuleRules")?.outcome)
    }

    @Test
    fun `should fail with rule 6 given a nav module that uses a presenter module`() {
        val project = fixture(NAV to listOf(main(PRESENTER)))

        val build = project.runner("$NAV:checkModuleRules").buildAndFail()

        assertOutputContains(build.output, "$NAV (compileClasspath) -> $PRESENTER breaks rule 6")
    }

    @Test
    fun `should pass given a nav module that uses an api module`() {
        val project = fixture(NAV to listOf(main(NAVIGATION_API)))

        val build = project.runner("$NAV:checkModuleRules").build()

        assertEquals(TaskOutcome.SUCCESS, build.task("$NAV:checkModuleRules")?.outcome)
    }

    @Test
    fun `should fail with rule 3 given an api module that uses a domain module`() {
        val project = fixture(DATA_API to listOf(main(DOMAIN_THEME)))

        val build = project.runner("$DATA_API:checkModuleRules").buildAndFail()

        assertOutputContains(build.output, "$DATA_API (compileClasspath) -> $DOMAIN_THEME breaks rule 3")
        assertOutputContains(build.output, "An api module uses no implementation, testing, presenter, nav, ui or domain module")
    }

    @Test
    fun `should fail with rule 4 given a presenter module that uses the ui module of its own feature`() {
        val project = fixture(PRESENTER to listOf(main(UI)))

        val build = project.runner("$PRESENTER:checkModuleRules").buildAndFail()

        assertOutputContains(build.output, "$PRESENTER (compileClasspath) -> $UI breaks rule 4")
        assertOutputContains(build.output, "A presenter module uses no ui module, and no presenter module of another feature")
    }

    @Test
    fun `should pass given a presenter module that uses a nav module`() {
        val project = fixture(PRESENTER to listOf(main(NAV)))

        val build = project.runner("$PRESENTER:checkModuleRules").build()

        assertEquals(TaskOutcome.SUCCESS, build.task("$PRESENTER:checkModuleRules")?.outcome)
    }

    @Test
    fun `should fail with rule 7 given a domain module that uses a presenter module`() {
        val project = fixture(DOMAIN_THEME to listOf(main(PRESENTER)))

        val build = project.runner("$DOMAIN_THEME:checkModuleRules").buildAndFail()

        assertOutputContains(build.output, "$DOMAIN_THEME (compileClasspath) -> $PRESENTER breaks rule 7")
        assertOutputContains(build.output, "A domain module uses no presenter, nav or ui module")
    }

    @Test
    fun `should fail with rule 7 given a domain module that uses a nav module and a ui module`() {
        val project = fixture(DOMAIN_THEME to listOf(main(NAV), main(UI)))

        val build = project.runner("$DOMAIN_THEME:checkModuleRules").buildAndFail()

        assertOutputContains(build.output, "$DOMAIN_THEME (compileClasspath) -> $NAV breaks rule 7")
        assertOutputContains(build.output, "$DOMAIN_THEME (compileClasspath) -> $UI breaks rule 7")
    }

    @Test
    fun `should pass given a domain module that uses an api module`() {
        val project = fixture(DOMAIN_THEME to listOf(main(DATA_API)))

        val build = project.runner("$DOMAIN_THEME:checkModuleRules").build()

        assertEquals(TaskOutcome.SUCCESS, build.task("$DOMAIN_THEME:checkModuleRules")?.outcome)
    }

    @Test
    fun `should pass given a domain module that uses a presenter module in a test source set`() {
        val project = fixture(DOMAIN_THEME to listOf(test(PRESENTER)))

        val build = project.runner("$DOMAIN_THEME:checkModuleRules").build()

        assertEquals(TaskOutcome.SUCCESS, build.task("$DOMAIN_THEME:checkModuleRules")?.outcome)
    }

    @Test
    fun `should pass given an implementation module and a domain module that only another module brings in through api`() {
        val project = fixture(
            UI to listOf(main(KIT)),
            KIT to listOf(api(IMPLEMENTATION), api(DOMAIN_THEME)),
        )

        val build = project.runner("$UI:checkModuleRules").build()

        assertEquals(TaskOutcome.SUCCESS, build.task("$UI:checkModuleRules")?.outcome)
    }

    @Test
    fun `should pass given an implementation module that a constraint names and another module brings in through api`() {
        val project = fixture(
            UI to listOf(main(KIT)),
            KIT to listOf(api(IMPLEMENTATION)),
            extra = mapOf(UI to "dependencies {\n    constraints {\n        implementation(project(\"$IMPLEMENTATION\"))\n    }\n}\n"),
        )

        val build = project.runner("$UI:checkModuleRules").build()

        assertEquals(TaskOutcome.SUCCESS, build.task("$UI:checkModuleRules")?.outcome)
    }

    @Test
    fun `should fail with rule 1 given a compile classpath that is registered and never realized`() {
        val project = fixture(
            PRESENTER to emptyList(),
            extra = mapOf(
                PRESENTER to """
                    val auditDependencies = configurations.dependencyScope("auditDependencies")
                    dependencies.add("auditDependencies", project("$IMPLEMENTATION"))
                    configurations.register("auditCompileClasspath") {
                        isCanBeConsumed = false
                        isCanBeResolved = true
                        extendsFrom(auditDependencies.get())
                    }
                """.trimIndent() + "\n",
            ),
        )

        val build = project.runner("$PRESENTER:checkModuleRules").buildAndFail()

        assertOutputContains(build.output, "$PRESENTER (auditCompileClasspath) -> $IMPLEMENTATION breaks rule 1")
    }

    @Test
    fun `should fail with rule 1 given an implementation module whose variant has no category`() {
        val project = fixture(
            PRESENTER to listOf(main(BOM)),
            overrides = mapOf(
                BOM to """
                    val plainElements = configurations.consumable("plainElements") {
                        attributes {
                            attribute(
                                org.gradle.api.attributes.Usage.USAGE_ATTRIBUTE,
                                objects.named(org.gradle.api.attributes.Usage::class.java, org.gradle.api.attributes.Usage.JAVA_API),
                            )
                        }
                    }
                """.trimIndent() + "\n",
            ),
        )

        val build = project.runner("$PRESENTER:checkModuleRules").buildAndFail()

        assertOutputContains(build.output, "$PRESENTER (compileClasspath) -> $BOM breaks rule 1")
    }

    @Test
    fun `should fail with rule 1 given an implementation module in iosMain`() {
        val project = fixture(
            PRESENTER to listOf(iosMain(IMPLEMENTATION)),
            ios = setOf(PRESENTER, IMPLEMENTATION),
        )

        val build = project.runner("$PRESENTER:checkModuleRules").buildAndFail()

        assertOutputContains(build.output, "CompileKlibraries) -> $IMPLEMENTATION breaks rule 1")
    }

    @Test
    fun `should pass given a testing module in commonTest`() {
        val project = fixture(
            PRESENTER to listOf(commonTest(TESTING)),
            kmp = setOf(PRESENTER, TESTING),
        )

        val build = project.runner("$PRESENTER:checkModuleRules").build()

        assertEquals(TaskOutcome.SUCCESS, build.task("$PRESENTER:checkModuleRules")?.outcome)
    }

    @Test
    fun `should fail with rule 1 given an implementation module in commonTest`() {
        val project = fixture(
            PRESENTER to listOf(commonTest(IMPLEMENTATION)),
            kmp = setOf(PRESENTER, IMPLEMENTATION),
        )

        val build = project.runner("$PRESENTER:checkModuleRules").buildAndFail()

        assertOutputContains(build.output, "TestCompileClasspath) -> $IMPLEMENTATION breaks rule 1")
        assertOutputNotContains(build.output, "$PRESENTER (jvmCompileClasspath)")
    }

    @Test
    fun `should skip a platform dependency given a platform module with an implementation name`() {
        val project = fixture(PRESENTER to listOf("implementation(platform(project(\"$BOM\")))"))

        val build = project.runner("$PRESENTER:checkModuleRules").build()

        assertEquals(TaskOutcome.SUCCESS, build.task("$PRESENTER:checkModuleRules")?.outcome)
    }

    @Test
    fun `should pass given a test graph module that uses an implementation module and a testing module in main code`() {
        val project = fixture(INFRA to listOf(main(IMPLEMENTATION), main(TESTING)), testGraph = setOf(INFRA))

        val build = project.runner("$INFRA:checkModuleRules").build()

        assertEquals(TaskOutcome.SUCCESS, build.task("$INFRA:checkModuleRules")?.outcome)
    }

    @Test
    fun `should fail with rule 5 given a ui module that is a test graph and uses a domain module`() {
        val project = fixture(UI to listOf(main(DOMAIN_THEME)), testGraph = setOf(UI))

        val build = project.runner("$UI:checkModuleRules").buildAndFail()

        assertOutputContains(build.output, "$UI (compileClasspath) -> $DOMAIN_THEME breaks rule 5")
    }

    @Test
    fun `should fail with rule 3 given an api module that is a test graph and uses a presenter module`() {
        val project = fixture(DATA_API to listOf(main(PRESENTER)), testGraph = setOf(DATA_API))

        val build = project.runner("$DATA_API:checkModuleRules").buildAndFail()

        assertOutputContains(build.output, "$DATA_API (compileClasspath) -> $PRESENTER breaks rule 3")
    }

    @Test
    fun `should pass given an app module that uses an implementation module and a testing module in main code`() {
        val project = Fixtures.extract("module-rules-entry-points", tempFolder.newFolder("project"))

        val build = project.runner(":app:checkModuleRules").build()

        assertEquals(TaskOutcome.SUCCESS, build.task(":app:checkModuleRules")?.outcome)
    }

    @Test
    fun `should pass given an XCFramework module that uses an implementation module and a testing module in main code`() {
        val project = Fixtures.extract("module-rules-entry-points", tempFolder.newFolder("project"))

        val build = project.runner(":framework:checkModuleRules").build()

        assertEquals(TaskOutcome.SUCCESS, build.task(":framework:checkModuleRules")?.outcome)
    }

    @Test
    fun `should fail with rules 1 and 2 given a module with no test graph that uses an implementation module and a testing module`() {
        val project = fixture(INFRA to listOf(main(IMPLEMENTATION), main(TESTING)))

        val build = project.runner("$INFRA:checkModuleRules").buildAndFail()

        assertOutputContains(build.output, "$INFRA (compileClasspath) -> $IMPLEMENTATION breaks rule 1")
        assertOutputContains(build.output, "$INFRA (compileClasspath) -> $TESTING breaks rule 2")
    }

    @Test
    fun `should list the broken rules in sorted order given two broken dependencies in main code`() {
        val project = fixture(PRESENTER to listOf(main(SETTINGS_PRESENTER), main(IMPLEMENTATION)))

        val build = project.runner("$PRESENTER:checkModuleRules").buildAndFail()

        val message = build.output.substringAfter("What went wrong:").substringBefore("* Try:")
        val violations = message.lines().filter { it.contains(" breaks rule ") }
        assertEquals("Expected no duplicate line, got:\n$violations", violations.distinct(), violations)
        assertEquals("Expected the lines in sorted order, got:\n$violations", violations.sorted(), violations)
        assertTrue("Expected the rule 4 line, got:\n$violations", violations.any { it.contains("$SETTINGS_PRESENTER breaks rule 4") })
        assertTrue("Expected a rule 1 line for the test classpath, got:\n$violations", violations.any { it.contains("(testCompileClasspath) -> $IMPLEMENTATION breaks rule 1") })
    }

    @Test
    fun `should make check depend on the module rules check given a presenter module that breaks a rule`() {
        val project = fixture(PRESENTER to listOf(main(IMPLEMENTATION)))

        val build = project.runner("$PRESENTER:check").buildAndFail()

        assertEquals(TaskOutcome.FAILED, build.task("$PRESENTER:checkModuleRules")?.outcome)
    }

    @Test
    fun `should make linuxTest depend on the module rules check given a presenter module that keeps the rules`() {
        val project = fixture(PRESENTER to listOf(main(DATA_API)))

        val build = project.runner("$PRESENTER:linuxTest", "--dry-run").build()

        assertOutputContains(build.output, "$PRESENTER:checkModuleRules")
    }

    @Test
    fun `should reuse the configuration cache given a second run of the module rules check`() {
        val project = fixture(PRESENTER to listOf(main(DATA_API)))

        val first = project.runner("$PRESENTER:checkModuleRules", "--configuration-cache").build()
        val second = project.runner("$PRESENTER:checkModuleRules", "--configuration-cache").build()

        assertEquals(TaskOutcome.SUCCESS, first.task("$PRESENTER:checkModuleRules")?.outcome)
        assertEquals(TaskOutcome.SUCCESS, second.task("$PRESENTER:checkModuleRules")?.outcome)
        assertOutputContains(second.output, "Reusing configuration cache.")
    }

    private fun fixture(
        vararg modules: Pair<String, List<String>>,
        kmp: Set<String> = emptySet(),
        ios: Set<String> = emptySet(),
        testGraph: Set<String> = emptySet(),
        extra: Map<String, String> = emptyMap(),
        overrides: Map<String, String> = emptyMap(),
    ): FixtureProject {
        val project = Fixtures.extract("module-rules", tempFolder.newFolder("project"))
        val dependencies = modules.toMap()
        ALL_MODULES.forEach { path ->
            val directory = File(project.rootDir, path.removePrefix(":").replace(":", "/"))
            directory.mkdirs()
            File(directory, "build.gradle.kts").writeText(
                when {
                    path in overrides -> overrides.getValue(path)
                    path == BOM -> platformBuildFile()
                    path in kmp || path in ios -> kmpBuildFile(dependencies[path].orEmpty(), path in testGraph, path in ios)
                    else -> jvmBuildFile(dependencies[path].orEmpty(), path in testGraph)
                } + extra[path].orEmpty(),
            )
        }
        return project
    }

    private fun jvmBuildFile(dependencies: List<String>, testGraph: Boolean): String = buildString {
        appendLine("plugins {")
        appendLine("    id(\"io.github.thomaskioko.gradle.plugins.jvm\")")
        appendLine("}")
        if (testGraph) {
            appendLine()
            appendLine("scaffold {")
            appendLine("    testGraph()")
            appendLine("}")
        }
        appendLine()
        appendLine("dependencies {")
        dependencies.filterNot { it.startsWithSourceSet() }.forEach { appendLine("    $it") }
        appendLine("}")
    }

    private fun kmpBuildFile(dependencies: List<String>, testGraph: Boolean, ios: Boolean): String = buildString {
        appendLine("plugins {")
        appendLine("    id(\"io.github.thomaskioko.gradle.plugins.multiplatform\")")
        appendLine("}")
        appendLine()
        appendLine("scaffold {")
        appendLine(if (ios) "    addIosTargets()" else "    addJvmTarget()")
        if (testGraph) appendLine("    testGraph()")
        appendLine("}")
        appendLine()
        appendLine("kotlin {")
        SOURCE_SETS.filter { sourceSet -> dependencies.any { it.startsWith("$sourceSet:") } }.forEach { sourceSet ->
            appendLine("    sourceSets.$sourceSet.dependencies {")
            dependencies.filter { it.startsWith("$sourceSet:") }.forEach { appendLine("        ${it.removePrefix("$sourceSet:")}") }
            appendLine("    }")
        }
        appendLine("}")
    }

    private fun platformBuildFile(): String = "plugins {\n    id(\"java-platform\")\n}\n"

    private fun main(path: String) = "implementation(project(\"$path\"))"

    private fun api(path: String) = "api(project(\"$path\"))"

    private fun test(path: String) = "testImplementation(project(\"$path\"))"

    private fun commonTest(path: String) = "commonTest:implementation(project(\"$path\"))"

    private fun iosMain(path: String) = "iosMain:implementation(project(\"$path\"))"

    private fun String.startsWithSourceSet() = SOURCE_SETS.any { startsWith("$it:") }

    private fun assertOutputContains(output: String, expected: String) {
        assertTrue("Expected '$expected' in the build output, got:\n$output", output.contains(expected))
    }

    private fun assertOutputNotContains(output: String, unexpected: String) {
        assertFalse("Expected no '$unexpected' in the build output, got:\n$output", output.contains(unexpected))
    }

    private companion object {
        val SOURCE_SETS = listOf("commonTest", "iosMain")
        const val PRESENTER = ":features:home:presenter"
        const val MORE_PRESENTER = ":features:home:more:presenter"
        const val NAV = ":features:home:nav"
        const val UI = ":features:home:ui"
        const val SETTINGS_PRESENTER = ":features:settings:presenter"
        const val SETTINGS_UI = ":features:settings:ui"
        const val DATA_API = ":data:shows:api"
        const val IMPLEMENTATION = ":data:shows:implementation"
        const val TESTING = ":data:shows:testing"
        const val OTHER_TESTING = ":data:other:testing"
        const val DOMAIN_THEME = ":domain:theme"
        const val I18N_API = ":i18n:api"
        const val NAVIGATION_API = ":navigation:api"
        const val NAVIGATION_UI = ":navigation:ui"
        const val KIT = ":core:kit"
        const val INFRA = ":core:integration:infra"
        const val BOM = ":bom:implementation"
        val ALL_MODULES = listOf(
            PRESENTER, MORE_PRESENTER, NAV, UI, SETTINGS_PRESENTER, SETTINGS_UI, DATA_API, IMPLEMENTATION, TESTING,
            OTHER_TESTING, DOMAIN_THEME, I18N_API, NAVIGATION_API, NAVIGATION_UI, KIT, INFRA, BOM,
        )
    }
}
