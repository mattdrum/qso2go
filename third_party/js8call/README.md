# JS8Call sources used by QRG

Pinned checkout: `a7ff1be0b389d287fdc56e2ea0d06962aa68127d` (`a7ff1be`, "Update README links and version information") from the local JS8Call tree. GPL-3.0. Notices in `COPYING` stay with these files. Do not relicense them.

QRG uses this tree for JS8 Normal receive tables and the independent encoder used to build fixtures. It is not the JS8Call GUI, and it is not a claim of JS8Call parity. Slow, Fast, and Turbo are not implemented. The phone decoder is `app/src/main/cpp/js8_decode.c`, which adapts the pinned belief-propagation, CRC, and varicode unpacking. The shared 8-FSK candidate search comes from MIT `ft8_lib`.
