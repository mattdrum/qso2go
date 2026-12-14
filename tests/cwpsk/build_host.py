#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Build the native text-mode decoder and WAV CLI for the Linux host."""
import os
from pathlib import Path
import re
import subprocess

ROOT = Path(__file__).resolve().parents[2]
NATIVE = ROOT / "app/src/main/cpp"
FLDIGI = ROOT / "third_party/fldigi"


def build() -> tuple[Path, Path]:
    output = (Path(os.environ.get("TMPDIR") or "/tmp") / "qso2go-cwpsk-host").resolve()
    output.mkdir(parents=True, exist_ok=True)
    library, cli = output / "libqso2gocwpskhost.so", output / "cwpsk_cli"
    cmake = (NATIVE / "CMakeLists.txt").read_text()
    entries = re.search(r"set\(TEXTMODE_SOURCES\s+([^)]*)\)", cmake).group(1)
    sources = [FLDIGI / name.removeprefix("${FLDIGI}/") if name.startswith("${FLDIGI}/")
               else NATIVE / name for name in entries.split()]
    flags = ["g++", "-std=c++17", "-O3", "-Wall", "-Wextra", "-I", NATIVE]
    subprocess.run([*flags, "-I", FLDIGI, "-I", ROOT / "third_party/pocketfft",
                    "-fPIC", "-shared", "-pthread", *sources, "-Wl,--no-undefined",
                    "-o", library], check=True)
    subprocess.run([*flags, Path(__file__).with_name("cwpsk_cli.cc"), "-L", output,
                    "-lqso2gocwpskhost", "-Wl,-rpath,$ORIGIN", "-o", cli], check=True)
    return library, cli


if __name__ == "__main__":
    for path in build():
        print(path)
