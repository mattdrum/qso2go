# JS8Call sources used by QRG

Pinned checkout: `a7ff1be0b389d287fdc56e2ea0d06962aa68127d` (`a7ff1be`, "Update README links and version information") from the local JS8Call tree. GPL-3.0. Notices in `COPYING` stay with these files. Do not relicense them.

QRG uses this tree for JS8 receive tables and the independent encoder used to build fixtures. It is not the JS8Call GUI, and it is not a claim of JS8Call parity. Normal, Fast, Turbo, Slow, and Ultra each have a fixture. The phone decoder is `app/src/main/cpp/js8_decode.c`. Non-Normal speeds use the pinned modified Costas arrays and their own symbol length. The shared 8-FSK candidate search for Normal comes from MIT `ft8_lib`.
