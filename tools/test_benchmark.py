"""Regression tests for the measurement and decision rules, without a device."""
import random
import unittest
from unittest.mock import patch

import baseline
from benchmark import device, report, windows
from benchmark_runtime import resources, assessment_exit


def trial(value):
    tree = [{"pid": 1, "name": "lute.exe", "rss": 100, "cpu": 1}]
    return dict(done=True, before=tree, after=tree, startup_ms=value, library_ms=value,
                navigation_ms=[value]*20, board_ms=[value]*20, idle_seconds=15,
                rss_mib=value, idle_cpu_pct=value)


def dataset():
    data = dict(reference_commit=baseline.COMMIT, fixture={"games": 1000}, events=20, requested_pairs=10)
    for platform in ("windows", "android"):
        data[platform] = dict(verified=True, packages={"reference": {"bytes": 1}, "rewrite": {"bytes": 2}},
                              pairs=[dict(reference=trial(i+2), rewrite=trial(i+1)) for i in range(10)])
    return data


class BenchmarkTests(unittest.TestCase):
    def test_power_requests_nest_and_restore_after_failure(self):
        continuous = 0x80000000
        state = continuous

        def request(flags):
            nonlocal state
            previous = state
            if flags & continuous:
                state = flags
            return previous

        with patch.object(windows, "execution_state", return_value=request):
            with windows.awake():
                self.assertEqual(state, continuous | 1)
                with self.assertRaises(ValueError):
                    with windows.visible_desktop():
                        self.assertEqual(state, continuous | 3)
                        raise ValueError("probe failed")
                self.assertEqual(state, continuous | 1)
            self.assertEqual(state, continuous)
            state = continuous | 2
            with windows.awake():
                self.assertEqual(state, continuous | 3)
            self.assertEqual(state, continuous | 2)

    def test_seed_requires_exact_database_and_explicit_success(self):
        digest = "7" * 64
        reply = "INSTRUMENTATION_RESULT: fixture_sha256=" + digest + "\nINSTRUMENTATION_CODE: -1"
        self.assertTrue(device.seeded(reply, digest))
        self.assertFalse(device.seeded(reply, "3" * 64))
        self.assertFalse(device.seeded(reply.replace("-1", "0"), digest))
        self.assertFalse(device.seeded("INSTRUMENTATION_RESULT: shortMsg=Process crashed.\nINSTRUMENTATION_CODE: 0", digest))
        self.assertFalse(device.seeded("", digest))

    def test_advisory_verdict_requires_measurements(self):
        data = dataset()
        for pair in data["windows"]["pairs"]:
            pair["rewrite"]["startup_ms"] = 5000
        summary = report.analyze(data)
        self.assertEqual(summary["status"], "regression")
        self.assertEqual(assessment_exit(summary, "both"), 0)
        data.pop("android")
        self.assertEqual(assessment_exit(report.analyze(data), "both"), 2)

    def test_no_allowance_or_offset(self):
        data = dataset()
        self.assertEqual(report.analyze(data)["status"], "pass")
        for pair in data["android"]["pairs"]:
            pair["rewrite"]["idle_cpu_pct"] = pair["reference"]["idle_cpu_pct"] + 0.001
        summary = report.analyze(data)
        self.assertEqual(summary["status"], "regression")
        self.assertEqual(summary["platforms"]["windows"]["status"], "pass")

    def test_ambiguous_and_short(self):
        for values in ([0]*10, [-2, 1]*5, [-1]*9):
            row = report.assess([(10, 10+x) for x in values], True, random.Random(1))
            self.assertEqual(row["status"], "inconclusive")

    def test_incomplete(self):
        data = dataset()
        data.pop("android")
        sample = data["windows"]["pairs"][0]["rewrite"]
        sample["board_ms"].pop()
        sample["after"] = [{"name": "java.exe"}]
        result = report.analyze(data)
        self.assertEqual(result["status"], "inconclusive")
        for key in ("board_p95_ms", "idle_cpu_pct", "rss_mib"):
            self.assertEqual(result["platforms"]["windows"]["metrics"][key]["status"], "inconclusive")

    def test_invalid_evidence(self):
        data = dataset()
        data["windows"]["pairs"][3]["rewrite"]["done"] = False
        data["android"]["verified"] = False
        for platform in report.analyze(data)["platforms"].values():
            self.assertEqual(platform["status"], "inconclusive")
        data = dataset()
        data["reference_commit"] = "different"
        self.assertEqual(report.analyze(data)["status"], "inconclusive")

    def test_counters(self):
        before = [device.sample("3 1 1024 0:01.00 main"), device.sample("4 3 2048 0:00.50 engine")]
        after = [dict(p, cpu=p["cpu"]+.25) for p in before]
        sample = dict(before=before, after=after, idle_seconds=10)
        resources(sample)
        self.assertEqual(sample["rss_mib"], 3)
        self.assertEqual(sample["idle_cpu_pct"], 5)
        changed = dict(before=before, after=after[:1], idle_seconds=10)
        resources(changed)
        self.assertIn("resource_error", changed)

    def test_nearest_rank(self):
        self.assertEqual(report.percentile(range(1, 21), .95), 19)


if __name__ == "__main__":
    unittest.main()
