# SPDX-License-Identifier: GPL-3.0-or-later
from pathlib import Path
import subprocess
import tempfile
import unittest


class RtlConfigTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        here = Path(__file__).resolve().parent
        src = here.parents[1] / "app/src/main/cpp/sdr"
        tmp = tempfile.TemporaryDirectory()
        cls.addClassCleanup(tmp.cleanup)
        cls.cli = Path(tmp.name) / "rtl_config"
        subprocess.run(["cc", "-std=c11", "-Wall", "-Wextra", "-Werror", "-I", src,
                        here / "rtl_config_cli.c", src / "rtl_config_plan.c", "-o", cls.cli],
                       check=True)

    def configure(self, case, rc=0, error=""):
        output = subprocess.check_output([self.cli, case], text=True)
        result, message, warnings, *calls = output.strip().split("|")
        self.assertEqual((int(result), message), (rc, error))
        # Direct, manual and auto call counts, then the selected gain.
        return warnings, tuple(map(int, calls))

    def test_nearest_gain_and_skip_direct_off(self):
        self.assertEqual(self.configure("ok"), ("", (0, 1, 0, 90)))

    def test_negative_e4000_gain_is_manual(self):
        self.assertEqual(self.configure("negative"), ("", (0, 1, 0, -10)))

    def test_unchanged_ppm(self):
        self.assertEqual(self.configure("unchanged"), ("", (0, 1, 0, 90)))

    def test_optional_steps(self):
        for case, warning in [("bias", "bias-T rc=-8"), ("ppm", "freq correction rc=-7"),
                              ("direct", "direct sampling rc=-5")]:
            with self.subTest(case=case):
                self.assertEqual(self.configure(case), (warning, (int(case == "direct"), 1, 0, 90)))

    def test_unavailable_gains(self):
        for case, reason in [("empty", "empty gain list"), ("list", "gain list failed")]:
            with self.subTest(case=case):
                warning, calls = self.configure(case)
                self.assertIn(reason, warning)
                self.assertEqual(calls, (0, 0, 1, 0))

    def test_auto_recovers_manual_failure(self):
        for case, reason in [("retry-mode", "gain mode"), ("retry-gain", "set gain")]:
            with self.subTest(case=case):
                warning, calls = self.configure(case)
                self.assertIn(reason, warning)
                self.assertEqual(calls[1:3], (1, 1))

    def test_gain_mode_failure(self):
        self.configure("auto", -4, "gain mode (auto) rc=-4")
        self.configure("mode", -6, "gain mode (manual) rc=-6")

    def test_set_gain_failure(self):
        warning, calls = self.configure("gain", -9, "set gain rc=-9")
        self.assertIn("auto fallback", warning)
        self.assertEqual(calls, (0, 1, 1, 90))


if __name__ == "__main__":
    unittest.main()
