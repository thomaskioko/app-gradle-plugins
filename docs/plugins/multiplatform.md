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
| `addIosTargetsWithXcFramework(frameworkName)`<br>`addIosTargetsWithXcFramework(frameworkName, configure)`<br>`addIosTargetsWithXcFramework(frameworkName, includeX64)`<br>`addIosTargetsWithXcFramework(frameworkName, includeX64, configure)`<br>`addIosTargetsWithXcFramework(frameworkName, includeX64, useNativeCache, configure)` | The same, bundled into one static XCFramework. `configure` receives the target as `this` and the framework as its parameter. See [Kotlin/Native compiler caches](#kotlinnative-compiler-caches) |
| `configureNativeTargets()`<br>`configureNativeTargets(bundleId)`<br>`configureNativeTargets(bundleId, configure)` | Applies shared compiler and linker options to every native target. The bundle ID is the package name from `package.name` unless you pass it |
| `allowExport(module, reason)` | Lets the XCFramework export a project module that is not a `presenter`, `nav` or `api` module. See [Framework exports](#framework-exports) |

## Kotlin/Native compiler caches

By default the plugin disables the Kotlin/Native compiler cache for static frameworks when
Kotlin provides a matching workaround. Linking two cached debug frameworks into one executable
can cause duplicate symbols or load the Kotlin runtime twice. See
[KT-42254](https://youtrack.jetbrains.com/issue/KT-42254).

If the app links a single Kotlin framework, you can keep Kotlin's cache defaults for its debug
simulator binary. The selector runs for each binary before the configuration block. This example
selects only the ARM64 simulator in debug builds. The second argument leaves the Intel simulator
target off.

```kotlin
scaffold {
    addIosTargetsWithXcFramework(
        "Shared",
        false,
        { it.target.name == "iosSimulatorArm64" && it.buildType.name == "DEBUG" },
    ) { framework ->
        // Keep your existing framework exports here.
    }
}
```

The selector leaves the workaround in place for every other binary. Check the final app and
test executables in Xcode before opting in. A successful framework build alone cannot catch
missing symbols at the Swift link. This setting is independent of the Gradle build cache.

## SwiftUI previews

Xcode builds the SwiftUI previews of a Swift package in a products folder of their own. When
Xcode builds the framework of the `iosSimulatorArm64` target alone, `addIosTargetsWithXcFramework`
also links the framework in that folder and copies its resource bundles there, so the previews of
a package can use the Kotlin code. Builds for a device, a release archive or an Intel simulator
do not change.

Xcode names its derived data folder after the project or workspace, such as `my-app-abcdef`, and
the plugin uses the part before the last `-` as the scheme name. With a folder name that has no
`-`, it reads the `SCHEME_NAME` variable. When it finds no scheme name, or the framework is
outside `Build/Products`, it logs a warning and links nothing.

## Framework exports

`addIosTargetsWithXcFramework` registers the `checkFrameworkExports` task, and `check` depends on
it. Kotlin/Native writes each public declaration of an exported module into the framework header,
so the task keeps the `export()` list to the modules that Swift needs.

The task fails when the framework exports a project module whose last path segment is not
`presenter`, `nav` or `api`. To fix it, export the `presenter`, `nav` or `api` module that Swift
needs instead, or allow the module with `allowExport(module, reason)`:

```kotlin
scaffold {
    addIosTargetsWithXcFramework("Shared") { framework ->
        framework.export(projects.features.home.presenter)
        framework.export(projects.core.testTags)
    }
    allowExport(projects.core.testTags, "Swift UI tests read the test tags")
}
```

- `allowExport` takes the same type-safe project accessor as the `export()` line, so the
  settings need `enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")`.
- A reason with no visible character fails the build. A visible character is a letter, mark,
  number, punctuation mark or symbol. Spaces, control characters, format characters, characters
  that Unicode marks as default ignorable (such as U+3164 and U+200B), U+2800 and unassigned
  code points are not visible.
- The task prints each allowed module and its reason on every run, so each one stays in view.
- The task fails when an allowed module is not exported, so remove the `allowExport` call
  together with its `export()` line.
- `allowExport` registers the task too, so `check` fails when no framework of the module
  exports the allowed module, also in a module with no XCFramework.
- The task reads the resolved graph of each framework export configuration, not only the
  `export()` lines. With `transitiveExport = true`, it also checks each project module that an
  exported module brings in.
- Library exports, such as `framework.export(libs.decompose)`, are not checked.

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
