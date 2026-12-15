# Real KiwiSDR captures for ListenRealCaptureTest

The audio is NOT in the repository (it is third-party off-air content from public receivers and large). The test
(`listen/ListenRealCaptureTest.kt`) is skipped when the files are absent. Directory: env `QSO2GO_LISTEN_REAL_DIR`,
default `/workspace/listen-real-data`.

Each pair was recorded at the same time from the same public KiwiSDR with two websocket connections
(kiwirecorder from github.com/jks-prv/kiwiclient, user name qso2go-test, 12 kHz, 16-bit):
- `<tag>_iq.wav`: stereo IQ (mode iq, passband -5000..+5000 Hz) centred on the dial frequency;
- `<tag>_<mode>.wav`: mono audio from the receiver's own demodulator (usb 300..2700, lsb -2700..-300, am +-4500, cw 350..850 Hz).
The two connections start up to about 25 s apart, so the test searches the lag. Captured 2026-12-14 (box time, evening, America/New_York);
the UTC finish times are in the table. Receivers: DL8LAS 46.128.99.104:8073, SK2HG 193.10.1.36:8073 (public, no login).

| tag | receiver | mode | dial kHz | finished (UTC) |
|---|---|---|---|---|
| lsb3600 | DL8LAS | lsb | 3600 | 2026-12-15T03:47:03Z |
| lsb3650 | DL8LAS | lsb | 3650 | 2026-12-15T03:49:01Z |
| usb7130 | SK2HG | usb | 7130 | 2026-12-15T03:54:13Z |
| am1296 | DL8LAS | am | 1296 | 2026-12-15T03:54:38Z |
| cw3530 | SK2HG | cw | 3530 | 2026-12-15T03:55:00Z |
| cw7030 | SK2HG | cw | 7030 | 2026-12-15T04:08:09Z |
| cwibD14100 | DL8LAS | cw | 14100 | 2026-12-15T04:07:27Z |

The Kiwi cw mode is a 350..850 Hz passband relative to the dial, so it is compared with our CW demod tuned +600 Hz with a 500 Hz width.
The CW captures contain band noise and weak signals rather than a clean keyed signal; the comparison is of time-varying spectral shape.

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

Method and figures are in the test source. NFM and WFM have no real-signal test (no suitable KiwiSDR source); they are synthetic only.
