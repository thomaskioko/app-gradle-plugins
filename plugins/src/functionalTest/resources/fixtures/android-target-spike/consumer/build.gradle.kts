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
