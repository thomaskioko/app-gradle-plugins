# Module types

A module type plugin sets up a module of one type with one plugin id. It checks the module path,
applies the platform plugin of the type, calls the `scaffold {}` methods of the type, and adds the
dependencies that your project names for the type. The module then writes only what is its own.

| Plugin | Identifier | Apply it |
|---|---|---|
| [Nav](#nav) | `io.github.thomaskioko.gradle.plugins.nav` | On a module whose path ends in `:nav` |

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

## Layer check

The plugin reads only the path of the module. A module of another layer fails when you apply the
plugin, before the plugin applies anything else:

```text
The nav plugin applies only to a module whose path ends in ':nav', and :features:home:presenter does not.
```

To fix it, apply the plugin of the layer that the path names, or rename the module.

## Defaults

The plugin names no module and no library. Your project gives the defaults, in Gradle properties
and in the `libs` version catalog. Each type reads three scopes:

| Scope | Gradle property | Catalog bundle | Configuration |
|---|---|---|---|
| api | `scaffold.nav.api` | `scaffold-nav-api` | `commonMainApi` |
| implementation | `scaffold.nav.implementation` | `scaffold-nav-implementation` | `commonMainImplementation` |
| test | `scaffold.nav.test` | `scaffold-nav-test` | `commonTestImplementation` |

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

The plugin does not hide a default from the unused dependency check. When `buildHealth` reports a
default that a module does not use, remove the default from the property or the bundle, and let
the modules that use it declare it.
