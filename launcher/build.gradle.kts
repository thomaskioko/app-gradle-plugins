/*
 * Copyright 2027 Thomas Kioko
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
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.dependency.analysis)
    alias(libs.plugins.publish)
    alias(libs.plugins.spotless)
}

base {
    archivesName.set("launcher")
}

group = property("GROUP").toString()
version = property("VERSION_NAME").toString()

val ktlintVersion = libs.versions.ktlint.get()
val licenseHeader = rootProject.file("../spotless/spotless.kt")

spotless {
    kotlin {
        ktlint(ktlintVersion).editorConfigOverride(mapOf("android" to "true"))
        target("src/**/*.kt")
        targetExclude("**/build/**")
        licenseHeaderFile(licenseHeader)
    }
    kotlinGradle {
        ktlint(ktlintVersion)
        target("*.kts")
        licenseHeaderFile(licenseHeader, "(import|plugins|pluginManagement|dependencyResolutionManagement)")
    }
}

kotlin {
    explicitApi()
    jvmToolchain(libs.versions.java.toolchain.get().toInt())
    compilerOptions {
        allWarningsAsErrors.set(true)
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

java {
    targetCompatibility = JavaVersion.VERSION_17
    sourceCompatibility = JavaVersion.VERSION_17
}

dependencies {
    implementation(libs.clikt.core)

    testImplementation(libs.junit.jupiter.api)
    testImplementation(libs.junit.jupiter.params)
    testRuntimeOnly(libs.junit.jupiter.engine)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

val allJar =
    tasks.register<Jar>("allJar") {
        group = "build"
        description = "Assemble the jar that holds the launcher and its runtime dependencies, for java -jar."
        archiveClassifier.set("all")
        manifest {
            attributes("Main-Class" to "io.github.thomaskioko.gradle.launcher.MainKt")
        }
        from(sourceSets.main.map { it.output })
        from(configurations.runtimeClasspath.map { classpath -> classpath.map { zipTree(it) } })
        exclude("**/module-info.class")
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    }

tasks.named("assemble") {
    dependsOn(allJar)
}

publishing {
    publications.withType<MavenPublication>().configureEach {
        artifact(allJar)
    }
}

mavenPublishing {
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
