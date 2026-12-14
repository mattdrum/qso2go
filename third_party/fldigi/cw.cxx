// ----------------------------------------------------------------------------
// cw.cxx  --  morse code modem
//
// Copyright (C) 2006-2010
//		Dave Freese, W1HKJ
//		   (C) Mauri Niininen, AG1LE
//
// This file is part of fldigi.  Adapted from code contained in gmfsk source code
// distribution.
//  gmfsk Copyright (C) 2001, 2002, 2003
//  Tomi Manninen (oh2bns@sral.fi)
//  Copyright (C) 2004
//  Lawrence Glaister (ve7it@shaw.ca)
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
// Modified for QSO2Go: Adapt the CW receive filter, envelope and timing to standalone streaming.

#include "receive.h"

#include <algorithm>
#include <cmath>
#include <limits>

namespace q2g::fldigi {

Cw::Cw()
{
    filter(40);
}

void Cw::filter(double speed)
{
    filter_speed = speed;
    // Scale the Blackman-windowed sinc cutoff with speed as in fldigi.
    // Use a narrower multiplier and fixed group delay at 1 kHz.
    const double cutoff = 1.7 * speed / (1.2 * 1000);
    double sum = 0;
    for (unsigned i = 0; i < taps.size(); ++i) {
        const double x = tau * cutoff * (static_cast<int>(i) - 64);
        const double angle = tau * i / (taps.size() - 1);
        taps[i] = (x == 0 ? 1 : std::sin(x) / x) *
                  (0.42 - 0.5 * std::cos(angle) + 0.08 * std::cos(2 * angle));
        sum += taps[i];
    }
    for (double& tap : taps) tap /= sum;
}

void Cw::set_range(double lo, double hi)
{
    min_dot = 1200 / hi;
    max_dot = 1200 / lo;
    dot = std::clamp(dot, min_dot, max_dot);
    filter(tracked ? wpm() : hi);
}

void Cw::acquire()
{
    // Estimate a starting dot before classifying the buffered marks. Gaps
    // disambiguate runs of equal marks, for example the five dits of '5'.
    double best = std::numeric_limits<double>::infinity();
    double choice = dot;
    for (double trial = min_dot; trial <= max_dot + 0.01; trial *= 1.015) {
        double score = 0;
        for (unsigned i = 0; i < startup.size(); ++i) {
            const auto mark = startup[i];
            const double units = (mark.end - mark.start) / trial;
            score += std::min(std::abs(units - 1), std::abs(units - 3));
            if (i > 0) {
                const double silence = (mark.start - startup[i - 1].end) / trial;
                score += 0.5 * std::min({std::abs(silence - 1), std::abs(silence - 3),
                                        std::abs(silence - 7), silence > 7 ? 1.0 : 7.0});
            }
        }
        if (score < best) {
            best = score;
            choice = trial;
        }
    }
    dot = choice;
    tracked = true;
    filter(wpm());
}

void Cw::decode(Mark mark)
{
    const int64_t length = mark.end - mark.start;
    if (length < dot / 2) return;
    const int64_t shorter = std::min(length, last_mark);
    const int64_t longer = std::max(length, last_mark);
    // fldigi updates two-dot timing from a validated dot/dash pair.
    if (shorter > 0 && longer > 2 * shorter && longer < 4 * shorter) {
        const double measured = (length + last_mark) / 4.0;
        if (measured > 0.65 * dot && measured < 1.45 * dot)
            dot = std::clamp(0.88 * dot + 0.12 * measured, min_dot, max_dot);
        if (std::abs(wpm() - filter_speed) > filter_speed * 0.12) filter(wpm());
    }
    last_mark = length;
    last_end = mark.end;
    if (pattern.size() < 9) pattern += length <= 2 * dot ? '.' : '-';
}

void Cw::gap(int64_t length, std::string& out)
{
    if (length >= 2 * dot && !pattern.empty()) {
        out += morse_decode(pattern);
        pattern.clear();
        space_sent = false;
    }
    if (length >= 4.5 * dot && !space_sent) {
        out += ' ';
        space_sent = true;
    }
}

void Cw::sample(Complex z, bool squelch, std::string& out)
{
    // Low-pass the mixer image before reducing the envelope work to 1 kHz.
    for (auto& stage : antialias) {
        stage += 0.36 * (z - stage);
        z = stage;
    }
    if (++decimator != 8) return;
    decimator = 0;
    history[pos] = z;
    if (++pos == history.size()) pos = 0;
    Complex filtered{};
    unsigned index = pos;
    for (double tap : taps) {
        filtered += tap * history[index];
        if (++index == history.size()) index = 0;
    }

    ++ticks;
    envelope += (std::abs(filtered) - envelope) / std::max(2.0, 110 / filter_speed);
    // Track the lower and upper envelope separately, as in fldigi.
    signal_average += (envelope - signal_average) / 2000;
    if (envelope < signal_average)
        noise += (envelope - noise) / (envelope < noise ? 400 : 2000);
    const bool within_word = keyed || (last_end && ticks - last_end < 4.5 * dot);
    // Follow changes in key-down level faster within a word when noise is
    // close to the peak. Keep the longer release through word gaps.
    const double scale = std::max(1.0, 0.2 * peak / std::max(gap_noise, 1e-8));
    const double release = within_word ? std::clamp(12 * dot * scale, 360.0, 1600.0) : 1600.0;
    peak += (envelope - peak) / (envelope > peak ? 20.0 : release);
    if (!keyed) {
        const double target = std::min(envelope, 0.45 * peak);
        gap_noise += (target - gap_noise) / (target < gap_noise ? 30.0 : 175.0);
    }
    const double spread = std::max(0.0, peak - noise);
    const double threshold = noise + (keyed ? 0.4 : 0.6) * spread;
    const bool candidate = envelope > std::max({1e-5, threshold, signal_average, keyed ? 0.0 : 1.8 * gap_noise});
    if (candidate == keyed) crossing = 0;
    else if (!crossing) crossing = ticks;
    const bool next = crossing && ticks - crossing >= std::max(5.0, (tracked ? dot : min_dot) / 5)
        ? candidate : keyed;
    const int64_t edge = next != keyed ? crossing : ticks;
    if (next != keyed) crossing = 0;
    if (next && !keyed) start = edge;
    // Require a slightly longer mark to break a word gap and reject isolated spikes.
    const bool after_word_gap = tracked && last_end && start - last_end >= 4.5 * dot;
    const double min_mark = tracked ? dot * (after_word_gap ? 0.55 : 0.5) : min_dot / 2;
    if (!next && keyed && edge - start >= min_mark &&
        (!squelch || dcd())) {
        if (tracked) {
            if (last_end) gap(start - last_end, out);
            decode({start, edge});
        } else {
            startup.push_back({start, edge});
        }
    }
    keyed = next;

    if (!tracked && !startup.empty() &&
        (startup.size() >= 5 || (!keyed && ticks - startup.back().end > 4 * max_dot))) {
        acquire();
        for (const auto mark : startup) {
            if (last_end) gap(mark.start - last_end, out);
            decode(mark);
        }
        startup.clear();
    }
    if (tracked && !keyed && last_end) gap((crossing ? crossing : ticks) - last_end, out);
}

double Cw::snr() const
{
    return 20 * std::log10(std::max(peak, 1e-8) / std::max(noise, 1e-8));
}

}
