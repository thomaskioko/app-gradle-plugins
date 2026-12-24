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

Each key becomes an object. To name it, the generator splits the key at each underscore, changes the
first character of each part that is not empty to upper case, and joins the parts, so
`button_error_retry` gives `ButtonErrorRetry` and `2fa_enabled` gives `2faEnabled`. A name is
written in backticks when it is not a plain Kotlin name, which is a name with a character other than
a letter, a digit or an underscore, such as a combining mark, or a name that starts with a digit,
such as ``object `2faEnabled` ``. The key in `MR.strings.<key>` is written the same way. A Kotlin
keyword such as `in` is escaped for the key but not for the object, because `In` is not a keyword.

A key that no Kotlin name can hold fails the task and the message names the key: a key with one of
the characters `. ; [ ] / < > :` or a backslash, a line break, or a key that is only underscores.

Two string keys, or two plural keys, that give the same object name fail the task too, such as `aB`
and `a_b`, which both give `AB`. The message names the keys and the object name.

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
Cases are in ascending order of Unicode code point. A key of ASCII letters, digits and underscores that starts with a
letter or an underscore and is not a keyword is written as it is. A key that is a Swift keyword,
`Type`, `Protocol` or the lone `_` is written in backticks, and so is any other key, as a Swift raw
identifier: ``case `2fa_enabled` ``, ``case `_` ``, ``case `café` `` and ``case `bell_🔔` ``. Backticked names need Swift 6.2 or later (SE-0451), and the
raw value of each case is the key. Swift rejects some names even in backticks, so a key that is one
of them fails the task and the message names the key: an empty key, a key with a backtick, a
backslash, a control character (a line break or a tab) or a space other than the plain space, a key
of only spaces and direction marks, `RawValue`, which the enum's raw type already takes, a key of
only operator characters such as `+` or `++`, and a key that starts with `$` and goes on, such as
`$0`. An enum with no keys is left out: a module with strings and no
plurals has only `StringKey`, and a module with no keys has a file with the header line alone.

Set the Swift file in the `resourceGenerator` block:

```kotlin
resourceGenerator {
    swiftKeysFile.set(isolated.rootProject.projectDirectory.file("ios/Packages/Kit/Sources/Kit/StringKeys.swift"))
}
```

Use `isolated.rootProject.projectDirectory` to name a file outside the module. With
[isolated projects](https://docs.gradle.org/current/userguide/isolated_projects.html) on,
`rootProject.file(...)` fails, because a module cannot call `Project.file` on another project.

The plugin registers one task for it, `generateSwiftStringKeys`. It reads the keys from the same
Moko sources as `generateMokoStrings` and writes the Swift file. When the file is set, Gradle runs
the task after each `generateMRcommonMain`, so any build that generates the Moko strings writes the
file: an Android build, an iOS build or a test run. You can also run it alone, and it then runs
`generateMRcommonMain` first.

```bash
./gradlew generateSwiftStringKeys
```

The task is not part of the Kotlin compilation. The file stays in your repository, because Swift
packages compile before the Gradle build phase of an app, so a project commits the changed file.
The build never fails on a stale file, so to catch a file that someone forgot to commit, run the
build in CI and then check that it left the file unchanged:

```bash
git diff --exit-code -- ios/Packages/Kit/Sources/Kit/StringKeys.swift
```

The task has its own `swiftKeysFile` property, which defaults to the setting in the block. When it
is not set, Gradle skips the task, it does not depend on `generateMRcommonMain`,
`generateMRcommonMain` does not run it, and no file is written.

When Moko Resources is applied but registers no `generateMRcommonMain` task, `generateMokoStrings`
and, when the Swift file is set, `generateSwiftStringKeys` fail and the message names the missing
task.

When `swiftKeysFile` is set and the folder of the `MR` sources has no `.kt` file, the task fails and
names the folder, while `generateMokoStrings` only logs a warning.
