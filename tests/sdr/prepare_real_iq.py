#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Prepare public RTL-SDR IQ recordings for tests/sdr/test_listen_real.py (needs numpy + scipy; not used by the app).

Sources (IQEngine public database, https://www.iqengine.org; raw data via the .sigmf-data route):
  analog_FM_France            RTL-SDR, cf32, 1.92 MS/s, centre 96.9 MHz, CC BY-SA, Jean-Michel Friedt
                              (two adjacent analog wideband FM stations with stereo and RDS)
  space/NOAA18-APT-137M9125CF-100K0FS-20201213-0934EST
                              RTL-SDR V3, cf32, 100 kS/s, centre 137.9125 MHz, CC BY 4.0, Gary Schafer - Signal Galaxies Unlimited
                              (NOAA-18 APT, analog FM with a 2400 Hz AM sub-carrier)
Raw downloads (first N bytes only): curl -s <url>.sigmf-data | head -c N > <name>.cf32
Output: interleaved float32 IQ at rates the native demod accepts (12000 * 2^k):
  fm_france_768k.cf32 (first 6 s, resampled 2/5), noaa18_96k.cf32 (seconds 300..340 of the file, where the pass is strongest, resampled 24/25).
"""
import sys
from pathlib import Path
import numpy as np
from scipy.signal import resample_poly

d = Path(sys.argv[1] if len(sys.argv) > 1 else "/workspace/listen-real-data/usb-iq")
for src, dst, up, down in [("analog_FM_France_first6s.cf32", "fm_france_768k.cf32", 2, 5),
                           ("noaa18_apt_first340s.cf32", "noaa18_96k.cf32", 24, 25)]:
    x = np.fromfile(d / src, np.complex64)
    if src.startswith("noaa"):
        x = x[300 * 100000:340 * 100000]
    y = resample_poly(x, up, down).astype(np.complex64)
    y.tofile(d / dst)
    print(dst, len(y), "samples")
