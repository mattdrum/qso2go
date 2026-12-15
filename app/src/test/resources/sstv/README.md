# Real-recording SSTV regression data

`SstvRealRecordingTest` decodes real third-party SSTV recordings. The audio is **not** in this repository
(the ISS recordings carry no explicit license), so the test is skipped when the files are absent.
Put the 12 kHz WAVs in `$QSO2GO_SSTV_REAL_DIR` (default `/workspace/sstv-real-data`).

| Test file (12 kHz mono 16-bit) | Origin | Mode | sha256 of the 12 kHz WAV |
|---|---|---|---|
| iss_pd180_gagarin_12k.wav | ISS SSTV, 2015-04-12 04:28 UTC, "80th Yuri Gagarin image 5" | PD 180 | d9f741249f1b1f81f96e91423ec3004f89e70a9f3c0c3a36cbf51c6f0b2bba41 |
| iss_pd180_astros_qrm_12k.wav | ISS SSTV, 2016-04-12 21:34 UTC, "ARISS 1st QSO Astros and Kids image 9" (2.2 kHz interference carrier, timing slip near line 300) | PD 180 | eadacd10587b9a0ddf205e5de80ab6bae452e5aa48593b70bf0acf6bf4a8589f |
| iss_pd120_ariss20_12k.wav | ISS SSTV, 2017-07-23 02:46 UTC, "ARISS 20 Year image 1" | PD 120 | 04f4f55910a602a5f61e5a96db62a41f01fbc07a707accd6cc3459b27db2bef0 |
| qsstv_martin1_sunset_12k.wav | Wikimedia Commons "SSTV sunset audio.ogg" by Mysid (QSSTV, Martin M1; CC BY-SA 3.0 / GFDL / CC BY 2.5) | Martin 1 | 5ea6d1f1d65219ed278479816b22736bc73094024e8410fce2e28c720a9d7ad8 |

Originals:
- ISS recordings: Space Comms (KG4AKV), "ISS SSTV Audio Recordings", https://spacecomms.wordpress.com/iss-sstv-audio-recordings/ ,
  `ISS_SSTV_Audio_Recordings_Space_Comms_KG4AKV_mp3.zip`, sha256 9a45d16ac1b4f9770c362fb5860b46bb4e55558521856cb37d81039b3cd51d99.
  Converted with `ffmpeg -i x.mp3 -ac 1 -ar 22050 y.wav`, then `sox y.wav -r 12000 -b 16 out.wav`.
- Sunset: https://commons.wikimedia.org/wiki/File:SSTV_sunset_audio.ogg , sha256 of the .ogg 5ac973d5626ca4c062cc3c5c31f14af8ab1878e6afefee0d068cf166a7d1f93b.

`robot36_ref_*.txt` are 20x16-pixel block means (32 x 31 blocks, R G B) of the image that Robot36 v2.18
(https://github.com/xdsopl/robot36, 0BSD) decodes from the same file. They are far too coarse to reconstruct the picture;
the test requires our decoder's block means to stay within a few levels of them.
