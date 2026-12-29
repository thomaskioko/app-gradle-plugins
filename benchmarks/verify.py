"""Check the actual outputs before accepting any timing samples."""
import os
import subprocess
from pathlib import Path

from fixture import FEATURES


def verify_apk(path):
    sdk = os.getenv("ANDROID_HOME")
    local = Path(sdk) / "cmdline-tools/latest/bin/apkanalyzer" if sdk else None
    tool = local if local and local.is_file() else "apkanalyzer"
    listing = subprocess.check_output([tool, "dex", "packages", "--defined-only", path], text=True)
    # A reference in ProbeKt can survive even if the feature class itself is missing.
    defined = {fields[-1] for line in listing.splitlines() if (fields := line.split())[:2] == ["C", "d"]}
    expected = {"example.demo.ProbeKt", "sample.SharedKt", *(f"sample.Feature{i}Kt" for i in range(1, 9))}
    if missing := expected - defined:
        raise ValueError(f"APK is missing {', '.join(sorted(missing))}")


def framework_files(project, target):
    outputs = {}
    for feature in FEATURES:
        generated = project / f"features/{feature}/presenter/build/generated/ksp/{target}"
        files = list(generated.rglob("*.kt"))
        expected = {feature.title() + suffix for suffix in ("ScreenGraph.kt", "NavDestinationBinding.kt")}
        if len(files) != 2 or {f.name for f in files} != expected:
            raise ValueError(f"Missing or unexpected navigation bindings in {generated}")
        for file in files:
            outputs[file.name] = file.read_bytes()
    framework = project / "framework/build/bin/iosSimulatorArm64/debugFramework/Probe.framework"
    if not (framework / "Probe").stat().st_size:
        raise ValueError("Empty framework binary")
    for path in ("Headers/Probe.h", "Modules/module.modulemap"):
        outputs[path] = (framework / path).read_bytes()
    return outputs
