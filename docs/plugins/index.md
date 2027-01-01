# Plugins

This section describes the nineteen plugins we publish. You apply `root` once, then one plugin per
module. The rest are applied for you, or you opt into them.

| Plugin | Identifier | Apply it |
|---|---|---|
| [Root](root.md) | `io.github.thomaskioko.gradle.plugins.root` | On the root project, once |
| [App](app.md) | `io.github.thomaskioko.gradle.plugins.app` | On an Android application module |
| [Android](android.md) | `io.github.thomaskioko.gradle.plugins.android` | On an Android library module |
| [JVM](jvm.md) | `io.github.thomaskioko.gradle.plugins.jvm` | On a plain Kotlin library module |
| [Multiplatform](multiplatform.md) | `io.github.thomaskioko.gradle.plugins.multiplatform` | On a Kotlin Multiplatform module |
| [Base](base.md) | `io.github.thomaskioko.gradle.plugins.base` | Applied for you by the four above |
| [Spotless](spotless.md) | `io.github.thomaskioko.gradle.plugins.spotless` | Applied for you by Base |
| [Baseline profile](baseline-profile.md) | `io.github.thomaskioko.gradle.plugins.baseline.profile` | On a benchmark module |
| [Resource generator](resource-generator.md) | `io.github.thomaskioko.gradle.plugins.resource.generator` | On the module holding the strings |
| [Design tokens](design-tokens.md) | `io.github.thomaskioko.gradle.plugins.design.tokens` | On the module that holds `tokens.json` |
| [Build config](buildconfig.md) | `io.github.thomaskioko.gradle.plugins.buildconfig` | On a module needing compile-time constants |
| [Nav](module-types.md#nav) | `io.github.thomaskioko.gradle.plugins.nav` | On a navigation module, whose path ends in `:nav` |
| [Presenter](module-types.md#presenter) | `io.github.thomaskioko.gradle.plugins.presenter` | On a presenter module, whose path ends in `:presenter` |
| [Ui](module-types.md#ui) | `io.github.thomaskioko.gradle.plugins.ui` | On a screen module, whose path ends in `:ui` |
| [Domain](module-types.md#domain) | `io.github.thomaskioko.gradle.plugins.domain` | On a use case module, whose path starts with `:domain` |
| [Api](module-types.md#api) | `io.github.thomaskioko.gradle.plugins.api` | On an api module, whose path ends in `:api` |
| [Implementation](module-types.md#implementation) | `io.github.thomaskioko.gradle.plugins.implementation` | On an implementation module, whose path ends in `:implementation` |
| [Testing](module-types.md#testing) | `io.github.thomaskioko.gradle.plugins.testing` | On a module of fakes, whose path ends in `:testing` |
| [Metrics](metrics.md) | `io.github.thomaskioko.gradle.plugins.metrics` | On the root project, to collect metric series |

Pick exactly one of App, Android, JVM and Multiplatform per module. Each one applies Base, and
Base creates the `scaffold {}` block. A [module type plugin](module-types.md) takes the place of
Multiplatform, or of Android for the ui plugin: it applies that plugin for you. The
[design tokens plugin](design-tokens.md) takes the place of Android in the same way.

The suite's own ktlint rules are not a plugin. One property turns them on, see [Lint](lint.md).

## Scaffold DSL

`scaffold {}` is one block. Its nested blocks only appear when the matching plugin is applied.

```kotlin
scaffold {
    // always here, see the Base page
    useMetro()

    // only on an Android or Multiplatform module, see the Android page
    android {
        useCompose()
    }

    // only on an Android application module, see the App page
    app {
        applicationId("com.example.myapp")
    }

    // only on a JVM module, see the JVM page
    jvm {
        useAndroidLint()
    }
}
```
