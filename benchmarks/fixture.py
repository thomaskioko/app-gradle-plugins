"""Create independent consumers in a disposable directory next to the publication."""
import json
import shutil
import tomllib
from pathlib import Path

SNAPSHOT_VERSION = "0.0.0-benchmark-SNAPSHOT"
FEATURES = ("one", "two", "three", "four", "five", "six")
HERE = Path(__file__).resolve().parent
ROOT = HERE.parent
SCENARIOS = json.loads((HERE / "groups.json").read_text())
GROUPS = SCENARIOS["scenario-groups"]
TITLES = SCENARIOS["setup-parameters"]["titles"]
PLUGIN = "io.github.thomaskioko.gradle.plugins"


def write(path, text):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(text.strip() + "\n")


def module(project, name, dependency=None, plugin="multiplatform"):
    directory = project / name.strip(":").replace(":", "/")
    with (project / "settings.gradle.kts").open("a") as settings:
        settings.write(f'include("{name}")\n')
    script = f'plugins {{ id("{PLUGIN}.{plugin}") }}\n'
    if dependency:
        script += f'kotlin {{ sourceSets.commonMain.dependencies {{ api(project("{dependency}")) }} }}\n'
    write(directory / "build.gradle.kts", script)
    return directory / "src/commonMain/kotlin"


def create(project, scenario):
    shutil.copytree(HERE / "fixture", project)
    shutil.copytree(ROOT / "gradle/wrapper", project / "gradle/wrapper")
    versions = tomllib.loads((ROOT / "gradle/libs.versions.toml").read_text())["versions"]
    catalog = project / "gradle/libs.versions.toml"
    catalog.write_text(
        catalog.read_text()
        .replace("@metro@", versions["metro"])
        .replace("@spotless@", versions["spotless"])
        .replace("@benchmark@", SNAPSHOT_VERSION)
    )
    with (project / "gradle.properties").open("a") as properties:
        properties.write("app.enableIos=" + ("false" if scenario == "apk" else "true") + "\n")
    if scenario == "apk":
        android(project)
    else:
        ios(project)


def android(project):
    shared = module(project, ":core:shared")
    write(shared / "Shared.kt", "package sample\nfun entry(): Int = 9")
    for i in range(1, 9):
        api = module(project, f":feature{i}:api", ":core:shared", "api")
        write(api / f"Feature{i}.kt", f"package sample\nfun feature{i}(): Int = entry() + {i}")
    with (project / "settings.gradle.kts").open("a") as settings:
        settings.write('include(":app")\n')
    shutil.copytree(HERE / "app", project / "app")


def ios(project):
    core = module(project, ":core:api")
    shutil.copytree(HERE / "ios/stubs", core)
    data = module(project, ":data:api", ":core:api")
    write(data / "Answer.kt", "package sample\nfun answer(): Int = 17")
    bridge = module(project, ":data:bridge", ":data:api")
    write(bridge / "Bridge.kt", "package sample\nfun viaBridge(): Int = answer()")
    presenter = (HERE / "ios/Presenter.kt").read_text()
    for feature in FEATURES:
        dependency = ":data:bridge"
        call = "sample.viaBridge()"
        for layer in ("first", "second"):
            name = f":support:{feature}:{layer}"
            source = module(project, name, dependency)
            package = f"sample.{feature}.{layer}"
            write(source / "Layer.kt", f"package {package}\nfun exposed(): Int = {call}")
            dependency, call = name, f"{package}.exposed()"
        source = module(project, f":features:{feature}:presenter", dependency, "presenter")
        write(source / "Presenter.kt", presenter.replace("Example", feature.title()).replace("example", feature))
    with (project / "settings.gradle.kts").open("a") as settings:
        settings.write('include(":framework")\n')
    shutil.copytree(HERE / "ios/framework", project / "framework")
    calls = " + ".join(f"sample.{name}.response()" for name in FEATURES)
    write(project / "framework/src/commonMain/kotlin/Api.kt", f"package sample\nfun both(): Int = {calls}")
