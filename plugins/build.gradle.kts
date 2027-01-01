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
import com.vanniktech.maven.publish.GradlePlugin
import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.SourcesJar
import org.gradle.api.tasks.compile.GroovyCompile
import org.gradle.api.tasks.javadoc.Groovydoc
import org.gradle.api.tasks.testing.Test
import org.gradle.plugin.devel.tasks.PluginUnderTestMetadata
import org.jetbrains.kotlin.gradle.dsl.JvmDefaultMode
import org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    id("java-gradle-plugin")
    id("groovy")
    alias(libs.plugins.android.lint)
    alias(libs.plugins.dependency.analysis)
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.publish)
    alias(libs.plugins.spotless)
}

group = property("GROUP").toString()
version = property("VERSION_NAME").toString()

val ktlintVersion = libs.versions.ktlint.get()
val licenseHeader = rootProject.file("../spotless/spotless.kt")

spotless {
    kotlin {
        ktlint(ktlintVersion).editorConfigOverride(mapOf("android" to "true"))
        target("src/**/*.kt")
        targetExclude("**/resources/**", "**/build/**")
        licenseHeaderFile(licenseHeader)
    }
    groovy {
        target("src/**/*.groovy")
        importOrder()
        removeSemicolons()
        leadingTabsToSpaces(4)
        trimTrailingWhitespace()
        endWithNewline()
        licenseHeaderFile(licenseHeader, "package ")
    }
    kotlinGradle {
        ktlint(ktlintVersion)
        target("*.kts")
        licenseHeaderFile(licenseHeader, "(import|plugins|pluginManagement|dependencyResolutionManagement)")
    }
}

tasks.named<GroovyCompile>("compileGroovy") {
    classpath += configurations.runtimeClasspath.get().filter { it.name.startsWith("kotlin-build-statistics") }
    groovyOptions.configurationScript = file("config/compile-static.groovy")
}

tasks.named<Groovydoc>("groovydoc") {
    destinationDir = rootProject.file("../docs/api/plugins-groovy")
    docTitle = "app-gradle-plugins ${project.version}"
    windowTitle = "app-gradle-plugins ${project.version}"
    isNoTimestamp = true
    isNoVersionStamp = true
    link("https://docs.gradle.org/${gradle.gradleVersion}/javadoc/", "org.gradle.")
}

tasks.withType<AbstractArchiveTask>().named { it == "emptyJavadocJar" }.configureEach {
    from(tasks.named<Groovydoc>("groovydoc"))
}

val functionalTest = sourceSets.create("functionalTest")

configurations[functionalTest.implementationConfigurationName]
    .extendsFrom(configurations.testImplementation.get())
configurations[functionalTest.runtimeOnlyConfigurationName]
    .extendsFrom(configurations.testRuntimeOnly.get())

val testLintRules =
    configurations.create("testLintRules") {
        isCanBeConsumed = false
        isCanBeResolved = true
        isTransitive = false
    }

val functionalTestTask =
    tasks.register<Test>("functionalTest") {
        description = "Runs functional tests via Gradle TestKit against the built plugin classpath."
        group = "verification"
        testClassesDirs = functionalTest.output.classesDirs
        classpath = functionalTest.runtimeClasspath
        useJUnit()
        shouldRunAfter(tasks.named("test"))
        systemProperty(
            "io.github.thomaskioko.gradle.plugins.fixtures.dir",
            file("src/functionalTest/resources/fixtures").absolutePath,
        )
        val stubBin = file("src/functionalTest/bin")
        inputs.dir(stubBin).withPropertyName("stubBin")
        environment("PATH", "${stubBin.absolutePath}${File.pathSeparator}${providers.environmentVariable("PATH").get()}")
        val lintRulesJar = files(testLintRules)
        inputs.files(lintRulesJar).withPropertyName("lintRulesJar")
        jvmArgumentProviders.add(
            CommandLineArgumentProvider {
                listOf("-Dio.github.thomaskioko.gradle.plugins.lint.rules.dir=${lintRulesJar.singleFile.parent}")
            },
        )
    }

tasks.named("check") {
    dependsOn(functionalTestTask)
}

val testPluginExtras =
    configurations.create("testPluginExtras") {
        isCanBeConsumed = false
        isCanBeResolved = true
    }

dependencies {
    testPluginExtras(libs.spotless.gradle.plugin)
    testPluginExtras(libs.metro.gradle.plugin)
    testPluginExtras(libs.baselineprofile.gradlePlugin)
    testPluginExtras(libs.roborazzi.gradle.plugin)
    testPluginExtras(libs.kotlin.serialization.gradle.plugin)
    testLintRules("${project.group}:lint-rules:${project.version}")
}

tasks.withType<PluginUnderTestMetadata>().configureEach {
    pluginClasspath.setFrom(tasks.jar, configurations.runtimeClasspath, testPluginExtras)
}

tasks {
    validatePlugins {
        enableStricterValidation = true
        failOnWarning = true
    }

    withType<KotlinCompile>().configureEach {
        compilerOptions {
            allWarningsAsErrors.set(true)
            jvmDefault.set(JvmDefaultMode.NO_COMPATIBILITY)
            freeCompilerArgs.addAll(
                "-opt-in=kotlin.RequiresOptIn",
                "-Xsam-conversions=class",
                "-Xlambdas=class",
            )
        }
    }

    jar {
        manifest {
            attributes(
                "Implementation-Title" to "app-gradle-plugins",
                "Implementation-Version" to project.version.toString(),
            )
        }
    }
}

dependencies {
    api(libs.kotlin.gradle.plugin)
    api(libs.kotlin.gradle.plugin.api)
    api(libs.android.gradle.plugin.api)

    runtimeOnly(libs.android.gradle.plugin)

    implementation(libs.compose.compiler.gradle.plugin)
    implementation(libs.dependency.analysis.gradle.plugin)
    implementation(libs.dependency.guard.gradle.plugin)
    implementation(libs.gson)
    implementation(libs.ksp.gradle)
    implementation(libs.kotlinpoet)
    implementation(libs.gradle.doctor.gradle.plugin)

    compileOnly(libs.baselineprofile.gradlePlugin)
    compileOnly(libs.firebase.crashlytics.gradle.plugin)
    compileOnly(libs.metro.gradle.plugin)
    compileOnly(libs.spotless.gradle.plugin)

    lintChecks(libs.androidx.lint.gradle)

    testImplementation(libs.junit)
    testImplementation(gradleTestKit())

    "functionalTestImplementation"(libs.junit)
}

gradlePlugin {
    testSourceSets(functionalTest)

    plugins.create("appPlugin") {
        id = "io.github.thomaskioko.gradle.plugins.app"
        implementationClass = "io.github.thomaskioko.gradle.plugins.AppPlugin"
    }

    plugins.create("androidPlugin") {
        id = "io.github.thomaskioko.gradle.plugins.android"
        implementationClass = "io.github.thomaskioko.gradle.plugins.AndroidPlugin"
    }

    plugins.create("jvmPlugin") {
        id = "io.github.thomaskioko.gradle.plugins.jvm"
        implementationClass = "io.github.thomaskioko.gradle.plugins.JvmPlugin"
    }

    plugins.create("baselineProfilePlugin") {
        id = "io.github.thomaskioko.gradle.plugins.baseline.profile"
        implementationClass = "io.github.thomaskioko.gradle.plugins.BaselineProfilePlugin"
    }

    plugins.create("commonMultiplatformPlugin") {
        id = "io.github.thomaskioko.gradle.plugins.multiplatform"
        implementationClass = "io.github.thomaskioko.gradle.plugins.KotlinMultiplatformPlugin"
    }

    plugins.create("navPlugin") {
        id = "io.github.thomaskioko.gradle.plugins.nav"
        implementationClass = "io.github.thomaskioko.gradle.plugins.types.NavPlugin"
    }

    plugins.create("presenterPlugin") {
        id = "io.github.thomaskioko.gradle.plugins.presenter"
        implementationClass = "io.github.thomaskioko.gradle.plugins.types.PresenterPlugin"
    }

    plugins.create("uiPlugin") {
        id = "io.github.thomaskioko.gradle.plugins.ui"
        implementationClass = "io.github.thomaskioko.gradle.plugins.types.UiPlugin"
    }

    plugins.create("domainPlugin") {
        id = "io.github.thomaskioko.gradle.plugins.domain"
        implementationClass = "io.github.thomaskioko.gradle.plugins.types.DomainPlugin"
    }

    plugins.create("apiPlugin") {
        id = "io.github.thomaskioko.gradle.plugins.api"
        implementationClass = "io.github.thomaskioko.gradle.plugins.types.ApiPlugin"
    }

    plugins.create("implementationPlugin") {
        id = "io.github.thomaskioko.gradle.plugins.implementation"
        implementationClass = "io.github.thomaskioko.gradle.plugins.types.ImplementationPlugin"
    }

    plugins.create("testingPlugin") {
        id = "io.github.thomaskioko.gradle.plugins.testing"
        implementationClass = "io.github.thomaskioko.gradle.plugins.types.TestingPlugin"
    }

    plugins.create("basePlugin") {
        id = "io.github.thomaskioko.gradle.plugins.base"
        implementationClass = "io.github.thomaskioko.gradle.plugins.BasePlugin"
    }

    plugins.create("rootPlugin") {
        id = "io.github.thomaskioko.gradle.plugins.root"
        implementationClass = "io.github.thomaskioko.gradle.plugins.RootPlugin"
    }

    plugins.create("spotlessPlugin") {
        id = "io.github.thomaskioko.gradle.plugins.spotless"
        implementationClass = "io.github.thomaskioko.gradle.plugins.checks.SpotlessPlugin"
    }

    plugins.create("resourceGeneratorPlugin") {
        id = "io.github.thomaskioko.gradle.plugins.resource.generator"
        implementationClass = "io.github.thomaskioko.gradle.plugins.ResourceGeneratorPlugin"
    }

    plugins.create("designTokensPlugin") {
        id = "io.github.thomaskioko.gradle.plugins.design.tokens"
        implementationClass = "io.github.thomaskioko.gradle.plugins.DesignTokensPlugin"
    }

    plugins.create("buildConfigGeneratorPlugin") {
        id = "io.github.thomaskioko.gradle.plugins.buildconfig"
        implementationClass = "io.github.thomaskioko.gradle.plugins.BuildConfigGeneratorPlugin"
    }

    plugins.create("metricsPlugin") {
        id = "io.github.thomaskioko.gradle.plugins.metrics"
        implementationClass = "io.github.thomaskioko.gradle.plugins.MetricsPlugin"
    }
}

mavenPublishing {
    configure(GradlePlugin(javadocJar = JavadocJar.Empty(), sourcesJar = SourcesJar.Sources()))
    publishToMavenCentral(automaticRelease = true)
    if (findProperty("maven.central.publish")?.toString() == "true") {
        signAllPublications()
    }

    pom {
        name.set(property("POM_NAME").toString())
        description.set(property("POM_DESCRIPTION").toString())
        inceptionYear.set(property("INCEPTION_YEAR").toString())
        url.set(property("POM_URL").toString())

        scm {
            url.set(property("POM_SCM_URL").toString())
            connection.set(property("POM_SCM_CONNECTION").toString())
            developerConnection.set(property("POM_SCM_DEV_CONNECTION").toString())
        }
    }
}

@OptIn(ExperimentalAbiValidation::class)
kotlin {
    abiValidation {
        filters {
            exclude {
                byNames.add("io.github.thomaskioko.gradle.tasks.**")
                byNames.add("io.github.thomaskioko.gradle.plugins.analysis.**")
                byNames.add("io.github.thomaskioko.gradle.plugins.graph.**")
                byNames.add("io.github.thomaskioko.gradle.plugins.setup.**")
                byNames.add("io.github.thomaskioko.gradle.plugins.utils.**")
                byNames.add("io.github.thomaskioko.gradle.plugins.properties.**")
                byNames.add("io.github.thomaskioko.gradle.plugins.extensions.InternalPluginApi")
                annotatedWith.add("io.github.thomaskioko.gradle.plugins.extensions.InternalPluginApi")
            }
        }
    }
}
