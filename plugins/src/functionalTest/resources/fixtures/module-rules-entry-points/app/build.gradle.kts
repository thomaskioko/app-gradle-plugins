plugins {
    id("io.github.thomaskioko.gradle.plugins.app")
}

dependencies {
    implementation(project(":data:shows:implementation"))
    implementation(project(":data:shows:testing"))
}
