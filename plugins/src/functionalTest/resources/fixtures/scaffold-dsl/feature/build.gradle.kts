plugins {
    id("io.github.thomaskioko.gradle.plugins.multiplatform")
}

scaffold {
    addAndroidTarget(
        true,
        false,
        false,
        {
            manifestPlaceholders(mapOf("appAuthRedirectScheme" to "fixture"))
            println("fixture-android-block")
        },
        {
            abortOnError = false
            println("fixture-lint-block")
        },
    )
    addIosTargetsWithXcFramework("Fixture") { framework ->
        framework.isStatic = true
        println("fixture-xcframework-target:${this.name}")
    }
    configureNativeTargets("com.example.fixture") {
        println("fixture-native-target:${this.name}")
    }
}
