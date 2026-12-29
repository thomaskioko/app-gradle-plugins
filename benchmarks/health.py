"""Build the public, read-only snapshot for the Build health page."""
import csv
import json
import os
import subprocess
import tempfile
from datetime import date, datetime, timedelta, timezone
from math import isfinite
from pathlib import Path

from fixture import GROUPS, ROOT


REPOSITORY = "thomaskioko/app-gradle-plugins"
FIELDS = ("total_ms", "configure_build_ms", "configuration_ms", "script_compilation_ms", "executed")


def benchmark_run(root):
    samples = {}
    for platform in ("android", "ios"):
        artifact = root / f"build-benchmarks-{platform}"
        files = list(artifact.glob("results-*/runs.csv"))
        if len(files) != 1:
            raise ValueError(f"Expected one runs.csv in {artifact}")
        csv_file = files[0]
        rows = {scenario: {} for scenario in GROUPS[platform]}
        with csv_file.open(newline="") as stream:
            for row in csv.DictReader(stream):
                iterations = rows[row["scenario"]]
                index = int(row["iteration"] or "")
                values = {field: float(row[field] or "") for field in FIELDS}
                if index in iterations or any(not isfinite(value) or value < 0 for value in values.values()):
                    raise ValueError(f"Invalid sample in {csv_file}")
                iterations[index] = values
        for scenario, iterations in rows.items():
            if not iterations or sorted(iterations) != list(range(1, len(iterations) + 1)):
                raise ValueError(f"Incomplete samples for {scenario}")
            samples[scenario] = [iterations[index] for index in sorted(iterations)]
    return samples


def first_day(as_of):
    # Both endpoints are included in a 30-day window.
    return (date.fromisoformat(as_of) - timedelta(days=29)).isoformat()


def ci_jobs(jobs, as_of):
    since = first_day(as_of)
    result = {}
    for job in jobs:
        entries = []
        for item in job["attempts"]:
            if (item["event"] != "push" or item["headBranch"] != "main"
                    or item["conclusion"] != "success" or item["durationSeconds"] is None):
                continue
            if not item["startedAt"] or not since <= item["startedAt"][:10] <= as_of:
                continue
            queue = item["queuedSeconds"]
            entries.append(dict(
                id=item["runId"], attempt=item["attempt"], commit=item["headSha"], date=item["startedAt"],
                total_ms=item["durationSeconds"] * 1000, queue_ms=None if queue is None else queue * 1000,
            ))
        if entries:
            result[job["name"]] = sorted(entries, key=lambda entry: entry["date"])
    return result


def benchmarks(since):
    runs = json.loads(subprocess.check_output([
        "gh", "run", "list", "--repo", REPOSITORY, "--workflow", "benchmarks.yml",
        "--branch", "main", "--status", "success", "--created", f">={since}", "--limit", "1000",
        "--json", "databaseId,createdAt,headSha,event",
    ]))
    for run in sorted(runs, key=lambda item: item["createdAt"]):
        if run["event"] not in ("schedule", "workflow_dispatch"):
            continue
        run_id = run["databaseId"]
        with tempfile.TemporaryDirectory() as directory:
            try:
                subprocess.run([
                    "gh", "run", "download", str(run_id), "--repo", REPOSITORY, "--dir", directory,
                    "--name", "build-benchmarks-android", "--name", "build-benchmarks-ios",
                ], check=True)
                samples = benchmark_run(Path(directory))
            except (subprocess.CalledProcessError, ValueError, KeyError, csv.Error) as error:
                print(f"::warning::Could not read benchmark run {run_id} ({type(error).__name__})")
                continue
        yield dict(id=run_id, date=run["createdAt"], commit=run["headSha"], samples=samples)


def snapshot(as_of, runs, jobs, required_run):
    if required_run and not any(str(run["id"]) == required_run for run in runs):
        raise ValueError(f"Missing benchmark run {required_run}. Keep the previous deployment.")
    return dict(asOf=as_of, runs=runs, jobs=ci_jobs(jobs, as_of))


if __name__ == "__main__":
    today = datetime.now(timezone.utc).date().isoformat()
    ci = json.loads((ROOT / "build/metrics-site/data/ci.json").read_text())
    runs = list(benchmarks(first_day(today)))
    data = snapshot(today, runs, ci["jobs"], os.getenv("BENCHMARK_RUN_ID"))
    (ROOT / "site/build-health/data.json").write_text(json.dumps(data, allow_nan=False))
