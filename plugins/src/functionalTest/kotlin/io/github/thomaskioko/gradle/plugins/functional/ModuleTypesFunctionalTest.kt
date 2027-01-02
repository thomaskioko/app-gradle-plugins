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

import org.gradle.testkit.runner.BuildResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ModuleTypesFunctionalTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `should add each path of the api property and each bundle given a nav module`() {
        val project = fixture()

        val build = project.runner(NAV_TASK, "-Pscaffold.nav.api=:navigation:api,:core:base").build()

        assertEquals(
            expected(
                NAV_SETUP,
                "commonMainApi:project :navigation:api",
                "commonMainApi:project :core:base",
                "commonMainApi:com.example.fixture:api-library",
                "commonMainImplementation:com.example.fixture:implementation-library",
                "commonTestImplementation:com.example.fixture:test-library",
            ),
            declared(build),
        )
    }

    @Test
    fun `should add each path of the implementation and test properties given a nav module`() {
        val project = fixture()

        val build = project.runner(
            NAV_TASK,
            "-Pscaffold.nav.implementation=:core:base",
            "-Pscaffold.nav.test=:core:extra",
        ).build()

        assertTrue(declared(build).contains("commonMainImplementation:project :core:base"))
        assertTrue(declared(build).contains("commonTestImplementation:project :core:extra"))
    }

    @Test
    fun `should add only the serialization runtime given no property and no bundle`() {
        val project = fixture()
        project.removeBundles()

        val build = project.runner(NAV_TASK).build()

        assertEquals(expected(NAV_SETUP), declared(build))
    }

    @Test
    fun `should add only the bundles given no property`() {
        val project = fixture()

        val build = project.runner(NAV_TASK).build()

        assertEquals(
            expected(
                NAV_SETUP,
                "commonMainApi:com.example.fixture:api-library",
                "commonMainImplementation:com.example.fixture:implementation-library",
                "commonTestImplementation:com.example.fixture:test-library",
            ),
            declared(build),
        )
    }

    @Test
    fun `should add only the paths given a catalog without bundles`() {
        val project = fixture()
        project.removeBundles()

        val build = project.runner(NAV_TASK, "-Pscaffold.nav.api=:navigation:api").build()

        assertEquals(expected(NAV_SETUP, "commonMainApi:project :navigation:api"), declared(build))
    }

    @Test
    fun `should add no path given a blank property`() {
        val project = fixture()
        project.removeBundles()

        listOf("", "   ", " , ,").forEach { blank ->
            val build = project.runner(NAV_TASK, "-Pscaffold.nav.api=$blank").build()

            assertEquals("Expected only the serialization runtime for '$blank'", expected(NAV_SETUP), declared(build))
        }
    }

    @Test
    fun `should trim each entry and skip empty entries given a messy property`() {
        val project = fixture()
        project.removeBundles()

        val build = project.runner(NAV_TASK, "-Pscaffold.nav.api= :navigation:api , ,:core:base ,").build()

        assertEquals(
            expected(NAV_SETUP, "commonMainApi:project :navigation:api", "commonMainApi:project :core:base"),
            declared(build),
        )
    }

    @Test
    fun `should skip the path of the module itself given a property that names it`() {
        val project = fixture()
        project.removeBundles()

        val build = project.runner(NAV_TASK, "-Pscaffold.nav.api=:features:home:nav,:navigation:api").build()

        assertEquals(expected(NAV_SETUP, "commonMainApi:project :navigation:api"), declared(build))
    }

    @Test
    fun `should keep the scaffold call and the dependencies of the module given a nav module that adds its own`() {
        val project = fixture(
            navBody = """
                scaffold {
                    configureNativeTargets("com.example.fixture") {
                        println("fixture-native-target:${'$'}{this.name}")
                    }
                }

                dependencies {
                    add("commonMainImplementation", project(":core:extra"))
                    add("commonMainApi", project(":navigation:api"))
                }
            """.trimIndent(),
        )

        val build = project.runner(NAV_TASK, "-Pscaffold.nav.api=:navigation:api,:core:base").build()

        assertTrue("Expected the native target block to run, got:\n${build.output}", build.output.contains("fixture-native-target:iosArm64"))
        val declared = declared(build)
        assertTrue(declared.contains("commonMainImplementation:project :core:extra"))
        assertTrue(declared.contains("commonMainApi:project :core:base"))
        assertTrue(declared.contains("commonMainApi:project :navigation:api"))
        assertTrue(declared.contains("commonMainApi:com.example.fixture:api-library"))
    }

    @Test
    fun `should apply the serialization plugin given a nav module`() {
        val project = fixture(
            navBody = """
                tasks.register("serializationApplied") {
                    val applied = plugins.hasPlugin("org.jetbrains.kotlin.plugin.serialization")
                    doLast { println("serialization:${'$'}applied") }
                }
            """.trimIndent(),
        )

        val build = project.runner(":features:home:nav:serializationApplied", NAV_TASK).build()

        assertTrue("Expected the serialization plugin, got:\n${build.output}", build.output.contains("serialization:true"))
        assertTrue(
            "Expected the serialization runtime in commonMainImplementation, got:\n${build.output}",
            build.output.lines().contains("declared:commonMainImplementation$SERIALIZATION_CORE"),
        )
    }

    @Test
    fun `should fail naming the plugin the path and the segment given a presenter module that applies the nav plugin`() {
        val project = fixture(presenterBuildFile = navBuildFile(""))

        val build = project.runner("$PRESENTER:help").buildAndFail()

        assertTrue(
            "Expected the layer message, got:\n${build.output}",
            build.output.contains("The nav plugin applies only to a module whose path ends in ':nav', and $PRESENTER does not."),
        )
    }

    @Test
    fun `should fail with the layer message only given a presenter module that applies the nav plugin and a catalog that breaks the platform plugin`() {
        val project = fixture(presenterBuildFile = navBuildFile(""))
        val catalog = File(project.rootDir, "gradle/libs.versions.toml")
        catalog.writeText(catalog.readLines().filterNot { it.startsWith("android-compile") }.joinToString("\n"))
        File(project.rootDir, "features/home/nav/build.gradle.kts").writeText(JVM_BUILD_FILE)

        val build = project.runner("$PRESENTER:help").buildAndFail()

        assertTrue(
            "Expected the layer message, got:\n${build.output}",
            build.output.contains("The nav plugin applies only to a module whose path ends in ':nav', and $PRESENTER does not."),
        )
        assertFalse("Expected no platform error, got:\n${build.output}", build.output.contains("android-compile"))
    }

    @Test
    fun `should configure the module given a path that names no project`() {
        val project = fixture()

        val build = project.runner("$NAV:help", "-Pscaffold.nav.api=:missing").build()

        assertTrue("Expected the help task to run, got:\n${build.output}", build.output.contains("Welcome to Gradle"))
    }

    @Test
    fun `should fail with the unknown project error given a path that names no project when a task reads the dependencies`() {
        val project = fixture()

        val build = project.runner(NAV_TASK, "-Pscaffold.nav.api=:missing").buildAndFail()

        assertTrue(
            "Expected the unknown project error, got:\n${build.output}",
            build.output.contains("Project with path ':missing' could not be found"),
        )
    }

    @Test
    fun `should fail while Gradle resolves the compile classpath given a path that names no project`() {
        val project = fixture(
            navBody = """
                tasks.register("resolveCompileClasspath") {
                    val classpath = configurations.getByName("jvmCompileClasspath").incoming.files
                    inputs.files(classpath)
                    doLast { println("resolved:${'$'}{classpath.files.size}") }
                }
            """.trimIndent(),
        )
        project.removeBundles()

        val build = project.runner("$NAV:resolveCompileClasspath", "-Pscaffold.nav.api=:missing").buildAndFail()

        assertTrue(
            "Expected Gradle to fail while it resolves the classpath, got:\n${build.output}",
            build.output.contains("Could not resolve all dependencies for configuration ':features:home:nav:jvmCompileClasspath'"),
        )
        assertTrue(
            "Expected the unknown project error, got:\n${build.output}",
            build.output.contains("Project with path ':missing' could not be found"),
        )
        assertFalse(
            "Expected the module to configure, got:\n${build.output}",
            build.output.contains("A problem occurred configuring project"),
        )
    }

    @Test
    fun `should fail naming the property given an entry with no leading colon`() {
        val project = fixture()

        val build = project.runner(NAV_TASK, "-Pscaffold.nav.api=navigation:api").buildAndFail()

        assertTrue(
            "Expected the entry message, got:\n${build.output}",
            build.output.contains("scaffold.nav.api entry 'navigation:api' must be a project path that starts with ':'"),
        )
    }

    @Test
    fun `should reuse the configuration cache given a second run of a nav module`() {
        val project = fixture()
        val arguments = arrayOf(NAV_TASK, "-Pscaffold.nav.api=:navigation:api", "--configuration-cache")

        val first = project.runner(*arguments).build()
        val second = project.runner(*arguments).build()

        assertEquals(declared(first), declared(second))
        assertTrue("Expected a reused cache, got:\n${second.output}", second.output.contains("Reusing configuration cache."))
    }

    @Test
    fun `should add each path of the api property and each bundle given a presenter module`() {
        val project = fixture(presenterBuildFile = presenterBuildFile(""))

        val build = project.runner(PRESENTER_TASK, "-Pscaffold.presenter.api=:navigation:api,:core:base").build()

        assertEquals(
            expected(
                PRESENTER_SETUP,
                "commonMainApi:project :navigation:api",
                "commonMainApi:project :core:base",
                "commonMainApi:com.example.fixture:presenter-api-library",
                "commonMainImplementation:com.example.fixture:presenter-implementation-library",
                "commonTestImplementation:com.example.fixture:presenter-test-library",
            ),
            declared(build),
        )
    }

    @Test
    fun `should add each path of the implementation and test properties given a presenter module`() {
        val project = fixture(presenterBuildFile = presenterBuildFile(""))

        val build = project.runner(
            PRESENTER_TASK,
            "-Pscaffold.presenter.implementation=:core:base",
            "-Pscaffold.presenter.test=:core:extra",
        ).build()

        assertTrue(declared(build).contains("commonMainImplementation:project :core:base"))
        assertTrue(declared(build).contains("commonTestImplementation:project :core:extra"))
    }

    @Test
    fun `should keep the dependencies of the module given a presenter module that adds its own`() {
        val project = fixture(
            presenterBuildFile = presenterBuildFile(
                """
                dependencies {
                    add("commonMainImplementation", project(":core:extra"))
                    add("commonMainApi", project(":navigation:api"))
                }
                """.trimIndent(),
            ),
        )

        val build = project.runner(PRESENTER_TASK, "-Pscaffold.presenter.api=:navigation:api,:core:base").build()

        val declared = declared(build)
        assertTrue(declared.contains("commonMainImplementation:project :core:extra"))
        assertTrue(declared.contains("commonMainApi:project :core:base"))
        assertTrue(declared.contains("commonMainApi:project :navigation:api"))
        assertTrue(declared.contains("commonMainApi:com.example.fixture:presenter-api-library"))
    }

    @Test
    fun `should generate presenter bindings for Android given a standalone debug APK build`() {
        val project = presenterApp("scaffold { useCodegen() }")
        val arguments = arrayOf(":app:assembleDebug", "-Papp.debugOnly=true", "--configuration-cache")

        val build = project.runner(*arguments).build()
        val second = project.runner(*arguments).build()

        assertTrue(second.output, second.output.contains("Reusing configuration cache."))
        assertTrue(build.output, build.output.contains("androidSources:true"))
        val declared = declared(build)
        assertTrue(declared.toString(), declared.contains("kspAndroid$CODEGEN_PROCESSOR"))
        assertFalse(declared.contains("kspCommonMainMetadata$CODEGEN_PROCESSOR"))
    }

    @Test
    fun `should include JVM bindings only in shared sources given a single JVM test task`() {
        val project = presenterApp("scaffold { useCodegen() }")
        val presenter = File(project.rootDir, "features/x/presenter")
        val binding = File(presenter, "build/generated/ksp/jvm/jvmMain/kotlin/Binding.kt")
        binding.parentFile.mkdirs()
        binding.writeText("class Binding")
        val arguments = arrayOf("$PRESENTER:jvmTest", "-Papp.debugOnly=true", "--configuration-cache")

        val build = project.runner(*arguments).build()
        val second = project.runner(*arguments).build()

        assertTrue(second.output, second.output.contains("Reusing configuration cache."))
        assertTrue(build.output, build.output.contains("commonBinding:true"))
        assertTrue(build.output, build.output.contains("jvmBinding:false"))
        val declared = declared(build)
        assertTrue(declared.toString(), declared.contains("kspJvm$CODEGEN_PROCESSOR"))
        assertFalse(declared.contains("kspCommonMainMetadata$CODEGEN_PROCESSOR"))
        assertFalse(declared.contains("kspAndroid$CODEGEN_PROCESSOR"))
    }

    @Test
    fun `should select the simulator processor and reuse configuration given a standalone debug framework opt-in`() {
        val project = simulatorApp()
        val arguments = arrayOf(SIMULATOR_LINK, ENABLE_IOS, SIMULATOR_CODEGEN, "--configuration-cache")

        val first = project.runner(*arguments).build()
        val second = project.runner(*arguments).build()

        assertTrue(second.output, second.output.contains("Reusing configuration cache."))
        assertTrue(first.output, declared(first).contains("kspIosSimulatorArm64$CODEGEN_PROCESSOR"))
        assertFalse(declared(first).contains("kspCommonMainMetadata$CODEGEN_PROCESSOR"))
    }

    @Test
    fun `should keep generated bindings out of the metadata processor inputs given a previous build`() {
        val project = presenterApp(
            """
            dependencies { add("kspJvm", "com.example.fixture:other-processor:1.0") }
            tasks.register("checkMetadataInputs") {
                val processor = tasks.named<com.google.devtools.ksp.gradle.KspAATask>("kspCommonMainKotlinMetadata").get()
                val inputs = processor.kspConfig.commonSourceRoots.files.map { it.name }
                val common = kotlin.sourceSets.getByName("commonMain")
                val binding = layout.buildDirectory.file("generated/ksp/metadata/commonMain/kotlin/Binding.kt").get().asFile
                val visible = binding in common.kotlin.files || binding in common.generatedKotlin.files
                val jvm = tasks.named<com.google.devtools.ksp.gradle.KspAATask>("kspKotlinJvm").get()
                val downstream = binding in jvm.kspConfig.sourceRoots.files && binding in jvm.kspConfig.javaSourceRoots.files
                doLast { println("Metadata inputs: " + inputs + " binding visible=" + visible + " downstream=" + downstream) }
            }
            """.trimIndent(),
        )
        val presenter = File(project.rootDir, "features/x/presenter")
        listOf(
            "src/commonMain/kotlin/Shared.kt",
            "build/generated/ksp/metadata/commonMain/kotlin/Binding.kt",
        ).forEach { path ->
            val file = File(presenter, path)
            file.parentFile.mkdirs()
            file.writeText("class ${file.nameWithoutExtension}")
        }

        val build = project.runner("$PRESENTER:checkMetadataInputs", ENABLE_IOS).build()

        assertTrue(build.output, build.output.contains("Metadata inputs: [Shared.kt] binding visible=true downstream=true"))
    }

    @Test
    fun `should only read common sources given simulator navigation generation`() {
        val project = simulatorApp(
            """
            scaffold { useCodegen() }
            tasks.configureEach { if (name == "declaredDependencies") dependsOn("checkSimulatorInputs") }
            tasks.register("checkSimulatorInputs") {
                val processor = tasks.named<com.google.devtools.ksp.gradle.KspAATask>("kspKotlinIosSimulatorArm64").get()
                val inputs = processor.kspConfig.sourceRoots.files.map { it.name }
                val javaInputs = processor.kspConfig.javaSourceRoots.files.map { it.name }
                val platform = kotlin.sourceSets.getByName("iosSimulatorArm64Main")
                val common = kotlin.sourceSets.getByName("commonMain")
                val binding = layout.buildDirectory.file("generated/ksp/iosSimulatorArm64/iosSimulatorArm64Main/kotlin/Binding.kt").get().asFile
                val shared = binding in common.kotlin.files
                val duplicated = binding in platform.kotlin.files || binding in platform.generatedKotlin.files
                doLast { println("Inputs: " + inputs + " java=" + javaInputs + " shared=" + shared + " duplicate=" + duplicated) }
            }
            """.trimIndent(),
        )
        val presenter = File(project.rootDir, "features/x/presenter")
        listOf(
            "src/commonMain/kotlin/Shared.kt",
            "src/iosMain/kotlin/Apple.kt",
            "src/iosSimulatorArm64Main/kotlin/Simulator.kt",
            "build/generated/ksp/iosSimulatorArm64/iosSimulatorArm64Main/kotlin/Binding.kt",
        ).forEach { path ->
            val file = File(presenter, path)
            file.parentFile.mkdirs()
            file.writeText("class ${file.nameWithoutExtension}")
        }

        val result = project.runner(SIMULATOR_LINK, ENABLE_IOS, SIMULATOR_CODEGEN).build()

        assertTrue(result.output, result.output.contains("Inputs: [Shared.kt] java=[Shared.kt] shared=true duplicate=false"))
    }

    @Test
    fun `should run simulator generation before metadata needed by another presenter`() {
        val project = simulatorApp(
            """
            configurations.configureEach {
                exclude(group = "com.example.codegen")
                exclude(group = "com.example.fixture")
            }
            tasks.configureEach { if (name == "declaredDependencies") dependsOn("compileCommonMainKotlinMetadata") }
            """.trimIndent(),
        )

        val output = project.runner(SIMULATOR_LINK, ENABLE_IOS, SIMULATOR_CODEGEN, "--dry-run").build().output

        val generation = output.indexOf("$PRESENTER:kspKotlinIosSimulatorArm64")
        assertTrue(output, generation >= 0)
        assertTrue(output, output.indexOf("$PRESENTER:kspCommonMainKotlinMetadata") > generation)
        assertTrue(output, output.indexOf("$PRESENTER:compileCommonMainKotlinMetadata") > generation)
    }

    @Test
    fun `should select simulator bindings only for an ARM64 debug simulator in Xcode`() {
        val project = simulatorApp()
        val debug = mapOf(
            "PLATFORM_NAME" to "iphonesimulator",
            "SDK_NAME" to "iphonesimulator26.0",
            "ARCHS" to "arm64",
            "CONFIGURATION" to "Debug",
            "IS_MACCATALYST" to "NO",
            "KOTLIN_FRAMEWORK_BUILD_TYPE" to null,
        )
        val args = arrayOf(":app:embedAndSignAppleFrameworkForXcode", ENABLE_IOS, SIMULATOR_CODEGEN, "--configuration-cache")

        val simulator = project.runnerWithEnvironment(debug, *args).build()
        assertTrue(simulator.output, declared(simulator).contains("kspIosSimulatorArm64$CODEGEN_PROCESSOR"))
        listOf(
            "SDK_NAME" to "iphoneos26.0",
            "SDK_NAME" to null,
            "PLATFORM_NAME" to "iphoneos",
            "ARCHS" to "arm64 x86_64",
            "CONFIGURATION" to "Release",
            "PLATFORM_NAME" to null,
            "IS_MACCATALYST" to "YES",
        ).forEach { change ->
            val fallback = project.runnerWithEnvironment(debug + change, *args).build()
            assertTrue(fallback.output, declared(fallback).contains("kspCommonMainMetadata$CODEGEN_PROCESSOR"))
            assertFalse(declared(fallback).contains("kspIosSimulatorArm64$CODEGEN_PROCESSOR"))
        }
    }

    @Test
    fun `should keep shared bindings given a custom presenter without a simulator target`() {
        val project = simulatorApp()
        File(project.rootDir, "features/x/presenter/build.gradle.kts").writeText(
            """
            plugins {
                id("org.jetbrains.kotlin.multiplatform")
                id("com.android.kotlin.multiplatform.library")
                id("io.github.thomaskioko.gradle.plugins.base")
            }
            kotlin {
                jvm()
                android {
                    namespace = "sample.presenter"
                    compileSdk = 35
                }
            }
            scaffold { useCodegen() }
            tasks.register("declaredDependencies") {
                val processors = configurations.getByName("kspCommonMainMetadata").dependencies.map { it.name }
                doLast { println("Shared processors: " + processors) }
            }
            """.trimIndent(),
        )

        val result = project.runner(SIMULATOR_LINK, ENABLE_IOS, SIMULATOR_CODEGEN).build()

        assertTrue(result.output, result.output.contains("Shared processors: [processor]"))
    }

    @Test
    fun `should keep shared bindings outside the simulator opt-in`() {
        val project = simulatorApp()

        listOf(
            arrayOf(SIMULATOR_LINK, ENABLE_IOS),
            arrayOf(SIMULATOR_LINK, SIMULATOR_CODEGEN, "-Papp.enableIos=false"),
            arrayOf(SIMULATOR_LINK, ENABLE_IOS, SIMULATOR_CODEGEN, "help"),
            arrayOf(SIMULATOR_LINK, ENABLE_IOS, SIMULATOR_CODEGEN, "-Didea.sync.active=true"),
            arrayOf(":app:linkReleaseFrameworkIosSimulatorArm64", ENABLE_IOS, SIMULATOR_CODEGEN),
            arrayOf(":app:linkDebugFrameworkIosArm64", ENABLE_IOS, SIMULATOR_CODEGEN),
        ).forEach { args ->
            val result = project.runner(*args).build()
            assertTrue(result.output, declared(result).contains("kspCommonMainMetadata$CODEGEN_PROCESSOR"))
            assertFalse(declared(result).contains("kspIosSimulatorArm64$CODEGEN_PROCESSOR"))
        }
    }

    @Test
    fun `should keep shared bindings given another simulator or metadata processor`() {
        val project = simulatorApp(
            """
            val processorConfiguration = providers.gradleProperty("extraProcessor").get()
            afterEvaluate { dependencies.add(processorConfiguration, "com.example.fixture:other-processor:1.0") }
            """.trimIndent(),
        )

        listOf("kspIosSimulatorArm64", "kspCommonMainMetadata", "ksp").forEach { extra ->
            val result = project.runner(
                SIMULATOR_LINK,
                ENABLE_IOS,
                SIMULATOR_CODEGEN,
                "-PextraProcessor=$extra",
                "-Pksp.allow.all.target.configuration=${extra == "ksp"}",
            ).build()
            val dependencies = declared(result)
            assertTrue(result.output, dependencies.contains("kspCommonMainMetadata$CODEGEN_PROCESSOR"))
            assertTrue(result.output, dependencies.contains("$extra:com.example.fixture:other-processor"))
            assertFalse(dependencies.contains("kspIosSimulatorArm64$CODEGEN_PROCESSOR"))
        }
    }

    @Test
    fun `should share JVM bindings given an explicit Linux test request`() {
        val project = presenterApp()
        val binding = File(project.rootDir, "features/x/presenter/build/generated/ksp/jvm/jvmMain/kotlin/Binding.kt")
        binding.parentFile.mkdirs()
        binding.writeText("class Binding")
        val arguments = arrayOf("linuxTest", "-x", "$NAV:linuxTest", "-Papp.debugOnly=false", LINUX_CODEGEN, "--configuration-cache")

        val build = project.runner(*arguments).build()
        val second = project.runner(*arguments).build()

        assertTrue(second.output, second.output.contains("Reusing configuration cache."))
        assertTrue(build.output, build.output.contains("commonBinding:true jvmBinding:false"))
        val declared = declared(build)
        assertTrue(declared.toString(), declared.contains("kspJvm$CODEGEN_PROCESSOR"))
        assertFalse(declared.contains("kspCommonMainMetadata$CODEGEN_PROCESSOR"))
    }

    @Test
    fun `should exclude JVM sources given Linux tests with shared bindings`() {
        val project = presenterApp(
            """
            tasks.named("linuxTest") { dependsOn("checkLinuxSources") }
            tasks.register("checkLinuxSources") {
                val processor = tasks.named<com.google.devtools.ksp.gradle.KspAATask>("kspKotlinJvm").get()
                val kotlinFiles = processor.kspConfig.sourceRoots.files.map { it.name }
                val javaFiles = processor.kspConfig.javaSourceRoots.files.map { it.name }
                doLast {
                    println("Kotlin inputs: " + kotlinFiles)
                    println("Java inputs: " + javaFiles)
                }
            }
            """.trimIndent(),
        )
        val presenter = File(project.rootDir, "features/x/presenter")
        listOf("src/commonMain/kotlin/Shared.kt", "src/jvmMain/kotlin/JvmOnly.kt", "build/generated/ksp/jvm/jvmMain/kotlin/Binding.kt").forEach { path ->
            val source = File(presenter, path)
            source.parentFile.mkdirs()
            source.writeText("class ${source.nameWithoutExtension}")
        }

        val build = project.runner("linuxTest", "-x", "$NAV:linuxTest", "-Papp.debugOnly=false", LINUX_CODEGEN).build()

        assertTrue(build.output, build.output.contains("Kotlin inputs: [Shared.kt]"))
        assertTrue(build.output, build.output.contains("Java inputs: [Shared.kt]"))
    }

    @Test
    fun `should schedule JVM generation before Android compilation given Linux tests without JVM tests`() {
        val project = presenterApp(
            """
            configurations.configureEach {
                exclude(group = "com.example.codegen")
                exclude(group = "com.example.fixture")
            }
            val androidTask = providers.gradleProperty("androidTask").get()
            if (androidTask == "kspAndroidMain") {
                dependencies { add("kspAndroid", "com.example.fixture:android-processor:1.0") }
            }
            if (providers.gradleProperty("lateProcessor").isPresent) {
                afterEvaluate { dependencies.add("kspJvm", "com.example.fixture:other-processor:1.0") }
            }
            tasks.named("linuxTest") { dependsOn(androidTask) }
            """.trimIndent(),
        )

        fun schedule(androidTask: String, lateProcessor: Boolean = false): String {
            val arguments = buildList {
                addAll(listOf("linuxTest", "-Papp.debugOnly=false", LINUX_CODEGEN, "-PandroidTask=$androidTask"))
                addAll(listOf("-x", "$NAV:linuxTest", "-x", "$PRESENTER:jvmTest", "--dry-run"))
                if (androidTask == "compileAndroidMain") addAll(listOf("-x", "$PRESENTER:kspAndroidMain"))
                if (lateProcessor) add("-PlateProcessor=true")
            }
            return project.runner(*arguments.toTypedArray()).build().output
        }

        listOf("kspAndroidMain", "compileAndroidMain").forEach { androidTask ->
            val output = schedule(androidTask)
            val generation = output.indexOf("$PRESENTER:kspKotlinJvm")
            assertTrue(output, generation >= 0)
            assertTrue(output, output.indexOf("$PRESENTER:$androidTask") > generation)
            if (androidTask == "compileAndroidMain") assertFalse(output, output.contains("$PRESENTER:kspAndroidMain"))
        }

        val fallback = schedule("compileAndroidMain", lateProcessor = true)
        val metadata = fallback.indexOf("$PRESENTER:kspCommonMainKotlinMetadata")
        assertTrue(fallback, metadata >= 0)
        assertTrue(fallback, fallback.indexOf("$PRESENTER:compileAndroidMain") > metadata)
        assertFalse(fallback, fallback.contains("$PRESENTER:kspKotlinJvm"))
    }

    @Test
    fun `should keep shared bindings given Linux tests outside the opt-in`() {
        val project = presenterApp()
        val requests = listOf(
            arrayOf("-Papp.debugOnly=false"),
            arrayOf("-Papp.debugOnly=false", "-Papp.linuxTestJvmCodegen=false"),
            arrayOf(LINUX_CODEGEN),
            arrayOf(LINUX_CODEGEN, "-Papp.debugOnly=true"),
            arrayOf(LINUX_CODEGEN, "-Papp.debugOnly=false", "-Papp.enableIos=true"),
            arrayOf(LINUX_CODEGEN, "-Papp.debugOnly=false", "help"),
        )

        requests.forEach { arguments ->
            val build = project.runner("linuxTest", "-x", "$NAV:linuxTest", *arguments).build()
            val declared = declared(build)
            assertTrue(build.output, declared.contains("kspCommonMainMetadata$CODEGEN_PROCESSOR"))
            assertFalse(declared.contains("kspJvm$CODEGEN_PROCESSOR"))
            assertFalse(build.output.contains("commonBinding:"))
        }
    }

    @Test
    fun `should keep shared bindings given Linux tests with another processor`() {
        val project = presenterApp(
            """
            val otherProcessor = providers.gradleProperty("otherProcessor").get()
            dependencies { add(otherProcessor, "com.example.fixture:other-processor:1.0") }
            """.trimIndent(),
        )

        listOf("kspJvm", "ksp", "kspCommonMainMetadata").forEach { configuration ->
            val build = project.runner(
                "linuxTest",
                "-x",
                "$NAV:linuxTest",
                "-Papp.debugOnly=false",
                LINUX_CODEGEN,
                "-PotherProcessor=$configuration",
                "-Pksp.allow.all.target.configuration=${configuration == "ksp"}",
            ).build()

            val declared = declared(build)
            assertTrue(build.output, declared.contains("kspCommonMainMetadata$CODEGEN_PROCESSOR"))
            assertTrue(build.output, declared.contains("$configuration:com.example.fixture:other-processor"))
            assertFalse(declared.contains("kspJvm$CODEGEN_PROCESSOR"))
            assertFalse(build.output.contains("commonBinding:"))
        }
    }

    @Test
    fun `should preserve JVM sources given a Linux processor added after evaluation`() {
        val project = presenterApp(
            """
            val otherProcessor = providers.gradleProperty("otherProcessor").get()
            afterEvaluate { dependencies.add(otherProcessor, "com.example.fixture:other-processor:1.0") }
            tasks.named("linuxTest") { dependsOn("checkJvmSources") }
            tasks.register("checkJvmSources") {
                val processor = tasks.named<com.google.devtools.ksp.gradle.KspAATask>("kspKotlinJvm").get()
                val inputs = processor.kspConfig.sourceRoots.files.intersect(processor.kspConfig.javaSourceRoots.files).map { it.name }
                doLast { println("Other processor inputs: " + inputs) }
            }
            """.trimIndent(),
        )
        val source = File(project.rootDir, "features/x/presenter/src/jvmMain/kotlin/JvmOnly.kt")
        source.parentFile.mkdirs()
        source.writeText("class JvmOnly")

        listOf("kspJvm", "ksp").forEach { configuration ->
            val build = project.runner(
                "linuxTest",
                "-x",
                "$NAV:linuxTest",
                "-Papp.debugOnly=false",
                LINUX_CODEGEN,
                "-PotherProcessor=$configuration",
                "-Pksp.allow.all.target.configuration=${configuration == "ksp"}",
            ).build()

            assertTrue(build.output, declared(build).contains("kspCommonMainMetadata$CODEGEN_PROCESSOR"))
            assertTrue(build.output, build.output.contains("Other processor inputs: [JvmOnly.kt]"))
        }
    }

    @Test
    fun `should keep the sources of another shared processor given a short debug build`() {
        val project = presenterApp(
            """
            dependencies { add("kspCommonMainMetadata", "com.example.fixture:other-processor:1.0") }
            afterEvaluate {
                val output = layout.buildDirectory.dir("generated/ksp/metadata/commonMain/kotlin").get().asFile
                println("metadataSources:" + (output in kotlin.sourceSets.getByName("commonMain").kotlin.srcDirs))
            }
            """.trimIndent(),
        )

        val results = listOf(listOf("help"), listOf(":app:assembleDebug"), listOf("$PRESENTER:jvmTest")).map { tasks ->
            val output = project.runner(*(tasks + "-Papp.debugOnly=true").toTypedArray()).build().output
            tasks.toString() to output.lines().filter { it.startsWith("metadataSources:") }
        }

        assertEquals(results.map { it.first to listOf("metadataSources:true") }, results)
    }

    @Test
    fun `should keep shared navigation bindings given a debug APK build and another processor`() {
        val project = presenterApp(
            """
            val otherProcessor = providers.gradleProperty("otherProcessor").get()
            dependencies { add(otherProcessor, "com.example.fixture:other-processor:1.0") }
            """.trimIndent(),
        )

        listOf("kspAndroid", "kspCommonMainMetadata").forEach { configuration ->
            val build = project.runner(":app:assembleDebug", "-Papp.debugOnly=true", "-PotherProcessor=$configuration").build()

            val declared = declared(build)
            assertTrue(build.output, declared.contains("kspCommonMainMetadata$CODEGEN_PROCESSOR"))
            assertTrue(build.output, declared.contains("$configuration:com.example.fixture:other-processor"))
            assertFalse(declared.contains("kspAndroid$CODEGEN_PROCESSOR"))
            assertTrue(build.output, build.output.contains("androidSources:false"))
        }
    }

    @Test
    fun `should generate bindings before metadata needed by another presenter given a short debug build`() {
        val project = presenterApp(
            """
            configurations.configureEach {
                exclude(group = "com.example.codegen")
                exclude(group = "com.example.fixture")
            }
            tasks.named("jvmTest") { dependsOn("compileCommonMainKotlinMetadata") }
            """.trimIndent(),
        )
        File(project.rootDir, "app/build.gradle.kts").writeText(
            """tasks.register("assembleDebug") { dependsOn("$PRESENTER:compileCommonMainKotlinMetadata") }""",
        )

        listOf(
            ":app:assembleDebug" to "$PRESENTER:kspAndroidMain",
            "$PRESENTER:jvmTest" to "$PRESENTER:kspKotlinJvm",
        ).forEach { (task, processorTask) ->
            val output = project.runner(task, "-Papp.debugOnly=true", "--dry-run").build().output

            val generation = output.indexOf("$processorTask SKIPPED")
            assertTrue(output, generation >= 0)
            assertTrue(output, output.indexOf("$PRESENTER:compileCommonMainKotlinMetadata SKIPPED") > generation)
        }
    }

    @Test
    fun `should keep shared navigation bindings given another JVM processor`() {
        val project = presenterApp("""dependencies { add("kspJvm", "com.example.fixture:other-processor:1.0") }""")

        val build = project.runner("$PRESENTER:jvmTest", "-Papp.debugOnly=true").build()

        val declared = declared(build)
        assertTrue(declared.toString(), declared.contains("kspCommonMainMetadata$CODEGEN_PROCESSOR"))
        assertTrue(declared.toString(), declared.contains("kspJvm:com.example.fixture:other-processor"))
        assertFalse(declared.contains("kspJvm$CODEGEN_PROCESSOR"))
        assertFalse(build.output.contains("commonBinding:"))
    }

    @Test
    fun `should generate presenter bindings in commonMain given a mixed or multiplatform build`() {
        val project = presenterApp()
        val requests = listOf(
            arrayOf(":app:assembleDebug", "help", "-Papp.debugOnly=true"),
            arrayOf(":app:assembleDebug", "-Papp.debugOnly=true", "-Papp.enableIos=true"),
            arrayOf(":app:assembleDebug", "-Papp.debugOnly=false"),
            arrayOf("jvmTest", "-x", "$NAV:jvmTest", "-Papp.debugOnly=true"),
            arrayOf("$PRESENTER:jvmTest", "help", "-Papp.debugOnly=true"),
            arrayOf("$PRESENTER:jvmTest", "-Papp.debugOnly=true", "-Papp.enableIos=true"),
            arrayOf("$PRESENTER:jvmTest", "-Papp.debugOnly=false"),
        )

        requests.forEach { arguments ->
            val build = project.runner(*arguments).build()
            assertTrue(build.output, build.output.contains("androidSources:false"))
            val declared = declared(build)
            assertTrue(declared.toString(), declared.contains("kspCommonMainMetadata$CODEGEN_PROCESSOR"))
            assertFalse(declared.contains("kspAndroid$CODEGEN_PROCESSOR"))
            assertFalse(declared.contains("kspJvm$CODEGEN_PROCESSOR"))
        }
    }

    @Test
    fun `should apply the codegen given a presenter module`() {
        val project = fixture(
            presenterBuildFile = presenterBuildFile(
                """
                tasks.register("codegenApplied") {
                    val metro = plugins.hasPlugin("dev.zacsweers.metro")
                    val ksp = plugins.hasPlugin("com.google.devtools.ksp")
                    doLast { println("codegen:${'$'}metro:${'$'}ksp") }
                }
                """.trimIndent(),
            ),
        )

        val build = project.runner("$PRESENTER:codegenApplied", PRESENTER_TASK).build()

        assertTrue("Expected Metro and KSP, got:\n${build.output}", build.output.contains("codegen:true:true"))
        val declared = declared(build)
        assertTrue("Expected the codegen annotations, got:\n$declared", declared.contains("commonMainImplementation$CODEGEN_ANNOTATIONS"))
        assertTrue("Expected the processor on the metadata run, got:\n$declared", declared.contains("kspCommonMainMetadata$CODEGEN_PROCESSOR"))
    }

    @Test
    fun `should fail naming the plugin and the path given a ui module that applies the presenter plugin`() {
        val project = fixture(uiBuildFile = presenterBuildFile(""))

        val build = project.runner("$UI:help").buildAndFail()

        assertTrue(
            "Expected the layer message, got:\n${build.output}",
            build.output.contains("The presenter plugin applies only to a module whose path ends in ':presenter', and $UI does not."),
        )
    }

    @Test
    fun `should reuse the configuration cache given a second run of a presenter module`() {
        val project = fixture(presenterBuildFile = presenterBuildFile(""))
        val arguments = arrayOf(PRESENTER_TASK, "-Pscaffold.presenter.api=:navigation:api", "--configuration-cache")

        val first = project.runner(*arguments).build()
        val second = project.runner(*arguments).build()

        assertEquals(declared(first), declared(second))
        assertTrue("Expected a reused cache, got:\n${second.output}", second.output.contains("Reusing configuration cache."))
    }

    @Test
    fun `should add each path of the property to api implementation and testImplementation given a ui module`() {
        val project = fixture(uiBuildFile = uiBuildFile(""))

        val build = project.runner(
            UI_TASK,
            "-Pscaffold.ui.api=:navigation:api",
            "-Pscaffold.ui.implementation=:core:base",
            "-Pscaffold.ui.test=:core:extra",
        ).build()

        assertEquals(
            expected(
                UI_SETUP,
                "api:project :navigation:api",
                "api:com.example.fixture:ui-api-library",
                "implementation:project :core:base",
                "implementation:com.example.fixture:ui-implementation-library",
                "testImplementation:project :core:extra",
                "testImplementation:com.example.fixture:ui-test-library",
            ),
            declared(build),
        )
    }

    @Test
    fun `should add only the bundles given a ui module and no property`() {
        val project = fixture(uiBuildFile = uiBuildFile(""))

        val build = project.runner(UI_TASK).build()

        assertEquals(
            expected(
                UI_SETUP,
                "api:com.example.fixture:ui-api-library",
                "implementation:com.example.fixture:ui-implementation-library",
                "testImplementation:com.example.fixture:ui-test-library",
            ),
            declared(build),
        )
    }

    @Test
    fun `should keep the dependencies of the module given a ui module that adds its own`() {
        val project = fixture(
            uiBuildFile = uiBuildFile(
                """
                dependencies {
                    add("implementation", project(":core:extra"))
                    add("api", project(":navigation:api"))
                }
                """.trimIndent(),
            ),
        )

        val build = project.runner(UI_TASK, "-Pscaffold.ui.api=:navigation:api,:core:base").build()

        val declared = declared(build)
        assertTrue(declared.contains("implementation:project :core:extra"))
        assertTrue(declared.contains("api:project :core:base"))
        assertTrue(declared.contains("api:project :navigation:api"))
        assertTrue(declared.contains("api:com.example.fixture:ui-api-library"))
    }

    @Test
    fun `should apply the codegen the compose compiler and roborazzi given a ui module`() {
        val project = fixture(
            uiBuildFile = uiBuildFile(
                """
                tasks.register("uiSetupApplied") {
                    val applied = listOf(
                        "dev.zacsweers.metro",
                        "com.google.devtools.ksp",
                        "org.jetbrains.kotlin.plugin.compose",
                        "io.github.takahirom.roborazzi",
                    ).map { plugins.hasPlugin(it) }
                    doLast { println("ui-setup:${'$'}applied") }
                }
                """.trimIndent(),
            ),
        )

        val build = project.runner("$UI:uiSetupApplied", UI_TASK).build()

        assertTrue("Expected Metro, KSP, Compose and Roborazzi, got:\n${build.output}", build.output.contains("ui-setup:[true, true, true, true]"))
        val declared = declared(build)
        assertTrue("Expected the codegen annotations, got:\n$declared", declared.contains("implementation$CODEGEN_ANNOTATIONS"))
        assertTrue("Expected the processor on ksp, got:\n$declared", declared.contains("ksp$CODEGEN_PROCESSOR"))
        assertTrue("Expected the Roborazzi test dependencies, got:\n$declared", declared.containsAll(UI_SETUP.filter { it.startsWith("test") }))
    }

    @Test
    fun `should fail naming the plugin and the path given a presenter module that applies the ui plugin`() {
        val project = fixture(presenterBuildFile = uiBuildFile(""))

        val build = project.runner("$PRESENTER:help").buildAndFail()

        assertTrue(
            "Expected the layer message, got:\n${build.output}",
            build.output.contains("The ui plugin applies only to a module whose path ends in ':ui', and $PRESENTER does not."),
        )
    }

    @Test
    fun `should reuse the configuration cache given a second run of a ui module`() {
        val project = fixture(uiBuildFile = uiBuildFile(""))
        val arguments = arrayOf(UI_TASK, "-Pscaffold.ui.api=:navigation:api", "--configuration-cache")

        val first = project.runner(*arguments).build()
        val second = project.runner(*arguments).build()

        assertEquals(declared(first), declared(second))
        assertTrue("Expected a reused cache, got:\n${second.output}", second.output.contains("Reusing configuration cache."))
    }

    @Test
    fun `should add each path of the properties and each bundle given a domain module`() {
        assertDefaults(DOMAIN_LAYER)
    }

    @Test
    fun `should keep the dependencies of the module given a domain module that adds its own`() {
        assertOwnDependencies(DOMAIN_LAYER)
    }

    @Test
    fun `should apply metro and the android target given a domain module`() {
        assertPlatform(DOMAIN_LAYER)
    }

    @Test
    fun `should fail naming the plugin and the path given a presenter module that applies the domain plugin`() {
        assertFailsOnPresenter(DOMAIN_LAYER, "The domain plugin applies only to a module whose path starts with ':domain', and $PRESENTER does not.")
    }

    @Test
    fun `should fail given a module that ends in domain and starts with another segment`() {
        val project = fixture(buildFiles = mapOf(FEATURE_DOMAIN to DOMAIN_LAYER.buildFile("")))

        val build = project.runner("$FEATURE_DOMAIN:help").buildAndFail()

        assertTrue(
            "Expected the first segment message, got:\n${build.output}",
            build.output.contains("The domain plugin applies only to a module whose path starts with ':domain', and $FEATURE_DOMAIN does not."),
        )
    }

    @Test
    fun `should reuse the configuration cache given a second run of a domain module`() {
        assertConfigurationCache(DOMAIN_LAYER)
    }

    @Test
    fun `should add each path of the properties and each bundle given an api module`() {
        assertDefaults(API_LAYER)
    }

    @Test
    fun `should keep the dependencies of the module given an api module that adds its own`() {
        assertOwnDependencies(API_LAYER)
    }

    @Test
    fun `should apply neither metro nor the android target given an api module`() {
        assertPlatform(API_LAYER)
    }

    @Test
    fun `should fail naming the plugin and the path given a presenter module that applies the api plugin`() {
        assertFailsOnPresenter(API_LAYER, "The api plugin applies only to a module whose path ends in ':api', and $PRESENTER does not.")
    }

    @Test
    fun `should reuse the configuration cache given a second run of an api module`() {
        assertConfigurationCache(API_LAYER)
    }

    @Test
    fun `should add each path of the properties and each bundle given an implementation module`() {
        assertDefaults(IMPLEMENTATION_LAYER)
    }

    @Test
    fun `should keep the dependencies of the module given an implementation module that adds its own`() {
        assertOwnDependencies(IMPLEMENTATION_LAYER)
    }

    @Test
    fun `should apply metro and the android target given an implementation module`() {
        assertPlatform(IMPLEMENTATION_LAYER)
    }

    @Test
    fun `should fail naming the plugin and the path given a presenter module that applies the implementation plugin`() {
        assertFailsOnPresenter(
            IMPLEMENTATION_LAYER,
            "The implementation plugin applies only to a module whose path ends in ':implementation', and $PRESENTER does not.",
        )
    }

    @Test
    fun `should add the sibling api to commonMainApi given an implementation module with an api folder next to it`() {
        val project = fixture(buildFiles = mapOf(FOO_IMPLEMENTATION to IMPLEMENTATION_LAYER.buildFile("")))
        project.removeBundles()

        val build = project.runner("$FOO_IMPLEMENTATION:declaredDependencies").build()

        assertEquals(expected(IMPLEMENTATION_LAYER.setup, "commonMainApi:project $FOO_API"), declared(build))
    }

    @Test
    fun `should add no sibling api given an implementation module with no api folder next to it`() {
        val project = fixture(buildFiles = mapOf(BAR_IMPLEMENTATION to IMPLEMENTATION_LAYER.buildFile("")))
        project.removeBundles()

        val build = project.runner("$BAR_IMPLEMENTATION:declaredDependencies").build()

        assertEquals(expected(IMPLEMENTATION_LAYER.setup), declared(build))
    }

    @Test
    fun `should reuse the configuration cache given a second run of an implementation module`() {
        assertConfigurationCache(IMPLEMENTATION_LAYER)
    }

    @Test
    fun `should add each path of the properties and each bundle given a testing module`() {
        assertDefaults(TESTING_LAYER)
    }

    @Test
    fun `should keep the dependencies of the module given a testing module that adds its own`() {
        assertOwnDependencies(TESTING_LAYER)
    }

    @Test
    fun `should apply neither metro nor the android target given a testing module`() {
        assertPlatform(TESTING_LAYER)
    }

    @Test
    fun `should fail naming the plugin and the path given a presenter module that applies the testing plugin`() {
        assertFailsOnPresenter(TESTING_LAYER, "The testing plugin applies only to a module whose path ends in ':testing', and $PRESENTER does not.")
    }

    @Test
    fun `should add the sibling api to commonMainApi given a testing module with an api folder next to it`() {
        val project = fixture(buildFiles = mapOf(FOO_TESTING to TESTING_LAYER.buildFile("")))
        project.removeBundles()

        val build = project.runner("$FOO_TESTING:declaredDependencies").build()

        assertEquals(expected(TESTING_LAYER.setup, "commonMainApi:project $FOO_API"), declared(build))
    }

    @Test
    fun `should add no sibling api given a testing module with no api folder next to it`() {
        val project = fixture(buildFiles = mapOf(BAR_TESTING to TESTING_LAYER.buildFile("")))
        project.removeBundles()

        val build = project.runner("$BAR_TESTING:declaredDependencies").build()

        assertEquals(expected(TESTING_LAYER.setup), declared(build))
    }

    @Test
    fun `should reuse the configuration cache given a second run of a testing module`() {
        assertConfigurationCache(TESTING_LAYER)
    }

    private fun assertDefaults(layer: Layer) {
        val project = fixture(buildFiles = mapOf(layer.path to layer.buildFile("")))

        val build = project.runner(
            layer.task,
            "-Pscaffold.${layer.type}.api=:navigation:api,:core:base",
            "-Pscaffold.${layer.type}.implementation=:core:extra",
            "-Pscaffold.${layer.type}.test=:core:base",
        ).build()

        assertEquals(
            expected(
                layer.setup,
                "commonMainApi:project :navigation:api",
                "commonMainApi:project :core:base",
                "commonMainApi:com.example.fixture:${layer.library}-api-library",
                "commonMainImplementation:project :core:extra",
                "commonMainImplementation:com.example.fixture:${layer.library}-implementation-library",
                "commonTestImplementation:project :core:base",
                "commonTestImplementation:com.example.fixture:${layer.library}-test-library",
            ),
            declared(build),
        )
    }

    private fun assertOwnDependencies(layer: Layer) {
        val project = fixture(
            buildFiles = mapOf(
                layer.path to layer.buildFile(
                    """
                    dependencies {
                        add("commonMainImplementation", project(":core:extra"))
                        add("commonMainApi", project(":navigation:api"))
                    }
                    """.trimIndent(),
                ),
            ),
        )

        val build = project.runner(layer.task, "-Pscaffold.${layer.type}.api=:navigation:api,:core:base").build()

        val declared = declared(build)
        assertTrue(declared.contains("commonMainImplementation:project :core:extra"))
        assertTrue(declared.contains("commonMainApi:project :core:base"))
        assertTrue(declared.contains("commonMainApi:project :navigation:api"))
        assertTrue(declared.contains("commonMainApi:com.example.fixture:${layer.library}-api-library"))
    }

    private fun assertPlatform(layer: Layer) {
        val project = fixture(
            buildFiles = mapOf(
                layer.path to layer.buildFile(
                    """
                    tasks.register("platformApplied") {
                        val android = plugins.hasPlugin("com.android.kotlin.multiplatform.library")
                        val metro = plugins.hasPlugin("dev.zacsweers.metro")
                        val kotlinMultiplatform = plugins.hasPlugin("org.jetbrains.kotlin.multiplatform")
                        val suiteMultiplatform = plugins.hasPlugin("io.github.thomaskioko.gradle.plugins.multiplatform")
                        doLast {
                            println(
                                "platform:kotlinMultiplatform=${'$'}kotlinMultiplatform:suiteMultiplatform=${'$'}suiteMultiplatform" +
                                    ":android=${'$'}android:metro=${'$'}metro",
                            )
                        }
                    }
                    """.trimIndent(),
                ),
            ),
        )

        val build = project.runner("${layer.path}:platformApplied", layer.task).build()

        assertTrue(
            "Expected ${layer.expectedPlatform}, got:\n${build.output}",
            build.output.contains(layer.expectedPlatform),
        )
    }

    private fun assertFailsOnPresenter(layer: Layer, message: String) {
        val project = fixture(buildFiles = mapOf(PRESENTER to layer.buildFile("")))

        val build = project.runner("$PRESENTER:help").buildAndFail()

        assertTrue("Expected the layer message, got:\n${build.output}", build.output.contains(message))
    }

    private fun assertConfigurationCache(layer: Layer) {
        val project = fixture(buildFiles = mapOf(layer.path to layer.buildFile("")))
        val arguments = arrayOf(layer.task, "-Pscaffold.${layer.type}.api=:navigation:api", "--configuration-cache")

        val first = project.runner(*arguments).build()
        val second = project.runner(*arguments).build()

        assertEquals(declared(first), declared(second))
        assertTrue("Expected a reused cache, got:\n${second.output}", second.output.contains("Reusing configuration cache."))
    }

    private fun simulatorApp(body: String = ""): FixtureProject {
        val project = presenterApp(body)
        File(project.rootDir, "app/build.gradle.kts").writeText(
            """
            tasks.register("linkDebugFrameworkIosSimulatorArm64") { dependsOn("$PRESENTER_TASK") }
            tasks.register("linkReleaseFrameworkIosSimulatorArm64") { dependsOn("$PRESENTER_TASK") }
            tasks.register("linkDebugFrameworkIosArm64") { dependsOn("$PRESENTER_TASK") }
            tasks.register("embedAndSignAppleFrameworkForXcode") { dependsOn("$PRESENTER_TASK") }
            """.trimIndent(),
        )
        return project
    }

    private fun presenterApp(body: String = ""): FixtureProject {
        val project = fixture(
            presenterBuildFile = presenterBuildFile(
                """
                $body
                tasks.named<Test>("jvmTest") {
                    classpath = files()
                    testClassesDirs = files()
                    dependsOn("declaredDependencies", "checkSources")
                }
                tasks.register("checkSources") {
                    val jvmOutput = layout.buildDirectory.dir("generated/ksp/jvm/jvmMain/kotlin").get().asFile
                    val androidOutput = layout.buildDirectory.dir("generated/ksp/android/androidMain/kotlin").get().asFile
                    val sources = kotlin.sourceSets.getByName("commonMain").kotlin.srcDirs
                    val includesAndroid = androidOutput in sources
                    if (jvmOutput in sources) {
                        val binding = jvmOutput.resolve("Binding.kt")
                        val commonMain = kotlin.sourceSets.getByName("commonMain")
                        val jvmMain = kotlin.sourceSets.getByName("jvmMain")
                        val inCommon = binding in commonMain.kotlin.files
                        val inJvm = binding in jvmMain.kotlin.files || binding in jvmMain.generatedKotlin.files
                        doLast { println("commonBinding:${'$'}inCommon jvmBinding:${'$'}inJvm") }
                    }
                    doLast { println("androidSources:${'$'}includesAndroid") }
                }
                """.trimIndent(),
            ),
        )
        File(project.rootDir, "settings.gradle.kts").appendText("\ninclude(\":app\")\n")
        val app = File(project.rootDir, "app").apply { mkdirs() }
        File(app, "build.gradle.kts").writeText(
            """tasks.register("assembleDebug") { dependsOn("$PRESENTER_TASK", "$PRESENTER:checkSources") }""",
        )
        return project
    }

    private fun fixture(
        navBody: String = "",
        presenterBuildFile: String = JVM_BUILD_FILE,
        uiBuildFile: String = JVM_BUILD_FILE,
        buildFiles: Map<String, String> = emptyMap(),
    ): FixtureProject {
        val project = Fixtures.extract("module-types", tempFolder.newFolder("project"))
        ALL_MODULES.forEach { path ->
            val directory = File(project.rootDir, path.removePrefix(":").replace(":", "/"))
            directory.mkdirs()
            File(directory, "build.gradle.kts").writeText(
                buildFiles[path] ?: when (path) {
                    NAV -> navBuildFile(navBody)
                    PRESENTER -> presenterBuildFile
                    UI -> uiBuildFile
                    else -> JVM_BUILD_FILE
                },
            )
        }
        return project
    }

    private fun FixtureProject.removeBundles() {
        val catalog = File(rootDir, "gradle/libs.versions.toml")
        catalog.writeText(catalog.readText().substringBefore("[bundles]"))
    }

    private fun navBuildFile(body: String): String = typeBuildFile("nav", KMP_CONFIGURATIONS, body)

    private fun presenterBuildFile(body: String): String = typeBuildFile("presenter", PRESENTER_CONFIGURATIONS, body)

    private fun uiBuildFile(body: String): String = typeBuildFile("ui", UI_CONFIGURATIONS, body)

    private fun Layer.buildFile(body: String): String = typeBuildFile(type, KMP_CONFIGURATIONS, body)

    private fun typeBuildFile(type: String, configurations: List<String>, body: String): String = """
        import org.gradle.api.artifacts.ProjectDependency

        plugins {
            id("io.github.thomaskioko.gradle.plugins.$type")
        }

        $body

        tasks.register("declaredDependencies") {
            val declared = listOf(${configurations.joinToString { "\"$it\"" }}).flatMap { name ->
                configurations.getByName(name).dependencies.map { dependency ->
                    val coordinates = if (dependency is ProjectDependency) "project ${'$'}{dependency.path}" else "${'$'}{dependency.group}:${'$'}{dependency.name}"
                    "declared:${'$'}name:${'$'}coordinates"
                }
            }
            doLast { declared.forEach { println(it) } }
        }
    """.trimIndent() + "\n"

    private fun declared(build: BuildResult): List<String> =
        build.output.lines()
            .filter { it.startsWith("declared:") }
            .map { it.removePrefix("declared:") }
            .distinct()
            .sorted()

    private fun expected(setup: List<String>, vararg lines: String): List<String> = (setup + lines).sorted()

    private class Layer(
        val type: String,
        val path: String,
        val library: String,
        val setup: List<String>,
        val expectedPlatform: String,
    ) {
        val task = "$path:declaredDependencies"
    }

    private companion object {
        const val NAV = ":features:home:nav"
        const val PRESENTER = ":features:x:presenter"
        const val SERIALIZATION_CORE = ":org.jetbrains.kotlinx:kotlinx-serialization-core"
        const val METRO_RUNTIME = ":dev.zacsweers.metro:runtime"
        const val CODEGEN_ANNOTATIONS = ":com.example.codegen:annotations"
        const val SIMULATOR_LINK = ":app:linkDebugFrameworkIosSimulatorArm64"
        const val ENABLE_IOS = "-Papp.enableIos=true"
        const val SIMULATOR_CODEGEN = "-Papp.iosSimulatorCodegen=true"
        const val LINUX_CODEGEN = "-Papp.linuxTestJvmCodegen=true"
        const val CODEGEN_PROCESSOR = ":com.example.codegen:processor"
        const val UI = ":features:home:ui"
        const val NAV_TASK = "$NAV:declaredDependencies"
        const val PRESENTER_TASK = "$PRESENTER:declaredDependencies"
        const val UI_TASK = "$UI:declaredDependencies"
        const val DOMAIN = ":domain:foo"
        const val FEATURE_DOMAIN = ":features:home:domain"
        const val FOO_API = ":data:foo:api"
        const val FOO_IMPLEMENTATION = ":data:foo:implementation"
        const val FOO_TESTING = ":data:foo:testing"
        const val BAR_IMPLEMENTATION = ":data:bar:implementation"
        const val BAR_TESTING = ":data:bar:testing"
        val KMP_CONFIGURATIONS = listOf("commonMainApi", "commonMainImplementation", "commonTestImplementation")
        val PRESENTER_CONFIGURATIONS = KMP_CONFIGURATIONS + listOf("kspCommonMainMetadata", "kspAndroid", "kspJvm", "kspIosSimulatorArm64", "ksp")
        val UI_CONFIGURATIONS = listOf("api", "implementation", "testImplementation", "testRuntimeOnly", "ksp")
        val NAV_SETUP = listOf("commonMainImplementation$SERIALIZATION_CORE")
        val PRESENTER_SETUP = listOf(
            "commonMainImplementation$METRO_RUNTIME",
            "commonMainImplementation$CODEGEN_ANNOTATIONS",
            "kspCommonMainMetadata$CODEGEN_PROCESSOR",
        )
        val UI_SETUP = listOf(
            "api:org.jetbrains.kotlin:kotlin-stdlib",
            "implementation$METRO_RUNTIME",
            "implementation$CODEGEN_ANNOTATIONS",
            "ksp$CODEGEN_PROCESSOR",
            "testImplementation:androidx.compose.ui:ui-test-junit4",
            "testImplementation:org.robolectric:robolectric",
            "testRuntimeOnly:io.github.takahirom.roborazzi:roborazzi",
        )
        val DOMAIN_LAYER = Layer(
            "domain",
            DOMAIN,
            "domain",
            listOf("commonMainImplementation$METRO_RUNTIME"),
            "platform:kotlinMultiplatform=true:suiteMultiplatform=true:android=true:metro=true",
        )
        val API_LAYER = Layer("api", FOO_API, "api-module", emptyList(), "platform:kotlinMultiplatform=true:suiteMultiplatform=true:android=false:metro=false")
        val IMPLEMENTATION_LAYER = Layer(
            "implementation",
            BAR_IMPLEMENTATION,
            "implementation-module",
            listOf("commonMainImplementation$METRO_RUNTIME"),
            "platform:kotlinMultiplatform=true:suiteMultiplatform=true:android=true:metro=true",
        )
        val TESTING_LAYER = Layer("testing", BAR_TESTING, "testing-module", emptyList(), "platform:kotlinMultiplatform=true:suiteMultiplatform=true:android=false:metro=false")
        const val JVM_BUILD_FILE = "plugins {\n    id(\"io.github.thomaskioko.gradle.plugins.jvm\")\n}\n"
        val ALL_MODULES = listOf(
            NAV, PRESENTER, UI, ":navigation:api", ":core:base", ":core:extra",
            DOMAIN, FEATURE_DOMAIN, FOO_API, FOO_IMPLEMENTATION, FOO_TESTING, BAR_IMPLEMENTATION, BAR_TESTING,
        )
    }
}
