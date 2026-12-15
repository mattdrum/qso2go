# Third-party notices

## USB SDR input

| Component and upstream | Revision | License and text |
|---|---|---|
| [libusb](https://github.com/libusb/libusb) | v1.0.27 | LGPL-2.1-or-later · [COPYING](third_party/libusb/COPYING) |
| [librtlsdr, RTL-SDR Blog fork](https://github.com/rtlsdrblog/rtl-sdr-blog) | `81c394da3c97542734d16899d8b34c2fb62d76ba` | GPL-2.0-or-later · [COPYING](third_party/rtl-sdr-blog/COPYING) |
| [libmirisdr-6](https://github.com/BertoldVdb/libmirisdr-6) | `134a7e9ee91d074a34161b314b51b3f2cd9f6822` | GPL-2.0-or-later · [COPYING](third_party/libmirisdr-6/COPYING) |
| [msi2500-pps firmware](https://github.com/BertoldVdb/msi2500-pps) | Build `6c00726b471eb458` embedded in the libmirisdr-6 revision above | MIT · [upstream project and license](https://github.com/BertoldVdb/msi2500-pps) |

QSO2Go statically links libusb. The repository includes the full source used for the Linux/Android backend in [third_party/libusb](third_party/libusb). You can modify it and relink the `qso2gosdr` target with the [CMake build file](app/src/main/cpp/CMakeLists.txt).

QSO2Go adds `rtlsdr_open_fd()` to librtlsdr so it can open an Android USB host file descriptor through `libusb_wrap_sys_device()` with device discovery disabled.

The vendored libmirisdr-6 library is unmodified. Its [embedded firmware](third_party/libmirisdr-6/src/firmware_pps.c) identifies the build and upstream source. The firmware's separate MIT notice is available upstream.

## Other vendored components

| Directory | License text |
|---|---|
| fldigi | [GNU GPL v3](third_party/fldigi/COPYING) |
| ft8_lib | [MIT](third_party/ft8_lib/LICENSE) |
| ft8mon | [MIT](third_party/ft8mon/LICENSE.txt) |
| js8call | [GNU GPL v3](third_party/js8call/COPYING) |
| js8call-improved | [GNU GPL v3](third_party/js8call-improved/LICENSE) |
| pocketfft | [BSD 3-Clause](third_party/pocketfft/LICENSE.md) |
| wsjtx-3.0.2 | [GNU GPL v3](third_party/wsjtx-3.0.2/COPYING) |

## Prebuilt libraries

| Library | Version and source | License |
|---|---|---|
| FFTW single precision (`app/src/main/jniLibs/<abi>/libfftw3f.so`) | FFTW 3.3.10, https://www.fftw.org/fftw-3.3.10.tar.gz (sha256 56c932549852cddcfafdab3820b0200c7742675be92179e59e6215b340e26467). The armeabi-v7a and x86_64 builds are made with `tools/build_fftw_android.sh`. | GPL-2.0-or-later |

ft8mon's `unpack.cc` carries a QSO2Go change: a fallback for targets without `__int128` (armeabi-v7a).
