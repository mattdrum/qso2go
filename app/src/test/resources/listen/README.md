# Real recordings for the listen / USB SDR demod tests

None of the audio or IQ is in the repository (third-party off-air content, large). Tests skip when the files are absent.
Directory: env `QSO2GO_LISTEN_REAL_DIR`, default `/workspace/listen-real-data`. The test is `tests/sdr/test_listen_real.py`
(run with `python3 tests/sdr/test_listen_real.py`): it builds the host CLI of the native demod (`app/src/main/cpp/sdr/iq_demod.c`, the
one demod the app uses on USB SDRs) and feeds it these recordings.

## 1. KiwiSDR pairs (HF, public receivers)
Each pair was recorded at the same time from the same public KiwiSDR with two websocket connections
(kiwirecorder from github.com/jks-prv/kiwiclient, user name qso2go-test, 12 kHz, 16-bit):
- `<tag>_iq.wav`: stereo IQ (mode iq, passband -5000..+5000 Hz) centred on the dial frequency;
- `<tag>_<mode>.wav`: mono audio from the receiver's own demodulator (usb 300..2700, lsb -2700..-300, am +-4500, cw 350..850 Hz).
The two connections start up to about 25 s apart, so the test searches the lag. Captured 2026-12-14 (evening, America/New_York).
Receivers: DL8LAS 46.128.99.104:8073, SK2HG 193.10.1.36:8073 (public, no login).
The IQ is upsampled to 24 kHz (the native demod needs >= 24 kHz), demodulated, and compared with the Kiwi audio by AGC- and
phase-independent features (log band energies per 40 ms frame) at the best lag; chance level is the best score far from that lag.
The Kiwi cw mode is a 350..850 Hz passband relative to the dial, so it is compared with our CW demod fed a carrier 600 Hz above the centre.
The CW captures contain band noise and weak signals rather than a clean keyed signal.

| tag | receiver | mode | dial kHz | finished (UTC) |
|---|---|---|---|---|
| lsb3600 | DL8LAS | lsb | 3600 | 2026-12-15T03:47:03Z |
| lsb3650 | DL8LAS | lsb | 3650 | 2026-12-15T03:49:01Z |
| usb7130 | SK2HG | usb | 7130 | 2026-12-15T03:54:13Z |
| am1296 | DL8LAS | am | 1296 | 2026-12-15T03:54:38Z |
| cw3530 | SK2HG | cw | 3530 | 2026-12-15T03:55:00Z |
| cw7030 | SK2HG | cw | 7030 | 2026-12-15T04:08:09Z |
| cwibD14100 | DL8LAS | cw | 14100 | 2026-12-15T04:07:27Z |

sha256  file  bytes
```
11a06464fb75c2651896cc6dd1309b0e653cc59f433b35cc2f66ddf556766126 lsb3600_iq.wav 2881580
3f1818397e8a716d7363ae95ee2b9992ec52dcec5829fc1f551add6944dce4d3 lsb3600_lsb.wav 1445932
7391262f7616d2c4e71e14f297f1dfaf478c8c351d3fa72fd482c5af6eec5027 lsb3650_iq.wav 2160684
73c0bff0851d5ccda2bbf7ce599be8d02d1618e624860108730226a35179aff4 lsb3650_lsb.wav 1085484
254f77f69ba39477d5e2b7936047ae1f1618c2b9b8e5c5fc19645a0bb9d45618 usb7130_iq.wav 2160684
0118c50b5ed0864664c01d99c4f4b80a9da63fb1646e4e30b17cdbcfc6c85702 usb7130_usb.wav 1085484
f4b4d5cb01375b7a5b7585b83cc2afdcc1b749c2825184954a9cd0be8160e54d am1296_iq.wav 2160684
f36c207bcce4d0a073324848fbd0a7d9797720547edcab4ee88b3044e8141243 am1296_am.wav 1085484
6f5a8ddde0717588cc52db2ec32c292f9cb01d48367a0ac00575316509246abf cw3530_iq.wav 2160684
7cc2dcf3a20ad3dd96b7614b0d03456c312a72d0cec957dfd2777a77f297b457 cw3530_cw.wav 1085484
0e72d9bcbdf27cd857ba915ea4e6c8f7c576e5587a948296a5b33c2f284d9a1b cw7030_iq.wav 1923116
30f473923b3565e08facc40d9e9a538edaaed9360b8066869a99c7cf1d497e32 cw7030_cw.wav 966700
03be01ef38643993133c106c5120e664c543189bfdba3cd82616e314981b5785 cwibD14100_iq.wav 1921068
1ea8e5ea6f9bec65cc5a9dd2f67665d924e294ca1fa8ebf8d0cc5cb41f80639b cwibD14100_cw.wav 966700
```

## 2. Public RTL-SDR recordings (subdirectory `usb-iq/`)
Downloaded from the IQEngine public database (https://www.iqengine.org, route `/api/datasources/local/local/<path>.sigmf-data`, first N bytes only)
and prepared by `tests/sdr/prepare_real_iq.py` (numpy + scipy; resamples to rates the native demod accepts):
- `analog_FM_France` - RTL-SDR, cf32, 1.92 MS/s, 96.9 MHz, licence CC BY-SA, author Jean-Michel Friedt (two adjacent analog wideband FM
  stations with stereo and RDS). First 6 s used (`analog_FM_France_first6s.cf32`), resampled 2/5 to 768 kS/s. Check: the native WFM output
  matches an independent numpy/scipy FM receiver (waveform correlation 0.9994).
- `space/NOAA18-APT-137M9125CF-100K0FS-20201213-0934EST` - RTL-SDR V3 with dipole, cf32, 100 kS/s, 137.9125 MHz, licence CC BY 4.0,
  Gary Schafer - Signal Galaxies Unlimited (NOAA-18 APT: FM with a 2400 Hz AM sub-carrier). First 340 s downloaded
  (`noaa18_apt_first340s.cf32`), seconds 300..340 used (the strong part of the pass), resampled 24/25 to 96 kS/s. Check: the native NFM demod
  puts a 2400 Hz sub-carrier 30 dB above its neighbours and its envelope repeats every 0.50 s (2 lines/s).

sha256  file  bytes
```
66139e51da1d68d99a20531bb4b6990697f06591698d1f8ec039911de77b3f18 analog_FM_France_first6s.cf32 92160000
6b5d06e9d7827fd9d4d9b281f56869e947dd7457936a6c17d77ec9a60bc328a4 noaa18_apt_first340s.cf32 272000000
6f0a50eeba9046030bf22f752148304f5f82040206d432634b44aafb7c1cf63a fm_france_768k.cf32 36864000
f6fbf9c046076b847be4049b3e3c94b7210f75a113f2bd781b55e98e2560f0ce noaa18_96k.cf32 30720000
```

NFM from a real FM voice signal and SSB/AM/CW from an RTL-SDR or SDRplay were not available; HF modes are covered by the Kiwi pairs above.
