import tempfile
import unittest
from pathlib import Path

from health import benchmark_run, ci_jobs, snapshot


class HealthTest(unittest.TestCase):
    def test_should_keep_each_iteration_and_the_correct_platform_given_both_artifacts(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            for platform, scenarios in (("android", ["apk"]), ("ios", ["ios-shared", "ios-simulator", "ios-body"])):
                path = root / f"build-benchmarks-{platform}/results-123/runs.csv"
                path.parent.mkdir(parents=True)
                path.write_text(
                    "scenario,iteration,total_ms,configure_build_ms,configuration_ms,script_compilation_ms,executed\n"
                    + "".join(f"{name},{index},{value},123,99,0,80\n"
                              for name in scenarios for index, value in [(2, 920), (1, 810)])
                )
            run = benchmark_run(root)
            self.assertEqual([810, 920], [row["total_ms"] for row in run["apk"]])
            self.assertEqual(123, run["ios-body"][0]["configure_build_ms"])
            self.assertEqual(99, run["ios-simulator"][0]["configuration_ms"])
            self.assertEqual(0, run["ios-shared"][0]["script_compilation_ms"])

    def test_should_reject_partial_or_invalid_measurements(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            path = root / "build-benchmarks-android/results-1/runs.csv"
            path.parent.mkdir(parents=True)
            for index, duration in [(2, "100"), (1, "-1"), (1, "NaN"), (1, "inf")]:
                with self.subTest(index=index, duration=duration):
                    path.write_text(
                        "scenario,iteration,total_ms,configure_build_ms,configuration_ms,script_compilation_ms,executed\n"
                        f"apk,{index},{duration},120,100,0,80\n"
                    )
                    with self.assertRaisesRegex(ValueError, "Invalid sample|Incomplete samples"):
                        benchmark_run(root)

    def test_should_publish_only_successful_main_jobs_and_preserve_unknown_queue_times(self):
        entry = dict(runId=12, attempt=1, headSha="abc", headBranch="main", event="push",
                     startedAt="2026-11-12T01:00:00Z", conclusion="success", durationSeconds=82, queuedSeconds=None)
        jobs = [{"name": "Build", "attempts": [
            entry, dict(entry, conclusion="failure"), dict(entry, headBranch="topic"),
            dict(entry, event="pull_request"), dict(entry, durationSeconds=None),
        ]}]
        self.assertEqual([dict(id=12, attempt=1, commit="abc", date=entry["startedAt"],
                               total_ms=82000, queue_ms=None)], ci_jobs(jobs, "2026-11-12")["Build"])

    def test_should_keep_the_live_site_given_a_missing_triggering_run(self):
        with self.assertRaisesRegex(ValueError, "run 19"):
            snapshot("2026-12-29", [{"id": 18}], [], "19")
        self.assertEqual([], snapshot("2026-12-29", [], [], None)["runs"])
        data = snapshot("2026-12-29", [{"id": 19}], [], "19")
        self.assertEqual([{"id": 19}], data["runs"])

    def test_should_export_only_the_last_30_utc_dates_in_start_order(self):
        entry = dict(runId=12, attempt=1, headSha="abc", headBranch="main", event="push",
                     conclusion="success", durationSeconds=82, queuedSeconds=0)
        jobs = [{"name": "Build", "attempts": [
            dict(entry, startedAt="2026-12-29T03:00:00Z"),
            dict(entry, startedAt="2026-12-30T00:00:00Z"),
            dict(entry, startedAt="2026-11-29T23:59:59Z"),
            dict(entry, startedAt="2026-11-30T00:00:00Z"),
        ]}]
        report = snapshot("2026-12-29", [], jobs, None)
        self.assertEqual(["2026-11-30T00:00:00Z", "2026-12-29T03:00:00Z"],
                         [row["date"] for row in report["jobs"]["Build"]])
