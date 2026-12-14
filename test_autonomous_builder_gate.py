#!/usr/bin/env python3
"""Gate tests for tools/autonomous_builder.py.

Run with: python3 -m unittest test_autonomous_builder_gate -v

The builder used to accept generated code on an LLM score and push it to main
without ever compiling it. These tests pin the new rule: compile + test is the
only acceptance gate, and a failed candidate is rolled back, not committed.
"""

import importlib.util
import logging
import tempfile
import unittest
from pathlib import Path

REPO = Path(__file__).resolve().parent
SPEC = importlib.util.spec_from_file_location(
    "autonomous_builder_under_test", REPO / "tools" / "autonomous_builder.py"
)
builder_module = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(builder_module)


class VerifyBuildTests(unittest.TestCase):
    def test_all_checks_green(self):
        builder = builder_module.AutonomousPhaseBuilder(None, logging.getLogger("t"))
        seen = []

        def runner(tasks):
            seen.append(tasks)
            return True, "ok"

        ok, detail = builder.verify_build(runner)
        self.assertTrue(ok)
        self.assertIn("passed", detail)
        self.assertEqual(seen, [(":app:testDebugUnitTest",), (":app:assembleDebug",)])

    def test_first_failing_check_rejects_and_stops(self):
        builder = builder_module.AutonomousPhaseBuilder(None, logging.getLogger("t"))
        calls = []

        def runner(tasks):
            calls.append(tasks)
            if tasks == (":app:testDebugUnitTest",):
                return False, "e: Test failed: Expected 3 but was 2"
            return True, "ok"

        ok, detail = builder.verify_build(runner)
        self.assertFalse(ok)
        self.assertIn("unit tests failed", detail)
        self.assertIn("Expected 3 but was 2", detail)
        self.assertEqual(len(calls), 1, "must not run later checks after a failure")


class AcceptanceTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)
        (self.root / "generated").mkdir()
        self.target = self.root / "generated" / "Generated.kt"
        self.target.write_text("// original", encoding="utf-8")
        self.old_base = builder_module.BASE_DIR
        builder_module.BASE_DIR = self.root

    def tearDown(self):
        builder_module.BASE_DIR = self.old_base
        self.tmp.cleanup()

    def make_builder(self, build_ok):
        builder = builder_module.AutonomousPhaseBuilder(
            None, logging.getLogger("t"), max_attempts=1
        )
        self.commits = []
        self.lessons = []
        builder.extract_phase_spec = lambda phase_id: "spec"
        builder.is_phase_completed = lambda phase_id: False
        builder.static_inspection = lambda files: (True, [])
        builder.llm_self_review = lambda *args: (False, 10, ["bad review"])
        builder.generate_phase_files = lambda *args: {
            "generated/Generated.kt": "// generated candidate"
        }
        builder.verify_build = lambda: (
            build_ok,
            "green" if build_ok else "unit tests failed: boom",
        )
        builder.record_lesson = lambda phase, rule, outcome: self.lessons.append(
            (phase, outcome)
        )
        builder.commit_and_push = lambda phase, title: self.commits.append(phase)
        return builder

    def test_failed_build_rolls_back_and_never_commits(self):
        builder = self.make_builder(build_ok=False)
        accepted = builder.execute_phase("TEST", "Test Phase")

        self.assertFalse(accepted)
        self.assertEqual(self.commits, [])
        self.assertEqual(self.lessons, [("TEST", "build_failed")])
        self.assertEqual(
            self.target.read_text(encoding="utf-8"),
            "// original",
            "candidate code must be rolled back",
        )

    def test_green_build_commits_even_when_review_score_is_low(self):
        builder = self.make_builder(build_ok=True)
        accepted = builder.execute_phase("TEST", "Test Phase")

        self.assertTrue(accepted)
        self.assertEqual(self.commits, ["TEST"])
        self.assertEqual(self.lessons, [("TEST", "success")])
        self.assertEqual(
            self.target.read_text(encoding="utf-8"),
            "// generated candidate",
        )


if __name__ == "__main__":
    unittest.main()
