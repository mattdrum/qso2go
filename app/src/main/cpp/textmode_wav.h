// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once

#include <functional>
#include <string>
#include <string_view>

namespace q2g {
struct TextWavStats {
    double carrier = 0;
    double wpm = 0;
    double audio_s = 0;
};

std::string stream_text_wav(const char* path, int mode, double carrier, bool squelch,
                            const std::function<void(std::string_view)>& emit,
                            TextWavStats& stats);
}
