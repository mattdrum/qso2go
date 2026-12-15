#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Rebuilds the prebuilt single-precision FFTW (libfftw3f.so) used by the FT8
# decoder for the 32-bit ARM and x86_64 ABIs. FFTW 3.3.10 is GPL-2.0-or-later;
# source: https://www.fftw.org/fftw-3.3.10.tar.gz
# (sha256 56c932549852cddcfafdab3820b0200c7742675be92179e59e6215b340e26467).
# Usage: tools/build_fftw_android.sh <fftw-3.3.10 source dir> [abi...]
set -euo pipefail
SRC=$(cd "$1" && pwd); shift
ABIS=${*:-armeabi-v7a x86_64}
ROOT=$(cd "$(dirname "$0")/.." && pwd)
NDK=${ANDROID_NDK_HOME:-$ANDROID_HOME/ndk/26.3.11579264}
CMAKE=${CMAKE:-$ANDROID_HOME/cmake/3.22.1/bin/cmake}
for ABI in $ABIS; do
  case $ABI in
    armeabi-v7a) SIMD="" ;;  # FFTW 3.3.10 CMake has no NEON switch: scalar codelets
    x86_64) SIMD="-DENABLE_SSE=ON -DENABLE_SSE2=ON" ;;
    arm64-v8a) SIMD="" ;;
    *) SIMD="" ;;
  esac
  B=$(mktemp -d)
  "$CMAKE" -S "$SRC" -B "$B" -G Ninja -DCMAKE_MAKE_PROGRAM="$ANDROID_HOME/cmake/3.22.1/bin/ninja" \
    -DCMAKE_TOOLCHAIN_FILE="$NDK/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI=$ABI -DANDROID_PLATFORM=26 -DCMAKE_BUILD_TYPE=Release \
    -DENABLE_FLOAT=ON -DBUILD_SHARED_LIBS=ON -DBUILD_TESTS=OFF -DENABLE_THREADS=OFF $SIMD \
    -DCMAKE_SHARED_LINKER_FLAGS="-Wl,-z,max-page-size=16384" > "$B/configure.log"
  "$CMAKE" --build "$B" --target fftw3f -j"$(nproc)" > "$B/build.log"
  mkdir -p "$ROOT/app/src/main/jniLibs/$ABI"
  cp "$B/libfftw3f.so" "$ROOT/app/src/main/jniLibs/$ABI/libfftw3f.so"
  "$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" --strip-unneeded "$ROOT/app/src/main/jniLibs/$ABI/libfftw3f.so"
  echo "$ABI: $(stat -c %s "$ROOT/app/src/main/jniLibs/$ABI/libfftw3f.so") bytes"
done
