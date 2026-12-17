# Build config

`io.github.thomaskioko.gradle.plugins.buildconfig`

This plugin generates constants that are fixed at compile time, such as an API key. It works on
any module, including a Kotlin Multiplatform one. The Android `BuildConfig` doesn't.

```kotlin
plugins {
    id("io.github.thomaskioko.gradle.plugins.buildconfig")
}

buildConfig {
    packageName.set("com.example.myapp.base")
    buildConfigField("TMDB_API_KEY")
    booleanField("IS_INTERNAL_BUILD", true)
}
```

This block is `buildConfig {}` at the top level. It isn't part of `scaffold {}`.

## Options

| Option | What it does |
|---|---|
| `packageName` | The package the generated object is written into. Required |
| `buildConfigField(name)` | Reads the value from `local.properties` or an environment variable of the same name, so a secret stays out of version control. A missing value fails only `generateBuildConfig`, so a build that does not compile the module runs without it |
| `stringField(name, value)` | A literal text constant |
| `booleanField(name, value)` | A literal true or false constant |
| `intField(name, value)` | A literal whole number constant |

The three literal helpers write into `stringFields`, `booleanFields` and `intFields`. You can also
read and set those directly, which helps if you generate constants in a loop instead of naming
them one at a time.

`buildConfigField` writes its value into `stringFields` too. To tell a secret from a literal, read
`secretFieldNames`: the names of every `buildConfigField`, with or without a value, and never a
value. A tool that exports the build model, such as a generator of Bazel files, uses it to keep
secret values out of the files it writes.

The generated file is added to `commonMain`, and every Kotlin compilation waits for it. You don't
have to order anything by hand.

Full detail in the
[API reference](../api/plugins-groovy/io/github/thomaskioko/gradle/plugins/extensions/BuildConfigExtension.html).
