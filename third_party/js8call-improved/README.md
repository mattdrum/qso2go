# JS8Call-improved decoder

Pinned from JS8Call-improved `7fd8ecd`. These files are the JS8 decoder used by the phone build. They stay GPL-3.0-or-later. Do not relicense them.

`JS8_Mode/JS8.cpp` is the upstream decoder. The only local change is skipping `#include "JS8.moc"` when `QSO2GO_JS8CALL_NO_MOC` is set, so the phone can call `DecodeMode` without Qt. The decode math is unchanged. The Qt thread wrapper is not used.

Boost headers are the include closure required by that file. Eigen is the copy shipped with that pin. `app/src/main/jniLibs/arm64-v8a/libfftw3f.so` is float FFTW built for the phone; its GPL notice is `FFTW-COPYING` in this directory.
