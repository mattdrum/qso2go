# Robot36 (design reference for the SSTV decoder)

- Project: https://github.com/xdsopl/robot36 (version 2.18 studied), by Ahmet Inan (xdsopl)
- License: 0BSD (see LICENSE in this folder). 0BSD needs no attribution; it is given here as a courtesy.
- Used for: the SSTV receive decoder in `app/src/main/java/com/drummonds/qso2go/sstv/`. It is a Kotlin implementation that follows Robot36's design: FM demodulation, sync-pulse grouping by pulse width and scan-line length, VIS header detection, scan-line period tracking for slant correction, and the Robot, Martin, Scottie, PD and Wraase mode tables.
- No Robot36 source files are vendored; only this notice and the license text are kept here.
