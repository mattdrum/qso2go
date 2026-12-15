#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Use the same CMake source list and shared library as CW/PSK regression."""
from pathlib import Path
import subprocess
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from cwpsk import build_host


def build():
    library, _ = build_host.build()
    cli = library.with_name("skim_cli")
    subprocess.run(["g++", "-std=c++17", "-O3", "-Wall", "-Wextra",
                    "-I", build_host.NATIVE, Path(__file__).with_name("skim_cli.cc"),
                    "-L", library.parent, "-lqso2gocwpskhost", "-Wl,-rpath,$ORIGIN",
                    "-o", cli], check=True)
    return library, cli


if __name__ == "__main__":
    print(*build(), sep="\n")
