#!/usr/bin/env python3
"""Build the app's FT8 decoder and a WAV CLI for the Linux host."""
import os
from pathlib import Path
import re
import subprocess

ROOT = Path(__file__).resolve().parents[2]
NATIVE = ROOT / "app/src/main/cpp"
VENDOR = ROOT / "third_party"


def ft8_sources() -> list[Path]:
    cmake = (NATIVE / "CMakeLists.txt").read_text()
    entries = re.search(r"set\(FT8_SOURCES\s+([^)]*)\)", cmake).group(1)
    sources = []
    for entry in entries.split():
        if entry.startswith("${FT8}/"):
            sources.append(VENDOR / "ft8mon" / entry.removeprefix("${FT8}/"))
        else:
            sources.append(NATIVE / entry)
    return sources


def build() -> tuple[Path, Path]:
    output = (Path(os.environ.get("TMPDIR") or "/tmp") / "qso2go-ft8-host").resolve()
    output.mkdir(parents=True, exist_ok=True)
    library = output / "libqso2goft8host.so"
    cli = output / "ft8_cli"
    includes = ["-I", VENDOR / "ft8mon", "-I", VENDOR / "pocketfft"]
    sources = ft8_sources()
    # Match CMake optimization on the decoder sources for timed host runs.
    c_objects = []
    for source in sources:
        if source.suffix == ".c":
            obj = output / (source.stem + ".o")
            subprocess.run(["gcc", "-O3", "-fPIC", *includes, "-c", source, "-o", obj],
                           check=True)
            c_objects.append(obj)
    subprocess.run(
        ["g++", "-std=c++20", "-O3", "-fPIC", "-shared", "-pthread", *includes,
         *(source for source in sources if source.suffix != ".c"), *c_objects,
         "-Wl,--no-undefined", "-o", library],
        check=True,
    )
    subprocess.run(
        ["gcc", "-O2", Path(__file__).with_name("ft8_cli.c"), "-L", output,
         "-lqso2goft8host", "-Wl,-rpath,$ORIGIN", "-o", cli],
        check=True,
    )
    return library, cli


if __name__ == "__main__":
    for path in build():
        print(path)
