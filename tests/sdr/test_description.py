# SPDX-License-Identifier: GPL-3.0-or-later
import json
from pathlib import Path
import subprocess
import tempfile
import unittest


class DescriptionTest(unittest.TestCase):
    def test_descriptors_are_escaped_and_rates_are_dsp_safe(self):
        here = Path(__file__).resolve().parent
        src = here.parents[1] / "app/src/main/cpp/sdr"
        with tempfile.TemporaryDirectory() as tmp:
            cli = Path(tmp) / "describe"
            subprocess.run(["cc", "-std=c11", "-Wall", "-Wextra", "-Werror", "-I", src,
                            here / "description_cli.c", src / "iq_description.c", "-o", cli], check=True)
            info = json.loads(subprocess.check_output([cli]))
        self.assertEqual(info["manufacturer"], 'A"B')
        self.assertEqual(info["product"], "USB\nSDR")
        self.assertEqual(info["serial"], "\\001")
        self.assertEqual(info["gains"], [-99, 71])
        self.assertEqual(info["capabilities"], ["tunerGain", "ppm"])
        self.assertEqual(info["antennas"], [])
        self.assertEqual(info["sampleRates"], [12000 << 7, 12000 << 8])
