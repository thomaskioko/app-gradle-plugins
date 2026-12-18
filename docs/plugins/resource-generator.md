# Resource generator

`io.github.thomaskioko.gradle.plugins.resource.generator`

This plugin generates typed keys for your translated strings. Apply it on the module that holds
them, if that module uses Moko resources.

```kotlin
plugins {
    id("io.github.thomaskioko.gradle.plugins.resource.generator")
}
```

## Features

The plugin registers `generateMokoStrings`. The task reads the string and plural accessors Moko
generates for `commonMain`. It then writes a pair of sealed classes that name every string and
plural key. It reads the layout Moko 0.27.0 introduced, where each key is an extension property
on `MR.strings` or `MR.plurals`. So it needs Moko 0.27.0 or later.

Renaming or removing a key now gives you a compile error. Without it, you'd get a string that
silently fails to resolve at runtime.

The generated sources are added to `commonMain`. The task runs after Moko's own generation, so a
plain build produces them in the right order without extra setup.

```bash
./gradlew generateMokoStrings
```

## Swift string keys

Swift reads a string by its key, so Swift needs the keys as a type. The plugin writes them as two
enums, `StringKey` and `PluralKey`, with one case for each key that Moko makes an accessor for.
Cases are in ascending order. A key that is a Swift keyword is written in backticks.

Set the Swift file in the `resourceGenerator` block:

```kotlin
resourceGenerator {
    swiftKeysFile.set(isolated.rootProject.projectDirectory.file("ios/Packages/Kit/Sources/Kit/StringKeys.swift"))
}
```

Use `isolated.rootProject.projectDirectory` to name a file outside the module. With
[isolated projects](https://docs.gradle.org/current/userguide/isolated_projects.html) on,
`rootProject.file(...)` fails, because a module cannot call `Project.file` on another project.

The plugin registers two tasks for it:

| Task | What it does |
|------|--------------|
| `generateSwiftStringKeys` | Writes the Swift file. Run it after you change a string, and commit the result. |
| `checkSwiftStringKeys` | Fails when the file is missing or differs from what `generateSwiftStringKeys` writes. The message names the file and the task. `check` runs it. |

```bash
./gradlew generateSwiftStringKeys
./gradlew checkSwiftStringKeys
```

Both tasks read the keys from the same Moko sources as `generateMokoStrings`. When the Moko plugin
is applied, they run after its `generateMRcommonMain` task. Neither task is part of the Kotlin
compilation. The file stays in your repository, because Swift packages compile before the Gradle
build phase of an app, so Gradle cannot write it during the iOS build. The check keeps the
committed copy current.

When you do not set `swiftKeysFile`, Gradle skips both tasks, they do not depend on
`generateMRcommonMain`, and no file is written.

When `swiftKeysFile` is set and the folder of the `MR` sources has no `.kt` file, both Swift tasks
fail and name the folder, while `generateMokoStrings` only logs a warning.
