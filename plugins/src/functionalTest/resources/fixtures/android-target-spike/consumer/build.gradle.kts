import org.gradle.api.artifacts.type.ArtifactTypeDefinition

plugins {
    id("io.github.thomaskioko.gradle.plugins.multiplatform")
}

scaffold {
    addAndroidTarget()
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation(project(":producer"))
                implementation(project(":typed:api"))
            }
        }
    }
}

tasks.register("resolveAndroidCompileClasspath") {
    val classpath = configurations.getByName("androidCompileClasspath").incoming.files
    inputs.files(classpath)
    doLast { println("resolved:" + classpath.files.map { it.name }.filter { it.endsWith("-jvm.jar") }) }
}

tasks.register("resolveAndroidHostTestRuntimeClasspath") {
    val classpath = configurations.getByName("androidHostTestRuntimeClasspath").incoming.artifactView {
        attributes.attribute(ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE, ArtifactTypeDefinition.JAR_TYPE)
        isLenient = true
    }.files
    inputs.files(classpath)
    doLast { println("resolvedRuntime:" + classpath.files.map { it.name }.filter { it.endsWith("-jvm.jar") }) }
}
