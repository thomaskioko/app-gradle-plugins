# Metrics

`io.github.thomaskioko.gradle.plugins.metrics`

This plugin turns the metric series of a `metrics` branch into the JSON files of a metrics site.
The `collectMetrics` task reads one JSON file for each series and writes one JSON file for each
section of the site. A page then reads the section file and draws the charts.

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
values shown above when you leave them out.

## Options

| Option | What it does |
|---|---|
| `seriesDir` | The folder that holds the series files, usually a checkout of the `metrics` branch. A folder or file that is missing gives an empty series |
| `outputDir` | The folder that receives the section files |

## Series files

Each series file is a list of entries. An entry has a date, a commit, the event that wrote it, and
a map of metric names to values.

```json
[
  { "date": "2026-12-08", "commit": "bbb", "event": "schedule", "values": { "startupMs": 410 } },
  { "date": "2026-12-01", "commit": "aaa", "event": "schedule", "values": { "startupMs": 450 } }
]
```

The task fails and names the file when a file is not valid JSON, is not a list of entries, or has
an entry without a date, a commit or values. It writes no section file in that case.

## Section files

| Section file | Series files it reads |
|---|---|
| `benchmarks.json` | `performance/benchmarks.json`, `performance/baseline-profile.json` |
| `size.json` | `size/ios-framework.json`, `size/ios-modules.json` |
| `build-times.json` | `build-times/gradle-profiler.json` |
| `overview.json` | Every file above |

Each section file has the time it was generated and one entry for each series file. Each metric of
a file lists its points, oldest first.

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

Full detail in the
[API reference](../api/plugins/plugins/io.github.thomaskioko.gradle.plugins.extensions/-metrics-extension/index.html).
