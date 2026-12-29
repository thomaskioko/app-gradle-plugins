"""Combine Gradle Profiler long CSV samples with the fixture's per-build task log."""
import csv
from collections import defaultdict
from math import isfinite
from statistics import median

from fixture import TITLES

CONFIGURE = "ConfigureBuildBuildOperationType (Wall Clock Time)"
SCRIPTS = "CompileScriptBuildOperationType (Wall Clock Time)"


def measurements(result, scenario, warmups, iterations):
    def duration(value):
        number = float(value)
        if not isfinite(number) or number < 0:
            raise ValueError(f"{scenario}: invalid duration")
        return number

    title = TITLES[scenario]
    samples = defaultdict(dict)
    with (result / "benchmark.csv").open(newline="") as stream:
        for row in csv.DictReader(stream):
            if row["Phase"] == "MEASURE" and row["Scenario"] == title:
                sample = samples[int(row["Iteration"])]
                metric = row["Sample"]
                if metric in sample:
                    raise ValueError(f"{scenario}: duplicate measurements")
                sample[metric] = duration(row["Duration"])
                if metric in (CONFIGURE, SCRIPTS):
                    count = int(row["Count"])
                    if count < 0 or (count == 0 and (metric == CONFIGURE or sample[metric] != 0)):
                        raise ValueError(f"{scenario}: invalid operation count")
                    if metric == SCRIPTS:
                        sample["scripts_compiled"] = count

    if set(samples) != set(range(1, iterations + 1)) or any(
        not {"total execution time", "task start", CONFIGURE, SCRIPTS} <= sample.keys() for sample in samples.values()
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
            scenario=scenario, title=title, iteration=index, total_ms=times["total execution time"],
            configure_build_ms=times[CONFIGURE], configuration_ms=configuration,
            script_compilation_ms=times[SCRIPTS], first_task_ms=times["task start"],
            task_work_ms=sum(tasks.values()),
            link_ms=tasks.get(":framework:linkDebugFrameworkIosSimulatorArm64", 0),
            scripts_compiled=times["scripts_compiled"], executed=len(tasks),
            jvm=sum(t.endswith(":compileKotlinJvm") for t in tasks),
            android=sum(t.endswith((":compileAndroidMain", ":compileDebugKotlin")) for t in tasks),
            metadata=sum(t.endswith(":compileCommonMainKotlinMetadata") for t in tasks),
            native=sum(t.endswith(":compileKotlinIosSimulatorArm64") for t in tasks),
        ))
    return rows


def summary(rows):
    groups = defaultdict(list)
    for row in rows:
        groups[row["title"]].append(row)

    lines = [
        "### Median times in milliseconds",
        "",
        "| Scenario | Total | Configure build | Project evaluation | Script compilation | First task | Task work | Link |",
        "|---|---:|---:|---:|---:|---:|---:|---:|",
    ]
    timings = ("total_ms", "configure_build_ms", "configuration_ms", "script_compilation_ms",
               "first_task_ms", "task_work_ms", "link_ms")
    for title, group in groups.items():
        values = [median(row[key] for row in group) for key in timings]
        lines.append(f"| {title} | " + " | ".join(f"{v:.1f}" for v in values) + " |")

    lines.extend([
        "",
        "### Median work per build",
        "",
        "| Scenario | Runs | Tasks executed | Scripts compiled | JVM | Android | Metadata | Native |",
        "|---|---:|---:|---:|---:|---:|---:|---:|",
    ])
    counts = ("executed", "scripts_compiled", "jvm", "android", "metadata", "native")
    for title, group in groups.items():
        values = [median(row[key] for row in group) for key in counts]
        lines.append(f"| {title} | {len(group)} | " + " | ".join(f"{v:g}" for v in values) + " |")
    return "\n".join(lines) + "\n"
