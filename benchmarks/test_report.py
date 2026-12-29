import os
import tempfile
import tomllib
import unittest
from pathlib import Path
from unittest.mock import patch
from zipfile import ZipFile

from fixture import SNAPSHOT_VERSION, create
from verify import verify_apk, framework_files
from report import measurements, summary


def samples(title="Clean Android debug APK", values=((3000, 400, 240, 0, 0),)):
    lines = ["Scenario,Tool,Tasks,Phase,Iteration,Sample,Duration,Count"]
    lines.append(f"{title},Gradle 9.9.4,task,WARM_UP,1,total execution time,9000,1")
    for i, (total, first, configure, scripts, count) in enumerate(values, 1):
        prefix = f"{title},Gradle 9.9.4,task,MEASURE,{i}"
        lines.extend([
            f"{prefix},total execution time,{total},1",
            f"{prefix},task start,{first},1",
            f"{prefix},ConfigureBuildBuildOperationType (Wall Clock Time),{configure},1",
            f"{prefix},CompileScriptBuildOperationType (Wall Clock Time),{scripts},{count}",
        ])
    return "\n".join(lines) + "\n"


class ReportTest(unittest.TestCase):
    def test_should_preserve_ids_and_clean_simulator_group_order(self):
        from fixture import GROUPS, TITLES
        self.assertEqual(["ios-shared", "ios-simulator"], GROUPS["ios-clean"])
        self.assertEqual(["ios-shared", "ios-simulator", "ios-body"], GROUPS["ios"])
        self.assertEqual(["apk"], GROUPS["android"])
        self.assertEqual(GROUPS["android"] + GROUPS["ios"], GROUPS["all"])
        self.assertEqual(set(GROUPS["all"]), set(TITLES))
        self.assertEqual(4, len(set(TITLES.values())))

    def test_should_reject_missing_operations_but_accept_no_script_compilations(self):
        with tempfile.TemporaryDirectory() as directory:
            result = Path(directory)
            (result / "tasks.tsv").write_text("configuration\t100\n:app:packageDebug\tEXECUTED\t100\n")
            csv_file = result / "benchmark.csv"
            for operation in ("CompileScript", "ConfigureBuild"):
                csv_file.write_text("\n".join(line for line in samples().splitlines() if operation not in line))
                with self.assertRaisesRegex(ValueError, "apk.*measurements"):
                    measurements(result, "apk", 0, 1)
            csv_file.write_text(samples())
            row = measurements(result, "apk", 0, 1)[0]
            self.assertEqual(0, row["script_compilation_ms"])
            self.assertEqual(0, row["scripts_compiled"])

    def test_should_reject_missing_configuration_or_impossible_script_counts(self):
        with tempfile.TemporaryDirectory() as directory:
            result = Path(directory)
            (result / "tasks.tsv").write_text("configuration\t100\n:app:packageDebug\tEXECUTED\t100\n")
            for invalid in (samples().replace(",240,1", ",0,0"),
                            samples(values=((3000, 400, 240, 5, 0),)),
                            samples(values=((3000, 400, 240, 0, -1),))):
                (result / "benchmark.csv").write_text(invalid)
                with self.assertRaisesRegex(ValueError, "apk.*operation count"):
                    measurements(result, "apk", 0, 1)

    def test_should_exclude_warmups_and_report_medians_given_repeated_builds(self):
        with tempfile.TemporaryDirectory() as directory:
            result = Path(directory)
            (result / "benchmark.csv").write_text(samples(values=((3200, 440, 245, 25, 1), (3000, 404, 225, 0, 0))))
            (result / "tasks.tsv").write_text(
                "configuration\t999\n:app:packageDebug\tEXECUTED\t8000\n"
                "configuration\t220\n:lib:compileKotlinJvm\tEXECUTED\t110\n:app:packageDebug\tEXECUTED\t120\n"
                "configuration\t200\n:lib:compileKotlinJvm\tUP-TO-DATE\t1\n:app:packageDebug\tEXECUTED\t113\n"
            )

            rows = measurements(result, "apk", 1, 2)

            self.assertEqual([1, 2], [row["iteration"] for row in rows])
            self.assertEqual([1, 0], [row["jvm"] for row in rows])
            self.assertEqual("apk", rows[0]["scenario"])
            self.assertEqual("Clean Android debug APK", rows[0]["title"])
            self.assertEqual([1, 0], [row["scripts_compiled"] for row in rows])
            self.assertIn("| Clean Android debug APK | 3100.0 | 235.0 | 210.0 | 12.5 | 422.0 |", summary(rows))

    def test_should_reject_incomplete_runs_given_missing_tasks_or_profiler_samples(self):
        with tempfile.TemporaryDirectory() as directory:
            result = Path(directory)
            (result / "benchmark.csv").write_text(samples())
            tasks = result / "tasks.tsv"
            tasks.write_text("configuration\t100\n:app:packageDebug\tEXECUTED\t1000\n")
            with self.assertRaisesRegex(ValueError, "apk.*measurements"):
                measurements(result, "apk", 0, 2)
            with self.assertRaisesRegex(ValueError, "apk.*task log"):
                measurements(result, "apk", 1, 1)

    def test_should_reject_invalid_or_skipped_apk_measurements(self):
        with tempfile.TemporaryDirectory() as directory:
            result = Path(directory)
            sample = result / "benchmark.csv"
            sample.write_text(samples())
            tasks = result / "tasks.tsv"
            tasks.write_text("configuration\t100\n:app:packageDebug\tUP-TO-DATE\t1\n")
            with self.assertRaisesRegex(ValueError, "apk.*package"):
                measurements(result, "apk", 0, 1)
            tasks.write_text("configuration\t100\n:app:packageDebug\tEXECUTED\t100\n")
            sample.write_text(sample.read_text().replace("3000", "NaN"))
            with self.assertRaisesRegex(ValueError, "apk.*duration"):
                measurements(result, "apk", 0, 1)

    def test_should_reject_invalid_configuration_and_task_durations(self):
        with tempfile.TemporaryDirectory() as directory:
            result = Path(directory)
            (result / "benchmark.csv").write_text(samples())
            for config, package in (("NaN", 50), (-1, 50), (250, -1)):
                with self.subTest(config=config, package=package):
                    (result / "tasks.tsv").write_text(
                        f"configuration\t{config}\n:app:packageDebug\tEXECUTED\t{package}\n"
                    )
                    with self.assertRaisesRegex(ValueError, "apk.*duration"):
                        measurements(result, "apk", 0, 1)

    def test_should_reject_an_unchanged_native_build_given_a_body_edit(self):
        with tempfile.TemporaryDirectory() as directory:
            result = Path(directory)
            (result / "benchmark.csv").write_text(samples("iOS simulator rebuild after a Kotlin body edit"))
            (result / "tasks.tsv").write_text(
                "configuration\t100\n:data:api:compileKotlinIosSimulatorArm64\tUP-TO-DATE\t1\n"
                ":framework:linkDebugFrameworkIosSimulatorArm64\tEXECUTED\t200\n"
            )

            with self.assertRaisesRegex(ValueError, "ios-body.*compile"):
                measurements(result, "ios-body", 0, 1)


class ConsumerTest(unittest.TestCase):
    def test_should_use_the_published_snapshot_for_the_root_plugin_and_codegen(self):
        with tempfile.TemporaryDirectory() as directory:
            project = Path(directory) / "ios-shared"
            create(project, "ios-shared")
            catalog = tomllib.loads((project / "gradle/libs.versions.toml").read_text())
            version = catalog["versions"]["benchmark"]
            self.assertEqual(SNAPSHOT_VERSION, version)
            self.assertTrue(version.endswith("-SNAPSHOT"), version)
            self.assertIn("alias(libs.plugins.benchmark.root)", (project / "build.gradle.kts").read_text())
            for entry in (
                catalog["plugins"]["benchmark-root"],
                catalog["libraries"]["codegen-annotations"],
                catalog["libraries"]["codegen-processor"],
            ):
                self.assertEqual("benchmark", entry["version"]["ref"])

    @patch("subprocess.check_output")
    def test_should_reject_an_apk_that_only_references_a_feature(self, analyze):
        with tempfile.TemporaryDirectory() as directory:
            apk = Path(directory) / "sample.apk"
            with ZipFile(apk, "w") as output:
                names = ["example.demo.ProbeKt", "sample.SharedKt", *(f"sample.Feature{i}Kt" for i in range(1, 9))]
                output.writestr("classes.dex", "".join("L" + n.replace(".", "/") + ";" for n in names))
            analyze.return_value = "\n".join(f"C d 1\t1\t100\t{n}" for n in names if n != "sample.Feature1Kt")
            analyze.return_value += "\nC r 1\t1\t100\tsample.Feature1Kt"
            with self.assertRaisesRegex(ValueError, "Feature1Kt"):
                verify_apk(apk)
            analyze.return_value += "\nC d 1\t1\t100\tsample.Feature1Kt"
            verify_apk(apk)

    @patch("subprocess.check_output", return_value="")
    def test_should_use_android_home_when_path_contains_another_sdk(self, analyze):
        with tempfile.TemporaryDirectory() as directory:
            sdk = Path(directory)
            tool = sdk / "cmdline-tools/latest/bin/apkanalyzer"
            tool.parent.mkdir(parents=True)
            for executable in (tool, sdk / "apkanalyzer"):
                executable.touch()
                executable.chmod(0o755)
            with patch.dict(os.environ, ANDROID_HOME=directory, PATH=directory):
                with self.assertRaisesRegex(ValueError, "APK is missing"):
                    verify_apk(sdk / "fixture.apk")
            self.assertEqual(tool, Path(analyze.call_args.args[0][0]))

    def test_should_reject_a_framework_without_the_generated_bindings(self):
        with tempfile.TemporaryDirectory() as directory:
            with self.assertRaisesRegex(ValueError, "bindings"):
                framework_files(Path(directory), "metadata")

    def test_should_create_a_private_six_presenter_fixture_given_a_native_body_scenario(self):
        with tempfile.TemporaryDirectory() as directory:
            project = Path(directory) / "ios-body"
            create(project, "ios-body")
            source = project / "data/api/src/commonMain/kotlin/Answer.kt"
            self.assertIn("fun answer(): Int = 17", source.read_text())
            self.assertEqual(6, len(list(project.glob("features/*/presenter/build.gradle.kts"))))
            self.assertNotIn("mavenLocal()", (project / "settings.gradle.kts").read_text())
