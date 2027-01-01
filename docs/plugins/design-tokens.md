# Design tokens

`io.github.thomaskioko.gradle.plugins.design.tokens`

This plugin writes Kotlin, Swift and Android XML color values from one JSON file, so a color changes
in one place. Apply it on a module of its own:

```kotlin
plugins {
    id("io.github.thomaskioko.gradle.plugins.design.tokens")
}
```

The plugin applies the [Android plugin](android.md), so the module is an Android library without
Compose. The plugin line is the whole build file. The generated values are plain numbers, so the
library that draws with them turns them into its own color types.

## Settings

Both settings are Gradle properties:

```properties
package.name=com.example.myapp
scaffold.designTokens.swiftDir=ios/Packages/DesignSystem/Sources/DesignSystem/Generated
```

| Property | What it sets | When it is not set |
|---|---|---|
| `package.name` | The Kotlin package is this name and the module path, as the Android namespace is. The module `:design-tokens` gets `com.example.myapp.design.tokens` | The build fails |
| `scaffold.designTokens.swiftDir` | The folder for the Swift files, from the root project folder | No Swift file is written |

The build has one Swift folder, so apply the plugin to one module.

## The token file

Put `tokens.json` in the module folder:

```json
{
  "theme": {
    "light": {
      "$type": "color",
      "primary": { "$value": "#0049C7" },
      "background": { "$value": "#FFFFFF" },
      "buttonBackground": { "$value": "{theme.light.primary}" }
    },
    "dark": {
      "$type": "color",
      "primary": { "$value": "#B4C5FF" },
      "background": { "$value": "#1B1B1F" },
      "buttonBackground": { "$value": "{theme.dark.primary}" }
    }
  },
  "color": {
    "$type": "color",
    "success": { "$value": "#00B300" },
    "scrim": { "$value": "#00000080" }
  },
  "resource": {
    "splash_background": {
      "light": { "$value": "{theme.light.background}" },
      "dark": { "$value": "{theme.dark.background}" }
    }
  }
}
```

The names `$type`, `$value` and `{group.name}` references come from the
[Design Tokens format](https://www.designtokens.org/TR/2025.10/format/). The values have a shorter
form than the format gives them.

- An object with a `$value` is a token, and any other object is a group.
- A name cannot contain a dot, because a reference separates names with dots.
- `$type` is on the token or on a group above it. A reference with no `$type` of its own takes the
  type of the token it points to.
- The one type is `color`, written as `#RRGGBB` or `#RRGGBBAA`.
- A reference names a token by its full path, such as `{theme.light.primary}`.
- The plugin ignores other names that start with `$`, such as `$description`.

The first level of the file decides what the plugin writes:

| Top group | Holds | Written as |
|---|---|---|
| `theme` | One group for each theme, all with the same color names | `ThemeColors`, with one `Themes` value for each theme |
| `resource` | One group for each Android color resource, with a `light` and a `dark` token | The two XML files |
| Any other group | Colors that are the same in every theme | One object named after the group, such as `ColorTokens` for `color` |

## Generated files

Run the task, or any Android build of the module:

```bash
./gradlew :design-tokens:generateDesignTokens
```

| File | Folder |
|---|---|
| `Themes.kt` and one `.kt` file for each other group | `src/main/kotlin`, in the folders of the package |
| `design_tokens.xml` | `src/main/res/values` and `src/main/res/values-night` |
| `Themes.generated.swift` and one `.generated.swift` file for each other group | The Swift folder |

For the example above, `Themes.kt` holds:

```kotlin
public data class ThemeColors(
    public val primary: Long,
    public val background: Long,
    public val buttonBackground: Long,
)

public object Themes {
    public val light: ThemeColors =
        ThemeColors(
            primary = 0xFF0049C7,
            background = 0xFFFFFFFF,
            buttonBackground = 0xFF0049C7,
        )

    public val dark: ThemeColors =
        ThemeColors(
            primary = 0xFFB4C5FF,
            background = 0xFF1B1B1F,
            buttonBackground = 0xFFB4C5FF,
        )
}
```

And `ColorTokens.generated.swift` holds:

```swift
enum ColorTokens {
    static let success: UInt32 = 0xFF00_B300
    static let scrim: UInt32 = 0x8000_0000
}
```

The Swift names end in `.generated.swift`, because Swift refuses two files with one name in a
target. A target can then keep its own `ColorTokens.swift`.

A color has alpha first in the generated files: one number, `0xAARRGGBB`, in Kotlin and Swift, and
`#AARRGGBB` in XML. The JSON file has alpha last.

The names of nested groups join into one name: `status.success` gives `statusSuccess`. Other
characters than letters and digits split words too, so `on-primary` gives `onPrimary`. A Kotlin
constant has the same name in capitals, `STATUS_SUCCESS`. A resource keeps the name from the file.

Commit the generated files. Swift packages and Bazel compile them without a Gradle run. An iOS build
does not run the task, so run it after you change `tokens.json`. To catch a file that someone forgot
to commit, run the task in CI and fail the step when git sees a change:

```bash
./gradlew :design-tokens:generateDesignTokens
changes=$(git status --porcelain --untracked-files=all -- design-tokens/src ios/Packages/DesignSystem/Sources/DesignSystem/Generated)
echo "$changes"
test -z "$changes"
```

The last command fails when a generated file is changed, new or deleted, and the line before it names
the file.

The Android build, the Spotless tasks and the dependency analysis of the module run the task first,
so they read the current values. A run with no change is up to date, and a run after a hand edit
writes the file again.

Each generated file names the task in a comment. The comment is the first line of a Kotlin or Swift
file, and the second line of an XML file, after the XML declaration. When a group leaves
`tokens.json`, the task deletes the files that have this comment and are no longer generated. It does
not delete a file without the comment, so your own files in these folders stay. It does replace a file of yours that has
the name of a generated file. If you change or remove the Swift folder setting, delete the old
Swift files yourself.

## Errors

The task fails and names the token or the group when:

- a theme lacks a color that another theme has, or no theme has a color
- a reference points to no token, or references form a circle
- a token has no type, an unknown type, or a value that is not a color
- two names give the same Kotlin or Swift name, or a name starts with a digit
- a name contains a dot
- two groups give file names that differ only in case, such as `brand-name` and `brandname`
- a token is not inside a group, or a theme color is not inside a theme
- a resource lacks its `light` or `dark` value, or has a name that Android cannot use, such as a
  Java keyword
