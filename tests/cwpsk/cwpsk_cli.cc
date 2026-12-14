// SPDX-License-Identifier: GPL-3.0-or-later
#include "textmode_decoder.h"
#include "textmode_wav.h"

#include <cmath>
#include <cstdlib>
#include <ctime>
#include <iomanip>
#include <iostream>
#include <string_view>

int main(int argc, char** argv)
{
    const auto usage = [] {
        std::cerr << "usage: cwpsk_cli <cw|bpsk31|qpsk31|bpsk63> <wav> [carrier_hz|auto] [--squelch]\n";
        return 2;
    };
    if (argc < 3 || argc > 5) return usage();
    const std::string_view name = argv[1];
    int mode = -1;
    if (name == "cw") mode = Q2G_MODE_CW;
    if (name == "bpsk31") mode = Q2G_MODE_BPSK31;
    if (name == "qpsk31") mode = Q2G_MODE_QPSK31;
    if (name == "bpsk63") mode = Q2G_MODE_BPSK63;
    if (mode < 0) return usage();

    bool squelch = false, has_carrier = false;
    double carrier = 0;
    for (int i = 3; i < argc; ++i) {
        const std::string_view arg = argv[i];
        if (arg == "--squelch" && !squelch) squelch = true;
        else if (!has_carrier) {
            has_carrier = true;
            if (arg == "auto") continue;
            char* end = nullptr;
            carrier = std::strtod(argv[i], &end);
            if (end == argv[i] || *end || !std::isfinite(carrier) || carrier <= 0)
                return usage();
        } else return usage();
    }

    q2g::TextWavStats stats;
    const auto start = std::clock();
    const auto error = q2g::stream_text_wav(argv[2], mode, carrier, squelch,
                                            [](std::string_view text) { std::cout << text; }, stats);
    const double cpu = static_cast<double>(std::clock() - start) / CLOCKS_PER_SEC;
    if (!error.empty()) {
        std::cerr << error << '\n';
        return 1;
    }
    std::cerr << std::fixed << std::setprecision(6) << "STATS carrier=" << stats.carrier
              << " wpm=" << stats.wpm << " audio_s=" << stats.audio_s << " cpu_s=" << cpu
              << " cpu_per_audio_s=" << (stats.audio_s > 0 ? cpu / stats.audio_s : 0) << '\n';
}
