/*
 *    morse.c  --  morse code tables
 *
 *    Copyright (C) 2017
 *
 *    Fldigi is free software: you can redistribute it and/or modify
 *    it under the terms of the GNU General Public License as published by
 *    the Free Software Foundation, either version 3 of the License, or
 *    (at your option) any later version.
 *
 *    Fldigi is distributed in the hope that it will be useful,
 *    but WITHOUT ANY WARRANTY; without even the implied warranty of
 *    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *    GNU General Public License for more details.
 *
 *    You should have received a copy of the GNU General Public License
 *    along with fldigi.  If not, see <http://www.gnu.org/licenses/>.
 *
 */
// Modified for QSO2Go: Use a read-only receive lookup with fixed prosign spellings.

#include "receive.h"

namespace q2g::fldigi {
static constexpr struct { std::string_view code, text; } morse[] = {
    {"-...-", "="},
    {".-...", "<AS>"},
    {".-.-.", "+"},
    {"...-.-", "<SK>"},
    {"-.--.", "("},
    {"..-.-", "<INT>"},
    {"....--", "<HM>"},
    {"...-.", "<VE>"},
    {".-", "A"},
    {"-...", "B"},
    {"-.-.", "C"},
    {"-..", "D"},
    {".", "E"},
    {"..-.", "F"},
    {"--.", "G"},
    {"....", "H"},
    {"..", "I"},
    {".---", "J"},
    {"-.-", "K"},
    {".-..", "L"},
    {"--", "M"},
    {"-.", "N"},
    {"---", "O"},
    {".--.", "P"},
    {"--.-", "Q"},
    {".-.", "R"},
    {"...", "S"},
    {"-", "T"},
    {"..-", "U"},
    {"...-", "V"},
    {".--", "W"},
    {"-..-", "X"},
    {"-.--", "Y"},
    {"--..", "Z"},
    {"-----", "0"},
    {".----", "1"},
    {"..---", "2"},
    {"...--", "3"},
    {"....-", "4"},
    {".....", "5"},
    {"-....", "6"},
    {"--...", "7"},
    {"---..", "8"},
    {"----.", "9"},
    {".-..-.", "\\"},
    {".----.", "'"},
    {"...-..-", "$"},
    {"-.--.-", ")"},
    {"--..--", ","},
    {"-....-", "-"},
    {".-.-.-", "."},
    {"-..-.", "/"},
    {"---...", ":"},
    {"-.-.-.", ";"},
    {"..--..", "?"},
    {"..--.-", "_"},
    {".--.-.", "@"},
    {"-.-.--", "!"},
    {".-.-", "Ä"},
    {"-.-..", "Ç"},
    {"..-..", "É"},
    {"---.", "Ö"},
    {"--.--", "Ñ"},
    {"..--", "Ü"},
};

std::string_view morse_decode(std::string_view code)
{
    for (const auto& entry : morse)
        if (entry.code == code) return entry.text;
    return "*";
}
}
