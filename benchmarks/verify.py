"""Check the actual outputs before accepting any timing samples."""
from zipfile import ZipFile

from fixture import FEATURES


def verify_apk(path):
    with ZipFile(path) as apk:
        dex = b"".join(apk.read(n) for n in apk.namelist() if n.endswith(".dex"))
        for name in ["example/demo/ProbeKt", "sample/SharedKt", *(f"sample/Feature{i}Kt" for i in range(1, 9))]:
            if f"L{name};".encode() not in dex:
                raise ValueError(f"APK is missing {name}")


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
