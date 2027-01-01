# Launcher

The launcher is a command line tool that cold starts the Tv Maniac debug app on an Android
emulator or an iOS simulator. You use it to open the app with feature flag overrides, stub data or
empty app data, without taps in the debug screen. It prints what the app applied.

## Run it

The launcher needs Java 17 or later. It needs `adb` on your `PATH` for Android, and Xcode for iOS.
Start the emulator or simulator, and install the debug app on it, before you run the launcher.

1. Download the jar that holds its dependencies from Maven Central. Set `VERSION` to the release
   that you want.

    ```bash
    VERSION=<version>
    curl -fLO "https://repo1.maven.org/maven2/io/github/thomaskioko/gradle/plugins/launcher/$VERSION/launcher-$VERSION-all.jar"
    ```

2. Start the app. This turns a flag on and starts on the `search` stub data.

    ```bash
    java -jar "launcher-$VERSION-all.jar" --device emulator-5554 --scenario search --flag enable_account_switch=true
    ```

Use the same command for a simulator, with its UDID or `booted` as the device. On a simulator, a
stub scenario reads its data from disk, so run the command from a Tv Maniac checkout or pass
`--fixture-dir`.

## Options

| Option | Description |
|---|---|
| `--device` | Required. An `adb` serial such as `emulator-5554`, a simulator UDID or `booted`. A UDID or `booted` starts the iOS app, any other value the Android app. |
| `--flag key=value` | Feature flag override. The value is `true` or `false`. Repeat the option for more flags. |
| `--scenario` | Stub data to start on: `unauthenticated`, `search`, `unairedSeason`, `authenticatedTrakt` or `none`. |
| `--clear` | Empties the app data before the start. |
| `--timeout` | Seconds to wait for the log lines. The default is 60. |
| `--allow-physical` | Allows a physical Android device. iOS apps start on simulators only. |
| `--fixture-dir` | iOS only. The folder of the stub data. The default is `core/integration/stubs/src/commonMain/resources` in the current git repository. |

## What stays after the start

Flag overrides stay in the app until its data is cleared.

On Android, the app stores the scenario and restarts itself once when it changes. `--scenario none`
removes the stored scenario. Android does not support `authenticatedTrakt`, so the app reports it
as ignored.

iOS reads the scenario at each start, so `--scenario none` is the same as no `--scenario`.

## What the launcher waits for

The app writes log lines for the arguments that it applied or ignored. The applied flags share one
line. The launcher waits until each flag and the scenario are in a line, and prints the lines.

| Log line | Meaning |
|---|---|
| `Launch arguments: applied flag overrides {keys}` | The app stored these flags. |
| `Launch arguments: ignored flag {key}` | The app has no such flag. |
| `Launch arguments: ignored TVMANIAC_FLAG_OVERRIDES, not a JSON object` | The app could not read the flag overrides, so the launcher counts each flag as ignored. |
| `Launch arguments: scenario {name}` | The app starts on this stub data. |
| `Launch arguments: ignored scenario {name}` | The app does not support this scenario, or could not save it. |

## Exit code

The exit code is 0 when the app applied each argument. It is 1 when:

- An option is wrong.
- The app is not installed, or a command on the device fails.
- The device is a physical device that the launcher refuses.
- The app ignored an argument.
- A log line did not arrive before the timeout. The message names what is missing.
