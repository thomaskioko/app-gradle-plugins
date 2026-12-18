# Metrics

`io.github.thomaskioko.gradle.plugins.metrics`

This plugin turns the metric series of a `metrics` branch into the JSON files of a metrics site.
The `collectMetrics` task reads one JSON file for each series and writes one JSON file for each
section of the site. The task also reads the job times of one GitHub Actions workflow and writes
them to `ci.json`. A page then reads the section file and draws the charts.

Apply it on the root project only. Applying it on a module fails with a message that names the
root project.

```kotlin
plugins {
    id("io.github.thomaskioko.gradle.plugins.metrics")
}

metrics {
    seriesDir.set(layout.projectDirectory.dir("build/metrics-branch"))
    outputDir.set(layout.buildDirectory.dir("metrics-site/data"))
}
```

This block is `metrics {}` at the top level. It isn't part of `scaffold {}`. Both folders have the
values shown above when you leave them out. The `ci {}` block is described in
[CI job times](#ci-job-times).

## Options

| Option | What it does |
|---|---|
| `seriesDir` | The folder that holds the series files, usually a checkout of the `metrics` branch. A folder or file that is missing gives an empty series |
| `outputDir` | The folder that receives the section files |
| `sections` | Which series files go into each section file. See [Section files](#section-files) |
| `ci` | The workflow whose job times go to `ci.json`, and the workflow groups whose job times go to a file of each group. See [CI job times](#ci-job-times) |

## Series files

Each series file is a list of entries. An entry has a date, a commit, the event that wrote it, and
a map of metric names to values.

```json
[
  { "date": "2026-12-08", "commit": "bbb", "event": "schedule", "values": { "startupMs": 410 } },
  { "date": "2026-12-01", "commit": "aaa", "event": "schedule", "values": { "startupMs": 450 } }
]
```

A date is a plain date, such as `2026-12-08`, or a date and time with an offset or `Z`, such as
`2026-12-08T06:00:00Z`.

The task fails and names the file when a file is not valid JSON, has text after the list, is not a
list of entries, or has an entry without a date, a commit or values, or with a date in another
form. It writes no section file in that case.

## Section files

`sections` starts with the three section files below. `put` adds a section, so a new series file
needs no new plugin version:

```kotlin
metrics {
    sections.put("vitals.json", listOf("vitals/play.json"))
}
```

`set` replaces all of them. The task fails when two files would get the same name, or when a
section or a workflow group is called `overview.json` or `ci.json`.

| Section file | Series files it reads |
|---|---|
| `benchmarks.json` | `performance/benchmarks.json`, `performance/baseline-profile.json` |
| `size.json` | `size/ios-framework.json`, `size/ios-modules.json`, `size/android.json`, `performance/r8.json` |
| `build-times.json` | `build-times/gradle-profiler.json` |
| `overview.json` | Every series file of every section |

Each section file and `overview.json` has the time it was generated and one entry for each series
file. Each metric of a file lists its points, oldest first. `ci.json` has the time it was generated
and a `jobs` list, described in [CI job times](#ci-job-times).

```json
{
  "generated": "2026-12-08T10:00:00Z",
  "series": {
    "performance/benchmarks.json": {
      "startupMs": [
        { "date": "2026-12-01", "commit": "aaa", "value": 450 },
        { "date": "2026-12-08", "commit": "bbb", "value": 410 }
      ]
    },
    "performance/baseline-profile.json": {}
  }
}
```

A series file that does not exist gives an empty entry, as `performance/baseline-profile.json`
does above. The task doesn't fail, so a page can hide a section that has no data.

In `overview.json`, each metric lists the latest point and the first point within 52 weeks of it.
A metric with one point in that window lists it once.

## CI job times

The `ci {}` block selects the workflow. The task reads its runs on one branch from the GitHub
Actions API, and the jobs of each run attempt.

```kotlin
metrics {
    ci {
        repository.set("thomaskioko/tv-maniac")
        workflow.set("ci.yml")
        branch.set("main")
        workflowGroups.put("releases.json", listOf("release-android.yml", "release-ios.yml"))
        days.set(365)
        cacheDir.set(layout.projectDirectory.dir(".metrics-cache/ci"))
    }
}
```

| Option | What it does | Default |
|---|---|---|
| `repository` | The repository, as `owner/name` | None |
| `workflow` | The file name of the workflow | `ci.yml` |
| `branch` | The branch whose runs the task reads | `main` |
| `workflowGroups` | Maps a file name to the workflows whose jobs go to that file, from runs on any branch or tag | None |
| `days` | How many days back the task reads runs | `365` |
| `cacheDir` | The folder that keeps one file for each finished run attempt | `.metrics-cache/ci` in the root project |

The task reads the token from the `GITHUB_TOKEN` environment variable. It never writes the token to
a log or to a file. The task reads the API address from `GITHUB_API_URL`, which GitHub Actions sets,
and uses `https://api.github.com` when the variable is not set.

With no token, or with no `repository`, the task writes `ci.json` and each workflow group file with an empty `jobs` list and logs
one warning. A local build works without a token.

The task writes each finished run attempt to `cacheDir/{run id}-{attempt}.json` and reads that file
on the next build instead of asking the API again. A run that is not finished is read each time
and is never cached. Keep `cacheDir` between builds, for example with `actions/cache`, to save
requests.

The task follows the `Link` header of each response to the next page. It fails when that address
has another scheme, host or port than the API address, so it never sends the token elsewhere. On
HTTP 403 and 429 it fails with the status and the time in the `x-ratelimit-reset` header, and writes
no `ci.json` and no section file. GitHub returns at most 1,000 runs for one list. When it lists more
runs than it returns, the task fails with both numbers. Lower `days` in that case.

`ci.json` has one entry for each job name, and one entry for each run attempt of that job, oldest
first. `queuedSeconds` is the time between the creation of the job and its start. `durationSeconds`
is the time between its start and its end. Both are `null` when the job has not reached that point.
`headSha`, `headBranch` and `event` are the commit, the branch and the event of the run, such as
`push` or `pull_request`, so that two jobs of one commit can be paired across workflows. Each is
`null` when GitHub does not give it. GitHub leaves the pull request list of a run empty in many
cases, so the branch, not a number, links a run to its pull request.
Each workflow group file has the same shape. Each of its job names starts with the name of its
workflow, as in `Release Android / build`, because workflows often share job names.

```json
{
  "generated": "2026-12-08T10:00:00Z",
  "jobs": [
    {
      "name": "spotless",
      "attempts": [
        {
          "date": "2026-12-01",
          "runId": 7,
          "attempt": 1,
          "conclusion": "success",
          "startedAt": "2026-12-01T10:00:30Z",
          "completedAt": "2026-12-01T10:02:00Z",
          "queuedSeconds": 30,
          "durationSeconds": 90,
          "headSha": "6dcb09b5b57875f334f61aebed695e2e4193db5e",
          "headBranch": "main",
          "event": "push"
        }
      ]
    }
  ]
}
```

Full detail in the
[Groovy API reference](../api/plugins-groovy/io/github/thomaskioko/gradle/plugins/extensions/MetricsExtension.html).
