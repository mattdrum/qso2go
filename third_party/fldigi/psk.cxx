// ----------------------------------------------------------------------------
// psk.cxx  --  psk modem
//
// Copyright (C) 2006-2021
//		Dave Freese, W1HKJ
// Copyright (C) 2009-2010
//		John Douyere, VK2ETA
// Copyright (C) 2014-2021
//		John Phelps, KL4YFD
//      Modified by Joe Counsil, K0OG - Flushlengths on 8PSKxF Modes
//
// PSK-FEC and PSK-R modes contributed by VK2ETA
//
// This file is part of fldigi.  Adapted from code contained in gmfsk
// source code distribution.
// gmfsk Copyright (C) 2001, 2002, 2003
// Tomi Manninen (oh2bns@sral.fi)
//
// Fldigi is free software: you can redistribute it and/or modify
// it under the terms of the GNU General Public License as published by
// the Free Software Foundation, either version 3 of the License, or
// (at your option) any later version.
//
// Fldigi is distributed in the hope that it will be useful,
// but WITHOUT ANY WARRANTY; without even the implied warranty of
// MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
// GNU General Public License for more details.
//
// You should have received a copy of the GNU General Public License
// along with fldigi.  If not, see <http://www.gnu.org/licenses/>.
// ----------------------------------------------------------------------------
// Modified for QSO2Go: Isolate single-carrier PSK receive filtering, clock recovery, AFC and decoding.

#include "receive.h"

#include <algorithm>
#include <cmath>

namespace q2g::fldigi {

Psk::Psk(int mode) : qpsk(mode == 2), decimation(mode == 3 ? 8 : 16),
                    decoder(5, 0x17, 0x19)
{
    raisedcosfilt(first.taps.data(), 64);
    std::copy_n(pskcore_filter, 65, second.taps.begin());
    // Keep the decoder latency inside a one-second PSK31 idle tail.
    decoder.settraceback(24);
}

void Psk::Fir::push(Complex z)
{
    if (pos == 0) pos = taps.size();
    --pos;
    history[pos + taps.size()] = history[pos] = z;
}

Complex Psk::Fir::value() const
{
    Complex sum{};
    for (unsigned i = 0; i < taps.size(); ++i)
        sum += taps[i] * history[pos + i];
    return sum;
}

void Psk::bit(bool value, bool squelch, std::string& out)
{
    if (word > 0x1fff) word_overflow = true;
    word = (word << 1) | value;
    if ((word & 3) != 0) return;

    const int c = word_overflow ? -1 : psk_varicode_decode(word >> 2);
    if (c > 0 && (!squelch || detected)) {
        if (c < 128) out += static_cast<char>(c);
        else {
            // Convert the extended Varicode byte from Latin-1 to UTF-8.
            out += static_cast<char>(0xc0 | (c >> 6));
            out += static_cast<char>(0x80 | (c & 63));
        }
    }
    word = 0;
    word_overflow = false;
}

double Psk::sample(Complex z, bool squelch, std::string& out)
{
    first.push(z);
    if (++count != static_cast<unsigned>(decimation)) return 0;
    count = 0;
    second.push(first.value());
    const Complex symbol = second.value();

    // fldigi's clock loop compares the envelope in each half of a symbol.
    const int index = static_cast<int>(clock);
    sync[index] = 0.8 * sync[index] + 0.2 * std::abs(symbol);
    double error = 0, sum = 0;
    for (int i = 0; i < 8; ++i) {
        error += sync[i] - sync[i + 8];
        sum += sync[i] + sync[i + 8];
    }
    clock += 1 - (sum > 0 ? error / (5 * sum) : 0);
    if (clock < 16) return 0;
    clock -= 16;

    // Apply the previous symbol's correction at the symbol boundary.
    const double correction = detected && afc_metric >= 0.05
        ? phase_error_hz / (decimation == 8 ? 64 : 32) : 0;
    const Complex differential = std::conj(previous) * symbol;
    const bool has_signal = std::abs(differential) > 1e-14;
    const double phase = std::arg(differential);
    previous = symbol;
    const int order = qpsk ? 4 : 2;
    const double step = tau / order;
    const int nearest = static_cast<int>(std::round(phase / step));
    phase_error_hz = -(phase - nearest * step) * rate / (tau * 16 * decimation);
    const int bits = ((nearest + order) % order) * (4 / order);
    quality += ((has_signal ? std::polar(1.0, order * phase) : Complex{}) - quality) / 50.0;
    afc_metric += (std::norm(quality) - afc_metric) / 50.0;

    dcd_history = (dcd_history << 2) | bits;
    if (!qpsk && dcd_history == 0) {
        if (++idle_end > 5) {
            idle_end = 0;
            detected = false;
            quality = {};
        }
    } else {
        if (dcd_history == 0xaaaaaaaaU) {
            idle_end = 0;
            detected = true;
            quality = {1, 0};
        } else {
            if (idle_end > 0) --idle_end;
            detected = has_signal && (!squelch || std::norm(quality) > 0.30);
        }
    }

    if (qpsk) {
        const int mapped = (4 - bits) & 3;
        unsigned char soft[2] = {
            static_cast<unsigned char>((mapped & 1) ? 255 : 0),
            static_cast<unsigned char>((mapped & 2) ? 0 : 255)
        };
        const int data = decoder.decode(soft, nullptr);
        if (data >= 0)
            for (int i = 7; i >= 0; --i) bit(data & (1 << i), squelch, out);
    } else {
        bit(bits == 0, squelch, out);
    }
    return correction;
}

double Psk::snr() const
{
    const double coherent = std::clamp(std::norm(quality), 1e-6, 1 - 1e-6);
    return 10 * std::log10(coherent / (1 - coherent));
}

}
