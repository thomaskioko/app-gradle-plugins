# Build benchmarks

Measure a change to the plugins from this checkout. The runner publishes a temporary snapshot to a private directory, creates independent Gradle projects and benchmarks them with [Gradle Profiler 0.26.0](https://github.com/gradle/gradle-profiler/releases/tag/v0.26.0). It leaves the release version and your Maven local repository alone.

The runner uses one snapshot version for publication and the generated version catalog. The root plugin, annotations and processor share that version. Gradle resolves them only from the temporary repository. A missing artifact stops the run before it can report timings for a published release.

## Run locally

Use Python 3.11 or newer, JDK 21, curl, Android SDK platform 35, Android SDK Build Tools 36.0.0 and the Android SDK command-line tools. Set `JAVA_HOME` and `ANDROID_HOME`. The runner looks for `apkanalyzer` in `$ANDROID_HOME/cmdline-tools/latest/bin` first, then on `PATH`. The multiplatform modules need the Android SDK even for iOS. The iOS scenarios also require Apple silicon and Xcode with its iOS SDK. They link simulator frameworks without booting a simulator.

From the repository root, choose a group.

```bash
./benchmarks/run android    # Clean debug APK
./benchmarks/run ios-clean  # Compare shared and simulator-only generation
./benchmarks/run ios        # Both clean frameworks and a Kotlin body edit
./benchmarks/run all        # All four builds
```

[Group membership and report titles](groups.json) are shared by the runner and [Gradle Profiler](builds.scenarios). The runner prepares a separate project for each scenario in a group. To inspect a group after the first run without building anything, run the following command.

```bash
build/benchmarks/gradle-profiler-0.26.0/bin/gradle-profiler \
  --benchmark --scenario-file benchmarks/builds.scenarios --group ios-clean --dump-scenarios
```

The first run downloads Gradle Profiler, verifies its SHA-256 and prepares a separate Gradle user home under `build/benchmarks/`. Run one benchmark command at a time. For a quick check, use `./benchmarks/run android --warmups 1 --iterations 1`.

| Stable ID | Fixture | Before each build |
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
| `summary.md` | Median times and work counts by scenario, with the Git revision |
| `runs.csv` | One row per measured iteration. Use `scenario` as the stable ID for comparisons and `title` for display |
| `<scenario>/benchmark.csv`, `benchmark.html` and `benchmark.json` | Raw Gradle Profiler results, including warmups |
| `<scenario>/tasks.tsv` | Project evaluation time followed by task paths, outcomes and durations for each build, starting with warmups |

The timing columns overlap. Read each one separately.

| Column | What it measures |
|---|---|
| Total | Gradle Profiler's elapsed time for the build |
| Configure build | Wall-clock time in Gradle's `ConfigureBuildBuildOperationType` operation (`configure_build_ms`) |
| Project evaluation | From projects loaded to projects evaluated. This keeps the original `configuration_ms` measurement |
| Script compilation | Wall-clock time in `CompileScriptBuildOperationType` (`script_compilation_ms`). A build that reuses compiled scripts can report zero. A missing measurement fails the run |
| First task | Elapsed time until task execution starts, including startup and configuration |
| Task work | Sum of executed task durations. Parallel tasks can make this larger than the total |
| Link | Framework link time, zero for the APK |

The work table shows the number of measured builds and median counts of executed tasks, script compilations and Kotlin compilations by target. A clean build removes project outputs but retains compiled scripts in the Gradle user home. These scenarios measure builds. They do not start Android Studio or measure IDE sync.

Compare the same scenario on the same runner with the same warmup and iteration counts. The profiler runs the two simulator configurations separately. Use repeated measurements before drawing conclusions about a change. These sample projects do not predict an application's build time.

## Nightly runs

[Build benchmarks](../.github/workflows/benchmarks.yml) runs daily at 02:27 UTC. To start it manually, open **Actions → Build benchmarks → Run workflow**. Android runs on Ubuntu and iOS on Apple silicon. Each job writes the medians to its summary and keeps the reports as artifacts for 30 days. Timing differences do not fail a job. A failed build, invalid output or missing measurement does.

Run the report and fixture tests with `python3 -m unittest discover -s benchmarks -v`. Pull requests run these tests without running timed builds.

## Build health

[Build health](https://thomaskioko.github.io/app-gradle-plugins/build-health/) shows up to 30 days of hosted measurements on `main`. The **Publish Docs** workflow rebuilds the site when a main benchmark succeeds. Manual and release publishing also refresh the page.

**Build times** uses each successful run's two `runs.csv` artifacts. Select a scenario, a metric and a run to inspect individual builds. The history chart uses one median per run. Missing or expired artifact pairs are skipped with a workflow warning. If the triggering run is missing, the refresh stops and the previous site stays live. **CI jobs** displays execution and queue times for successful job attempts on pushes to `main` in `build.yml`.

To preview the published data, install the [site dependencies](../mkdocs-requirements.txt), authenticate the GitHub CLI and set `GITHUB_TOKEN` with read access to Actions. From the repository root, run the following commands.

```bash
./deploy_website.sh --ci
./gradlew collectMetrics --no-configuration-cache
python3 benchmarks/health.py
python3 -m http.server 8000 --bind 127.0.0.1 --directory site
```

Open [the local report](http://127.0.0.1:8000/build-health/). The browser reads one static JSON file. Without the generated file the page links to GitHub Actions.
