// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once

#include <algorithm>
#include <array>
#include <complex>
#include <cstdint>
#include <string>
#include <string_view>
#include <vector>

#include "viterbi.h"

namespace q2g::fldigi {
using Complex = std::complex<double>;
constexpr double tau = 6.28318530717958647692;
constexpr int rate = 8000;

extern const double pskcore_filter[65];
void raisedcosfilt(double* firc, int len);
int psk_varicode_decode(unsigned int symbol);
std::string_view morse_decode(std::string_view code);

class Psk {
public:
    explicit Psk(int mode);
    double sample(Complex z, bool squelch, std::string& out);
    bool dcd() const { return detected; }
    double snr() const;

private:
    struct Fir {
        std::array<double, 65> taps{};
        std::array<Complex, 130> history{};
        unsigned pos = 0;
        void push(Complex z);
        Complex value() const;
    };

    void bit(bool value, bool squelch, std::string& out);
    const bool qpsk;
    const int decimation;
    Fir first, second;
    unsigned count = 0;
    std::array<double, 16> sync{};
    double clock = 0;
    Complex previous{}, quality{};
    double afc_metric = 0, phase_error_hz = 0;
    uint32_t dcd_history = 0;
    int idle_end = 0;
    bool detected = false;
    unsigned int word = 0;
    bool word_overflow = false;
    viterbi decoder;
};

class Cw {
public:
    Cw();
    void sample(Complex z, bool squelch, std::string& out);
    void set_range(double lo, double hi);
    void prime(double level) { peak = std::max(peak, level); }
    double wpm() const { return 1200 / dot; }
    bool dcd() const { return peak > 2 * noise && peak > 1e-5; }
    double snr() const;

private:
    struct Mark { int64_t start, end; };
    void filter(double speed);
    void acquire();
    void decode(Mark mark);
    void gap(int64_t length, std::string& out);
    std::array<Complex, 129> history{};
    std::array<double, 129> taps{};
    unsigned pos = 0, decimator = 0;
    Complex antialias[3]{};
    double dot = 60, min_dot = 30, max_dot = 240, filter_speed = 40;
    double peak = 0, noise = 0, envelope = 0, signal_average = 0, gap_noise = 0;
    int64_t ticks = 0, crossing = 0, start = 0, last_end = 0, last_mark = 0;
    bool keyed = false, tracked = false, space_sent = true;
    std::vector<Mark> startup;
    std::string pattern;
};
}
