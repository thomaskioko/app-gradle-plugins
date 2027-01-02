# Module types

A module type plugin sets up a module of one type with one plugin id. It checks the module path,
applies the platform plugin of the type, calls the `scaffold {}` methods of the type, and adds the
dependencies that your project names for the type. The module then writes only what is its own.

| Plugin | Identifier | Apply it |
|---|---|---|
| [Nav](#nav) | `io.github.thomaskioko.gradle.plugins.nav` | On a module whose path ends in `:nav` |
| [Presenter](#presenter) | `io.github.thomaskioko.gradle.plugins.presenter` | On a module whose path ends in `:presenter` |
| [Ui](#ui) | `io.github.thomaskioko.gradle.plugins.ui` | On a module whose path ends in `:ui` |
| [Domain](#domain) | `io.github.thomaskioko.gradle.plugins.domain` | On a module whose path starts with `:domain` |
| [Api](#api) | `io.github.thomaskioko.gradle.plugins.api` | On a module whose path ends in `:api` |
| [Implementation](#implementation) | `io.github.thomaskioko.gradle.plugins.implementation` | On a module whose path ends in `:implementation` |
| [Testing](#testing) | `io.github.thomaskioko.gradle.plugins.testing` | On a module whose path ends in `:testing` |

## Nav

```kotlin
plugins {
    id("io.github.thomaskioko.gradle.plugins.nav")
}
```

The plugin does four things, in this order:

1. Fails when the path of the module does not end in `:nav`. See [Layer check](#layer-check).
2. Applies the [Multiplatform](multiplatform.md) plugin.
3. Calls `scaffold { useSerialization() }`. The root project must declare the Kotlin serialization
   plugin with `apply false`, and the catalog must have a `kotlin-serialization-core` library. See
   [Kotlin serialization](../install.md#kotlin-serialization).
4. Adds the [defaults](#defaults) that your project names.

The module keeps its own `scaffold {}` calls and its own `dependencies {}` block. The plugin
removes nothing that a module declares.

## Presenter

```kotlin
plugins {
    id("io.github.thomaskioko.gradle.plugins.presenter")
}
```

The plugin does four things, in this order:

1. Fails when the path of the module does not end in `:presenter`. See [Layer check](#layer-check).
2. Applies the [Multiplatform](multiplatform.md) plugin.
3. Calls `scaffold { useCodegen() }`. That applies Metro and KSP, so the root project must declare
   the Metro plugin with `apply false`, and the catalog must have the `metro-runtime`,
   `codegen-annotations` and `codegen-processor` libraries. See [Base](base.md).
4. Adds the [defaults](#defaults) that your project names, to `commonMainApi`,
   `commonMainImplementation` and `commonTestImplementation`.

With `app.debugOnly=true` and `app.enableIos=false`, KSP can generate presenter bindings for
a single target. Request one task at a time.

| Task | Target |
| --- | --- |
| `:app:assembleDebug` | Android |
| A presenter JVM test such as `:features:discover:presenter:jvmTest` | JVM |

This skips Kotlin metadata work for navigation in the requested presenter and the presenters
it depends on. The plugin makes the generated bindings available to shared code in `commonMain`.

IDE sync, aggregate tasks such as `jvmTest` and commands that request multiple tasks use the
shared processor. A presenter that declares another processor for the target, in `ksp` or in
`kspCommonMainMetadata` also keeps shared navigation generation, so the files of that
processor stay in their own source set.

The module keeps its own `scaffold {}` calls and its own `dependencies {}` block. The plugin
removes nothing that a module declares.

### Debug simulator frameworks

By default, iOS builds generate navigation bindings from shared metadata. To skip the metadata
compilations that navigation needs, opt in when linking a single ARM64 simulator debug framework.
Use the path of your framework module.

```bash
./gradlew :shared:linkDebugFrameworkIosSimulatorArm64 -Papp.enableIos=true -Papp.iosSimulatorCodegen=true
```

For `:shared:embedAndSignAppleFrameworkForXcode`, use the same flags. Xcode must set
`PLATFORM_NAME=iphonesimulator`, `ARCHS=arm64`, `CONFIGURATION=Debug` and a simulator SDK
such as `SDK_NAME=iphonesimulator26.0`. Device, Catalyst, release and multi-architecture
builds keep shared generation. Request the framework on its own.

The simulator processor reads only `commonMain` sources. A presenter keeps shared navigation
generation if it has another processor in `kspIosSimulatorArm64`, `kspCommonMainMetadata` or `ksp`.

### Linux tests

By default, `linuxTest` uses shared navigation generation. For a clean CI job, opt in to JVM
generation for this command only. Leave `app.enableIos` off and set `app.debugOnly=false`.

```bash
./gradlew linuxTest -Papp.debugOnly=false -Papp.linuxTestJvmCodegen=true
```

The JVM processor reads only `commonMain` sources. Both JVM and Android compile the resulting
bindings. This skips the native metadata work that shared navigation generation requires.
If the module declares another processor in `kspCommonMainMetadata`, the Linux job keeps
shared navigation generation so that processor can still supply its own bindings.
The same command works locally. Switching between this command and a mixed request can make
Gradle rerun tests or restore their previous results. Leave the flag out of `gradle.properties`
to keep other builds on the default path.

## Ui

```kotlin
plugins {
    id("io.github.thomaskioko.gradle.plugins.ui")
}
```

The plugin does five things, in this order:

1. Fails when the path of the module does not end in `:ui`. See [Layer check](#layer-check).
2. Applies the [Android](android.md) plugin. A ui module is an Android library, not a
   Multiplatform module.
3. Calls `scaffold { useCodegen() }` and `scaffold { android { useCompose(); useRoborazzi() } }`.
   The catalog needs the `metro-runtime`, `codegen-annotations`, `codegen-processor`,
   `androidx-compose-ui-test`, `robolectric` and `roborazzi` libraries. The root project must
   declare the Metro and Roborazzi plugins with `apply false`. See [Android](android.md).
4. Adds the [defaults](#defaults) that your project names, to `api`, `implementation` and
   `testImplementation`.
5. Keeps the `implementation` and `test` defaults, and Robolectric, out of the unused and the
   runtime-only advice of `buildHealth`. Some ui modules use no test tags, no previews or no
   tests, and they need no list of their own. Each exclusion applies to the whole module, so an
   `api` default is still checked only when it is neither Robolectric nor an `implementation` or
   `test` default.

The module keeps its own `scaffold {}` calls and its own `dependencies {}` block. The plugin
removes nothing that a module declares.

## Domain

```kotlin
plugins {
    id("io.github.thomaskioko.gradle.plugins.domain")
}
```

The plugin does four things, in this order:

1. Fails when the first segment of the path of the module is not `domain`. A path such as
   `:domain:show:details` passes, and `:features:home:domain` fails. See [Layer check](#layer-check).
2. Applies the [Multiplatform](multiplatform.md) plugin.
3. Calls `scaffold { useMetro() }`. The root project must declare the Metro plugin with
   `apply false`, and the catalog must have a `metro-runtime` library. See [Base](base.md).
4. Adds the [defaults](#defaults) that your project names, to `commonMainApi`,
   `commonMainImplementation` and `commonTestImplementation`.

The module keeps its own `scaffold {}` calls and its own `dependencies {}` block. The plugin
removes nothing that a module declares.

## Api

```kotlin
plugins {
    id("io.github.thomaskioko.gradle.plugins.api")
}
```

The plugin does three things, in this order:

1. Fails when the path of the module does not end in `:api`. See [Layer check](#layer-check).
2. Applies the [Multiplatform](multiplatform.md) plugin without its Android target. The module
   builds the JVM and the iOS targets, and the Android library plugin is not applied. The module
   still applies the multiplatform plugin, so `withPlugin` on its id fires and the module graph
   draws the module as multiplatform.
3. Adds the [defaults](#defaults) that your project names, to `commonMainApi`,
   `commonMainImplementation` and `commonTestImplementation`.

A module that has an Android target can still depend on an api module. A functional test builds a
module with an Android target on top of a module with only a JVM and iOS targets: Gradle resolves
the JVM jar of the dependency on the Android compile classpath, and the Kotlin code of the
dependent module compiles against it.

A module that needs its own Android target, for example because it has Android resources, applies
the [Multiplatform](multiplatform.md) plugin instead.

The module keeps its own `scaffold {}` calls and its own `dependencies {}` block. The plugin
removes nothing that a module declares.

## Implementation

```kotlin
plugins {
    id("io.github.thomaskioko.gradle.plugins.implementation")
}
```

The plugin does five things, in this order:

1. Fails when the path of the module does not end in `:implementation`. See
   [Layer check](#layer-check).
2. Applies the [Multiplatform](multiplatform.md) plugin.
3. Calls `scaffold { useMetro() }`. The root project must declare the Metro plugin with
   `apply false`, and the catalog must have a `metro-runtime` library. See [Base](base.md).
4. Adds the [defaults](#defaults) that your project names, to `commonMainApi`,
   `commonMainImplementation` and `commonTestImplementation`.
5. Adds the [sibling api module](#sibling-api-module) to `commonMainApi`, when it exists.

The module keeps its own `scaffold {}` calls and its own `dependencies {}` block. The plugin
removes nothing that a module declares.

## Testing

```kotlin
plugins {
    id("io.github.thomaskioko.gradle.plugins.testing")
}
```

The plugin does four things, in this order:

1. Fails when the path of the module does not end in `:testing`. See [Layer check](#layer-check).
2. Applies the [Multiplatform](multiplatform.md) plugin without its Android target, as the
   [Api](#api) plugin does.
3. Adds the [defaults](#defaults) that your project names, to `commonMainApi`,
   `commonMainImplementation` and `commonTestImplementation`.
4. Adds the [sibling api module](#sibling-api-module) to `commonMainApi`, when it exists.

The module keeps its own `scaffold {}` calls and its own `dependencies {}` block. The plugin
removes nothing that a module declares.

## Sibling api module

The implementation and testing plugins give a module the `api` module of the same feature. They
check one file, `../api/build.gradle.kts`, which is the build file of the folder next to the module
folder. No other project is read. This layout gets the dependency:

```text
data/show/
├── api/build.gradle.kts
├── implementation/build.gradle.kts
└── testing/build.gradle.kts
```

For `:data:show:implementation` and `:data:show:testing`, the plugin adds `:data:show:api` to
`commonMainApi`. The project path of the sibling is the path of the module with its last segment
replaced by `api`, so the folders must match the project paths. A module with no `api/` folder next to
it gets nothing, and declares what it needs.

## Layer check

The plugin reads only the path of the module. A module of another layer fails when you apply the
plugin, before the plugin applies anything else:

```text
The nav plugin applies only to a module whose path ends in ':nav', and :features:home:presenter does not.
```

The same check runs in every plugin of this page. The domain plugin checks the first segment of the
path, and the others check the last segment:

```text
The domain plugin applies only to a module whose path starts with ':domain', and :features:home:domain does not.
```

To fix it, apply the plugin of the layer that the path names, or rename the module.

## Defaults

The plugin names no module and no library. Your project gives the defaults, in Gradle properties
and in the `libs` version catalog. Each type reads three scopes, and the configuration depends on
the platform plugin of the type:

| Scope | Gradle property | Catalog bundle | Configuration of a Multiplatform module | Configuration of a ui module |
|---|---|---|---|---|
| api | `scaffold.{type}.api` | `scaffold-{type}-api` | `commonMainApi` | `api` |
| implementation | `scaffold.{type}.implementation` | `scaffold-{type}-implementation` | `commonMainImplementation` | `implementation` |
| test | `scaffold.{type}.test` | `scaffold-{type}-test` | `commonTestImplementation` | `testImplementation` |

`{type}` is `nav`, `presenter`, `ui`, `domain`, `api`, `implementation` or `testing`. A ui module is the
only Android module. For a presenter module, `scaffold.presenter.api` holds the project paths that go
to `commonMainApi`.

A property holds project paths, separated by commas:

```properties
scaffold.nav.api=:navigation:api
```

```toml
[bundles]
scaffold-nav-implementation = ["kotlinx-datetime"]
```

- Each entry must start with `:`. An entry such as `navigation:api` fails the build with
  `scaffold.nav.api entry 'navigation:api' must be a project path that starts with ':'`.
- Spaces around an entry are removed, and empty entries are skipped. A blank value adds nothing.
- Only the entry that equals the path of the module itself is skipped. With
  `scaffold.nav.api=:features:home:nav,:navigation:api`, the `:features:home:nav` module gets
  `:navigation:api` and never depends on itself.
- A property or a bundle that you leave out adds nothing.
- A path that names no project does not fail the configuration of the module. It fails when Gradle
  reads the dependencies of the module, for example when it resolves them, with the error of Gradle:
  `Project with path ':missing' could not be found`.

A name is a contract. Renaming a property or a bundle needs a new minor version of the plugins.

## Add your own settings

Write the module's own settings after the `plugins {}` block, as in any other module:

```kotlin
plugins {
    id("io.github.thomaskioko.gradle.plugins.nav")
}

scaffold {
    useMetro()
}

dependencies {
    commonMainImplementation(projects.core.base)
}
```

The plugins of this page, except ui, do not hide a default from the unused dependency check. When
`buildHealth` reports a default that a module does not use, remove the default from the property
or the bundle, and let the modules that use it declare it. The ui plugin hides its
`implementation` and `test` defaults. See [Ui](#ui).
