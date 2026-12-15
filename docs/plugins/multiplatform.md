# Multiplatform

`io.github.thomaskioko.gradle.plugins.multiplatform`

This plugin configures a Kotlin Multiplatform module. It applies the Kotlin Multiplatform plugin
and Base. Unlike the other three, it adds no targets on its own. Choosing the platforms is the
whole point of a multiplatform module, so we leave that to you.

```kotlin
plugins {
    id("io.github.thomaskioko.gradle.plugins.multiplatform")
}

scaffold {
    addJvmTarget()
    addIosTargets()
    addAndroidTarget()

    useMetro()
}
```

## Targets

| Option | What it does |
|---|---|
| `addJvmTarget()` | Adds the JVM target |
| `addIosTargets()`<br>`addIosTargets(includeX64)` | Adds `iosArm64` and `iosSimulatorArm64`, and `iosX64` when `includeX64` is `true`. It is `false` unless you pass it |
| `addIosTargetsWithXcFramework(frameworkName)`<br>`addIosTargetsWithXcFramework(frameworkName, configure)`<br>`addIosTargetsWithXcFramework(frameworkName, includeX64)`<br>`addIosTargetsWithXcFramework(frameworkName, includeX64, configure)` | The same, bundled into one static XCFramework. `configure` receives the target as `this` and the framework as its parameter |
| `configureNativeTargets()`<br>`configureNativeTargets(bundleId)`<br>`configureNativeTargets(bundleId, configure)` | Applies shared compiler and linker options to every native target. The bundle ID is the package name from `package.name` unless you pass it |

## Android target

`addAndroidTarget()` takes up to five parameters, in the order of the table below. Most modules
call it with no arguments. There is one overload for each trailing parameter you can leave out, so
you pass the parameters by position, from the first one up to the last one you need. The three
flags default to `false`, and each block defaults to an empty one.

```kotlin
scaffold {
    addAndroidTarget(true, false, false, { useCompose() }, { abortOnError = false })
}
```

| Parameter | What it does |
|---|---|
| `enableAndroidResources` | Turns on resource processing for the target |
| `withDeviceTestBuilder` | Adds the instrumentation test source set and its runner |
| `withJava` | Adds Java sources to the target |
| `configure` | The same options as the [Android](android.md) page, with the `android {}` block options as `this` |
| `lintConfiguration` | Reaches the lint settings for this target |

The `configure` block and the separate `android { }` block set the same options. Use
`android { }` when the call would otherwise get long enough to bury the target list.

Full detail in the
[API reference](../api/plugins-groovy/io/github/thomaskioko/gradle/plugins/extensions/BaseExtension.html).
