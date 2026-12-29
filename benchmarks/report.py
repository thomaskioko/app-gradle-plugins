"""Combine Gradle Profiler long CSV samples with the fixture's per-build task log."""
import csv
from collections import defaultdict
from math import isfinite
from statistics import median


def measurements(result, scenario, warmups, iterations):
    def duration(value):
        number = float(value)
        if not isfinite(number) or number < 0:
            raise ValueError(f"{scenario}: invalid duration")
        return number

    samples = defaultdict(dict)
    with (result / "benchmark.csv").open(newline="") as stream:
        for row in csv.DictReader(stream):
            if row["Phase"] == "MEASURE" and row["Scenario"] == scenario:
                sample = samples[int(row["Iteration"])]
                if row["Sample"] in sample:
                    raise ValueError(f"{scenario}: duplicate measurements")
                sample[row["Sample"]] = duration(row["Duration"])

    if set(samples) != set(range(1, iterations + 1)) or any(
        not {"total execution time", "task start"} <= sample.keys() for sample in samples.values()
    ):
        raise ValueError(f"{scenario}: expected {iterations} complete measurements")

    builds = []
    for line in (result / "tasks.tsv").read_text().splitlines():
        task, *fields = line.split("\t")
        if task == "configuration":
            builds.append((duration(fields[0]), {}))
        else:
            elapsed = duration(fields[1])
            if fields[0] == "EXECUTED":
                builds[-1][1][task] = int(elapsed)

    if len(builds) != warmups + iterations:
        raise ValueError(f"{scenario}: task log has {len(builds)} builds, expected {warmups + iterations}")
    rows = []
    for index, (configuration, tasks) in enumerate(builds[warmups:], 1):
        if scenario == "apk" and ":app:packageDebug" not in tasks:
            raise ValueError(f"{scenario}: APK did not package in iteration {index}")
        if scenario.startswith("ios-") and ":framework:linkDebugFrameworkIosSimulatorArm64" not in tasks:
            raise ValueError(f"{scenario}: framework did not link in iteration {index}")
        if scenario == "ios-body" and ":data:api:compileKotlinIosSimulatorArm64" not in tasks:
            raise ValueError(f"{scenario}: edited source did not compile in iteration {index}")
        times = samples[index]
        rows.append(dict(
            scenario=scenario, iteration=index, total_ms=times["total execution time"],
            configuration_ms=configuration, first_task_ms=times["task start"],
            task_work_ms=sum(tasks.values()),
            link_ms=tasks.get(":framework:linkDebugFrameworkIosSimulatorArm64", 0),
            executed=len(tasks),
            jvm=sum(t.endswith(":compileKotlinJvm") for t in tasks),
            android=sum(t.endswith((":compileAndroidMain", ":compileDebugKotlin")) for t in tasks),
            metadata=sum(t.endswith(":compileCommonMainKotlinMetadata") for t in tasks),
            native=sum(t.endswith(":compileKotlinIosSimulatorArm64") for t in tasks),
        ))
    return rows


def summary(rows):
    lines = [
        "| Scenario | Runs | Total ms | Configuration ms | First task ms | Task work ms | Link ms | Executed | JVM | Android | Metadata | Native |",
        "|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|",
    ]
    for name in sorted({row["scenario"] for row in rows}):
        group = [row for row in rows if row["scenario"] == name]
        values = []
        for key in group[0]:
            if key not in ("scenario", "iteration"):
                value = median(row[key] for row in group)
                values.append(f"{value:.1f}" if key.endswith("_ms") else f"{value:g}")
        lines.append(f"| {name} | {len(group)} | " + " | ".join(values) + " |")
    return "\n".join(lines) + "\n"
