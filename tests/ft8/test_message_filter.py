#!/usr/bin/env python3
"""Exercise the same FT8 message filter exported by the Android bridge."""
import ctypes
import unittest

from build_host import build


class MessageFilterTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        library, _ = build()
        cls.library = ctypes.CDLL(str(library))
        cls.plausible = cls.library.qso2go_ft8_message_plausible
        cls.plausible.argtypes = [ctypes.c_char_p]
        cls.plausible.restype = ctypes.c_int

    def test_valid_messages(self):
        for text in (
            "CQ PJ4/K1ABC FK52", "K1ABC/P W9XYZ R-09", "CQ VK9XX/MM PH12",
            "3DA0XYZ 4U1ITU +03", "E51ABC T88XX RR73", "9H1ABC VP2V/W1XYZ 73",
            "CQ OH0/SM5AAA", "CQ YW18FIFA", "W9XYZ K1ABC/R R EN37",
            "K1ABC W9XYZ RRR", "K1ABC W9XYZ", "CQ  DX W9XYZ EN37",
            "CQ NA K1ABC FN42", "CQ 123 K1ABC FN42", "CQ 7 K1ABC FN42",
            "<...> N5VYS EL09", "<PJ4/K1ABC> W9XYZ -10", "  HELLO WORLD ",
            "73 GL + HNY?", "0123456789ABCDEFAB", "DE W9XYZ EN37",
            "TU; W9XYZ K1ABC R 579 MA", "W9XYZ K1ABC 599 0042",
            "WA9XYZ KA1ABC R 16A EMA", "<PA3XYZ> <G4ABC/P> R 590003 IO91NP",
            "K1ABC RR73; W9XYZ <KH1/KH7Z> -12",
        ):
            with self.subTest(text=text):
                self.assertEqual(self.plausible(text.encode()), 1)

    def test_implausible_messages(self):
        for text in (
            "865OCC/R 0H4SNX HA64", "3G3WXA BB5 LB 12F", "i3=6 n3=0",
            "476SHM 7M2ZXE CM89", "328 RN 585VPT KM27", "<...22> N5VYS EL09",
            "<...12> N5VYS EL09", "12ABC/R W9XYZ FN42", "CQ DX 123ABC FN42",
            "K1ABC W9XYZ -09 RR73", "K1ABC <W9XYZ FN42", "<TOKEN> W9XYZ EN37",
            "", "   ", None,
        ):
            with self.subTest(text=text):
                self.assertEqual(self.plausible(None if text is None else text.encode()), 0)


if __name__ == "__main__":
    unittest.main()
