# Base

`io.github.thomaskioko.gradle.plugins.base`

This plugin creates the `scaffold {}` block that every module configures itself through. You don't
apply it yourself. The App, Android, JVM and Multiplatform plugins apply it for you.

## Features

- Creates `scaffold {}`
- Applies Spotless with the project's formatting rules
- Applies dependency analysis to the module so it contributes to `buildHealth`
- Sets the Java toolchain and target from the version catalog
- Sets the shared Kotlin compiler options, including the unused return value check on production
  code but not on tests
- Turns on strict explicit API mode. `-Pkotlin.explicitApi=false` turns it off for one build, which
  gradle-profiler needs for `apply-abi-change-to` on a Kotlin file: the function it adds has no
  visibility modifier
- Registers the test tasks `linuxTest`, `iosTest` and `ciTest`. The App, Android, JVM and
  Multiplatform plugins attach the module's tests to them. `./gradlew linuxTest` runs the task in
  every module that has it
- Registers `graphDump` and `graphUpdate`, described under [Module graph](#module-graph)

## Options

These options are available in `scaffold {}` on any module.

| Option | What it does |
|---|---|
| `useMetro()` | Applies the Metro plugin and turns on contribution providers |
| `useKotlinInject()` | Applies the kotlin-inject and kotlin-inject-anvil compiler plugins |
| `useSerialization()` | Applies the kotlinx.serialization plugin and adds the runtime |
| `useCodegen()` | Applies KSP with the navigation code generator and its annotations |
| `useFeatureFlagCodegen()` | Applies KSP with the feature flag code generator and its annotations |
| `useDependencyGuard(vararg configurations)` | Holds the named resolvable configurations to a recorded baseline |
| `optIn(vararg classes)` | Adds compiler opt-in entries to every Kotlin compilation |
| `ignoreUnusedDependencies(vararg dependencyPaths)` | Excludes named project dependencies from the unused dependency check |
| `ignoreAll()` | Silences every dependency analysis category for this module |

## Module graph

`graphUpdate` draws every module this one depends on, directly or through another module, as a
Mermaid diagram in the module's `README.md`, between `<!--region graph-->` and
`<!--endregion-->`. It creates the file when the module has none. `graphDump` writes the same
diagram to `build/mermaid/graph.txt`. Commit the readme files, so a change to the dependency tree
shows up as a diff in review.

The diagram counts `api` and `implementation` dependencies, the `commonMain` ones included. It
leaves out modules whose path ends in `:testing`, which hold the fakes a module publishes for
tests. Every module the diagram reaches has to apply one of the suite's plugins.

## Targets

These options set the targets of a Kotlin Multiplatform module. See the
[Multiplatform](multiplatform.md) page.

| Option | What it does |
|---|---|
| `addJvmTarget()` | Adds the JVM target |
| `addIosTargets()`<br>`addIosTargets(includeX64)` | Adds `iosArm64` and `iosSimulatorArm64`, and `iosX64` when `includeX64` is `true`. It is `false` unless you pass it |
| `addIosTargetsWithXcFramework(frameworkName)`<br>`addIosTargetsWithXcFramework(frameworkName, configure)`<br>`addIosTargetsWithXcFramework(frameworkName, includeX64)`<br>`addIosTargetsWithXcFramework(frameworkName, includeX64, configure)` | The same, bundled into one static XCFramework. `configure` receives the target as `this` and the framework as its parameter |
| `allowExport(module, reason)` | Lets the XCFramework export a project module that is not a `presenter`, `nav` or `api` module, see [Framework exports](multiplatform.md#framework-exports) |
| `addAndroidTarget(...)` | Adds an Android library target, see the [Android](android.md) page |
| `configureNativeTargets()`<br>`configureNativeTargets(bundleId)`<br>`configureNativeTargets(bundleId, configure)` | Applies shared compiler and linker options to every native target. The bundle ID is the package name from `package.name` unless you pass it |
| `android { }` | Configures the Android options after `addAndroidTarget()` has registered them |

An option with optional arguments has one overload for each trailing argument you can leave out.
You pass the arguments by position. From 0.9.0 the `scaffold {}` DSL takes positional arguments
only, because the methods are no longer written in Kotlin and Kotlin does not allow named
arguments on them. A call such as `addIosTargets(includeX64 = true)` becomes
`addIosTargets(true)`.

Full detail in the
[API reference](../api/plugins-groovy/io/github/thomaskioko/gradle/plugins/extensions/BaseExtension.html).
