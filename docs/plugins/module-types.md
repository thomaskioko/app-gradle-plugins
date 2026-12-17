# Module types

A module type plugin sets up a module of one type with one plugin id. It checks the module path,
applies the platform plugin of the type, calls the `scaffold {}` methods of the type, and adds the
dependencies that your project names for the type. The module then writes only what is its own.

| Plugin | Identifier | Apply it |
|---|---|---|
| [Nav](#nav) | `io.github.thomaskioko.gradle.plugins.nav` | On a module whose path ends in `:nav` |
| [Presenter](#presenter) | `io.github.thomaskioko.gradle.plugins.presenter` | On a module whose path ends in `:presenter` |
| [Ui](#ui) | `io.github.thomaskioko.gradle.plugins.ui` | On a module whose path ends in `:ui` |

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

The module keeps its own `scaffold {}` calls and its own `dependencies {}` block. The plugin
removes nothing that a module declares.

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

## Layer check

The plugin reads only the path of the module. A module of another layer fails when you apply the
plugin, before the plugin applies anything else:

```text
The nav plugin applies only to a module whose path ends in ':nav', and :features:home:presenter does not.
```

The same check runs in the presenter and ui plugins. To fix it, apply the plugin of the layer that
the path names, or rename the module.

## Defaults

The plugin names no module and no library. Your project gives the defaults, in Gradle properties
and in the `libs` version catalog. Each type reads three scopes, and the configuration depends on
the platform plugin of the type:

| Scope | Gradle property | Catalog bundle | Configuration of a nav or presenter module | Configuration of a ui module |
|---|---|---|---|---|
| api | `scaffold.{type}.api` | `scaffold-{type}-api` | `commonMainApi` | `api` |
| implementation | `scaffold.{type}.implementation` | `scaffold-{type}-implementation` | `commonMainImplementation` | `implementation` |
| test | `scaffold.{type}.test` | `scaffold-{type}-test` | `commonTestImplementation` | `testImplementation` |

`{type}` is `nav`, `presenter` or `ui`. For a presenter module, `scaffold.presenter.api` holds the
project paths that go to `commonMainApi`.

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

The nav and presenter plugins do not hide a default from the unused dependency check. When
`buildHealth` reports a default that a module does not use, remove the default from the property
or the bundle, and let the modules that use it declare it. The ui plugin hides its
`implementation` and `test` defaults. See [Ui](#ui).
