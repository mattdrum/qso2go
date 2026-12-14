#!/usr/bin/env python3
"""Build the app's FT8 and FT4 decoders and a WAV CLI for the Linux host."""
import os
from pathlib import Path
import re
import subprocess

ROOT = Path(__file__).resolve().parents[2]
NATIVE = ROOT / "app/src/main/cpp"
VENDOR = ROOT / "third_party"


def decoder_sources(group: str, vendor: str) -> list[Path]:
    cmake = (NATIVE / "CMakeLists.txt").read_text()
    entries = re.search(rf"set\({group}_SOURCES\s+([^)]*)\)", cmake).group(1)
    sources = []
    prefix = "${" + group + "}/"
    for entry in entries.split():
        if entry.startswith(prefix):
            sources.append(VENDOR / vendor / entry.removeprefix(prefix))
        else:
            sources.append(NATIVE / entry)
    return sources


def build() -> tuple[Path, Path]:
    output = (Path(os.environ.get("TMPDIR") or "/tmp") / "qso2go-ft8-host").resolve()
    output.mkdir(parents=True, exist_ok=True)
    library = output / "libqso2goft8host.so"
    cli = output / "ft8_cli"
    includes = ["-I", VENDOR / "ft8mon", "-I", VENDOR / "pocketfft"]
    ft4 = decoder_sources("FT4", "ft8_lib")
    sources = decoder_sources("FT8", "ft8mon") + ft4
    # Match CMake optimization on the decoder sources for timed host runs.
    c_objects = []
    for source in sources:
        if source.suffix == ".c":
            obj = output / (source.stem + ".o")
            flags = ["-I", VENDOR / "ft8_lib", "-Dldpc_decode=qso2go_ft4_ldpc_decode"] if source in ft4 else []
            subprocess.run(["gcc", "-O3", "-fPIC", *includes, *flags, "-c", source, "-o", obj],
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
