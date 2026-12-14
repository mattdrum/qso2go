# fldigi receive code

QSO2Go adapts the CW and PSK receive paths from [fldigi](https://github.com/w1hkj/fldigi)
by Dave Freese (W1HKJ) and contributors, version 4.1.23, revision
`61b97f4133c488063f3de1795c894d22d5032e8a`. The sources retain their
upstream notices. fldigi and these adaptations are GPL-3.0-or-later,
the same license as QSO2Go. See [COPYING](COPYING).

| Files | Receive code and adaptations |
| --- | --- |
| `cw.cxx` | Complex baseband envelope, adaptive noise and level estimates, hysteresis, dot/dash pair tracking, and Morse timing. The Blackman-windowed sinc is evaluated as a time-domain FIR at 1 kHz. Its cutoff scales with tracked WPM, using 1.7 times WPM divided by 1.2 in Hz, compared with fldigi's factor of 5. Initial mark and gap fitting estimates WPM before the first character is emitted. |
| `morse.cxx` | Read-only Morse lookup with fixed defaults for punctuation, accented characters and prosigns. |
| `psk.cxx`, `pskcoeff.cxx` | Single-carrier PSK receive chain with fldigi's raised-cosine decimator, second FIR, 16-step symbol clock, differential decisions, phase AFC and idle-pattern DCD. Phase coherence also drives DCD through ordinary data. |
| `pskvaricode.cxx` | fldigi's numerical Varicode receive table and decoder. Extended byte values are converted from Latin-1 to UTF-8 at the receive boundary. |
| `viterbi.cxx`, `viterbi.h` | fldigi's QPSK Viterbi decoder and K=5 polynomials, with a 24-symbol traceback to fit the one-second idle tail. |
| `receive.h` | QSO2Go's standalone receiver declarations. Each decoder owns its filter and decision state. |

The application bridge implements input resampling, streaming WAV I/O and
spectral acquisition. CW searches around the requested pitch and tracks the
local peak. PSK acquires the center of the two idle sidebands before applying
symbol phase AFC. The decoder meters are relative estimates. CW measures
the filtered envelope peak-to-noise ratio, while PSK maps differential phase
coherence to odds in dB. These readings use the decoder bandwidth and its
signal model rather than the 2500 Hz reference used by the synthetic fixtures.
