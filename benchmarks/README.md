# Build benchmarks

Measure a change to the plugins from this checkout. The runner publishes a temporary snapshot to a private directory, creates independent Gradle projects and benchmarks them with [Gradle Profiler 0.26.0](https://github.com/gradle/gradle-profiler/releases/tag/v0.26.0). It leaves the release version and your Maven local repository alone.

## Run locally

Use Python 3.11 or newer, JDK 21, curl, Android SDK platform 35, Android SDK Build Tools 36.0.0 and the Android SDK command-line tools. Set `JAVA_HOME` and `ANDROID_HOME`. The runner looks for `apkanalyzer` in `$ANDROID_HOME/cmdline-tools/latest/bin` first, then on `PATH`. The multiplatform modules need the Android SDK even for iOS. The iOS scenarios also require Apple silicon and Xcode with its iOS SDK. They link simulator frameworks without booting a simulator.

From the repository root, choose a command.

```bash
./benchmarks/run android
./benchmarks/run ios
./benchmarks/run all
```

The first run downloads Gradle Profiler, verifies its SHA-256 and prepares a separate Gradle user home under `build/benchmarks/`. Run one benchmark command at a time. For a quick check, use `./benchmarks/run android --warmups 1 --iterations 1`.

| Scenario | Fixture | Before each build |
|---|---|---|
| `apk` | Debug APK with eight API modules and one shared dependency | Clean |
| `ios-shared` | Debug ARM64 simulator framework with six presenters across 22 modules | Clean |
| `ios-simulator` | The same framework with `-Papp.iosSimulatorCodegen=true` | Clean |
| `ios-body` | The shared configuration with a changed function body in `:data:api` | Increment the returned integer without cleaning |

[The scenarios](builds.scenarios) run two warmups and five measured builds by default. Gradle Profiler runs cleanup tasks outside the timed interval. The fixtures disable the build cache, configuration cache and [file system watching](https://docs.gradle.org/current/userguide/file_system_watching.html) so Gradle reads the changed sources on every build. Each scenario starts with its own project and uses two Gradle workers. The body edit keeps the public signature and previous outputs so the native compilation count shows the effect on downstream modules.

Every measured Android build must package the APK. Before writing the summary, the runner uses [APK Analyzer](https://developer.android.com/tools/apkanalyzer) to verify that the final APK defines all ten expected classes. For iOS it compares the generated bindings, Objective-C header and module map byte for byte. The processor expects specific navigation types, so the fixture declares minimal versions of those types locally. Every measured iOS build must link and every measured edit must recompile the changed module.

## Read a report

Each run prints the path to a new `build/benchmarks/results-*/` directory.

| File | Contents |
|---|---|
| `summary.md` | Medians by scenario and the checked out Git revision |
| `runs.csv` | One row per measured iteration, including task and compilation counts |
| `<scenario>/benchmark.csv`, `benchmark.html` and `benchmark.json` | Raw Gradle Profiler results, including warmups |
| `<scenario>/tasks.tsv` | Project evaluation time followed by task paths, outcomes and durations for each build, starting with warmups |

**Total** is Gradle Profiler's elapsed time. **Configuration** measures the interval between Gradle loading the projects and finishing project evaluation. **First task** measures elapsed time until execution starts, including startup and configuration. **Task work** adds the durations of executed tasks. Parallel tasks overlap, so the sum can exceed the total. **Link** measures the framework link task and is zero for the APK. The remaining columns count executed tasks and Kotlin compilations.

Compare the same scenario on the same runner with the same warmup and iteration counts. The profiler runs the two simulator configurations separately. Use repeated measurements before drawing conclusions about a change. These sample projects do not predict an application's build time.

## Nightly runs

[Build benchmarks](../.github/workflows/benchmarks.yml) runs daily at 02:27 UTC. To start it manually, open **Actions → Build benchmarks → Run workflow**. Android runs on Ubuntu and iOS on Apple silicon. Each job writes the medians to its summary and keeps the reports as artifacts for 30 days. Timing differences do not fail a job. A failed build, invalid output or missing measurement does.

Run the report and fixture tests with `python3 -m unittest discover -s benchmarks -v`. Pull requests run these tests without running timed builds.
