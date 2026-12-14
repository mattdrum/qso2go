# ft8mon

QRG vendors the FT8 decoder by Robert Morris (AB1HL) from
[rtmrtmrtmrtm/ft8mon](https://github.com/rtmrtmrtmrtm/ft8mon) at revision
`1b36a13`, via the QRG host bridge prototype. The unchanged MIT license in
[LICENSE.txt](LICENSE.txt) is compatible with QRG's GPL-3.0-or-later license.

- Only the decoder sources and headers are included. QRG provides the WAV
  bridge and build configuration.
- `util.cc` and `util.h` retain the prototype's removal of the libsndfile helpers
  and its use of a monotonic clock for decode deadlines.
- `unpack.cc` and `unpack.h` retain the prototype's synchronized callsign hash
  reset between slots and the explicit standard string include.
- `fft.cc` and `fft.h` replace FFTW and its planner, lock file, and diagnostics
  with double-precision pocketfft. The FFT API retains its transform sizes,
  padding and scaling, including the original 1/sqrt(N) factors on the
  real-to-full-complex forward and complex inverse transforms. Transform
  storage is per call and pocketfft caches plans under a mutex. QRG uses
  single-threaded transforms inside ft8mon's decoder workers. The analytic
  signal helper uses `size_t` for sample counts and indices.
- `ft8.cc` drops the FFTW include and planner setting. `ft8.cc` and `osd.cc`
  declare the CRC and LDPC symbols with C linkage so `libldpc.c` builds as C.
  The unused local declaration of `ldpc_decode_log` was removed.
