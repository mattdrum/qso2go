// JS8Call decoder entry. GPL-3.0-or-later.
// The decode math is JS8Call-improved DecodeMode. Qt's thread wrapper is not used.
#include "qt_shim/qso2go_qt_shim.h"

#include <algorithm>
#include <array>
#include <chrono>
#include <cmath>
#include <complex>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <memory>
#include <mutex>
#include <numbers>
#include <string>
#include <vector>

#include "JS8_Include/commons.h"
extern "C" int qso2go_js8_unpack_frame(const char *, int, float, char *, int);

struct dec_data dec_data;
struct specData specData;
std::mutex fftw_mutex;

#define QSO2GO_JS8CALL_NO_MOC
#include "JS8_Mode/JS8.cpp"

void JS8::Worker::decodeEvent(JS8::Event::Variant const &) {}

static thread_local struct {
    int samples;
    int windows;
    int candidates;
    int frames;
    int ms;
} last_stats{};

extern "C" int qso2go_js8_last_stats(char *out, int out_len) {
    if (!out || out_len <= 0) return 0;
    int length = std::snprintf(out, out_len, "samples=%d windows=%d candidates=%d frames=%d ms=%d",
                               last_stats.samples, last_stats.windows, last_stats.candidates,
                               last_stats.frames, last_stats.ms);
    return std::min(length, out_len - 1);
}

static bool load_wav(char const *path, std::vector<std::int16_t> &pcm, char *err, int err_len) {
    if (!path) {
        std::snprintf(err, err_len, "wav error");
        return false;
    }
    FILE *file = std::fopen(path, "rb");
    if (!file) {
        std::snprintf(err, err_len, "wav error");
        return false;
    }
    unsigned char hdr[44];
    if (std::fread(hdr, 1, 44, file) != 44) {
        std::fclose(file);
        std::snprintf(err, err_len, "wav error: expected 12 kHz mono PCM slot");
        return false;
    }
    int rate = hdr[24] | (hdr[25] << 8) | (hdr[26] << 16) | (hdr[27] << 24);
    int channels = hdr[22] | (hdr[23] << 8);
    int bits = hdr[34] | (hdr[35] << 8);
    if (std::memcmp(hdr, "RIFF", 4) != 0 || rate != 12000 || channels != 1 || bits != 16) {
        std::fclose(file);
        std::snprintf(err, err_len, "wav error: expected 12 kHz mono PCM slot");
        return false;
    }
    std::int16_t sample;
    while (std::fread(&sample, 2, 1, file) == 1) pcm.push_back(sample);
    std::fclose(file);
    if (pcm.empty()) {
        std::snprintf(err, err_len, "wav error: expected 12 kHz mono PCM slot");
        return false;
    }
    return true;
}

template <typename Mode>
static int decode_mode(std::vector<std::int16_t> const &pcm, char *out, int out_len) {
    int window = Mode::NMAX;
    if (window <= 0 || static_cast<int>(pcm.size()) < window) {
        std::snprintf(out, out_len, "no decode");
        return 0;
    }
    int step = window > 12000 ? window / 4 : window;
    std::vector<std::string> found;
    auto started = std::chrono::steady_clock::now();
    for (int start = 0; start + window <= static_cast<int>(pcm.size()); start += step) {
        ++last_stats.windows;
        auto data = std::make_unique<struct dec_data>();
        std::memcpy(data->d2, pcm.data() + start, window * sizeof(std::int16_t));
        data->params.nfa = 0;
        data->params.nfb = 3000;
        data->params.nfqso = 1500;
        data->params.newdat = true;
        data->params.syncStats = true;
        data->params.nutc = 0;
        data->params.kin = window;
        auto decoder = std::make_unique<DecodeMode<Mode>>();
        (*decoder)(*data, 0, window, [&](JS8::Event::Variant const &event) {
            if (auto decoded = std::get_if<JS8::Event::Decoded>(&event)) {
                if (!decoded->data.empty()) ++last_stats.frames;
                char readable[256];
                qso2go_js8_unpack_frame(decoded->data.c_str(), decoded->type, decoded->quality,
                                     readable, sizeof readable);
                std::string text(readable);
                if (!decoded->data.empty() &&
                    std::find(found.begin(), found.end(), text) == found.end())
                    found.push_back(text);
            } else if (auto sync = std::get_if<JS8::Event::SyncState>(&event);
                       sync && sync->type == JS8::Event::SyncState::Type::CANDIDATE) {
                ++last_stats.candidates;
            }
        });
        if (static_cast<long>(start) + step > pcm.size()) break;
    }
    last_stats.ms = static_cast<int>(std::chrono::duration_cast<std::chrono::milliseconds>(
        std::chrono::steady_clock::now() - started).count());
    if (found.empty()) {
        std::snprintf(out, out_len, "no decode");
        return 0;
    }
    int written = 0;
    for (auto const &line : found) {
        int n = std::snprintf(out + written, out_len - written, "%s%s", written ? "\n" : "", line.c_str());
        if (n < 0 || n >= out_len - written) break;
        written += n;
    }
    return static_cast<int>(found.size());
}

extern "C" int qso2go_decode_js8_wav_speed(char const *path, int speed, char *out, int out_len) {
    last_stats = {};
    if (!out || out_len < 16) return -1;
    out[0] = 0;
    std::vector<std::int16_t> pcm;
    if (!load_wav(path, pcm, out, out_len)) return -1;
    last_stats.samples = static_cast<int>(pcm.size());
    switch (speed) {
        case 0: return decode_mode<ModeA>(pcm, out, out_len);
        case 1: return decode_mode<ModeB>(pcm, out, out_len);
        case 2: return decode_mode<ModeC>(pcm, out, out_len);
        case 4: return decode_mode<ModeE>(pcm, out, out_len);
        case 8: return decode_mode<ModeI>(pcm, out, out_len);
        default: std::snprintf(out, out_len, "no decode"); return 0;
    }
}

extern "C" int qso2go_decode_js8_wav_all(char const *path, char *out, int out_len) {
    static int const codes[] = {0, 1, 2, 4, 8};
    static char const *names[] = {"Normal", "Fast", "Turbo", "Slow", "Ultra"};
    if (!out || out_len < 16) return -1;
    out[0] = 0;
    int found = 0, written = 0;
    for (int i = 0; i < 5; ++i) {
        char one[8192];
        int n = qso2go_decode_js8_wav_speed(path, codes[i], one, sizeof one);
        if (n <= 0) continue;
        for (char *line = one; line && *line;) {
            char *next = std::strchr(line, '\n');
            if (next) *next = 0;
            int added = std::snprintf(out + written, out_len - written, "%s%s\t%s", written ? "\n" : "", names[i], line);
            if (added < 0 || added >= out_len - written) return found;
            written += added;
            found++;
            line = next ? next + 1 : nullptr;
        }
    }
    if (!found) std::snprintf(out, out_len, "no decode");
    return found;
}

extern "C" int qso2go_js8call_write_normal_fixture(char const *path, char const *message) {
    std::array<int, NN> tones{};
    JS8::encode(0, JS8::Costas::array(ModeA::NCOSTAS), message, tones.data());
    std::vector<double> samples(ModeA::NMAX, 0.0);
    double const baud = 12000.0 / ModeA::NSPS;
    int const start = static_cast<int>(std::lround(ModeA::ASTART * 12000.0));
    std::complex<double> phase{1.0, 0.0};
    for (int symbol = 0; symbol < NN; ++symbol) {
        auto step = std::polar(1.0, 2.0 * std::numbers::pi * (1000.0 + tones[symbol] * baud) / 12000.0);
        for (int sample = 0; sample < ModeA::NSPS; ++sample) {
            int const index = start + symbol * ModeA::NSPS + sample;
            phase *= step;
            if (index >= 0 && index < ModeA::NMAX) samples[index] += phase.real();
        }
    }
    FILE *file = std::fopen(path, "wb");
    if (!file) return -1;
    int const rate = 12000, channels = 1, bits = 16;
    int const data_bytes = static_cast<int>(samples.size()) * 2;
    int const riff = 36 + data_bytes;
    unsigned char hdr[44] = {};
    std::memcpy(hdr, "RIFF", 4);
    hdr[4] = riff & 255; hdr[5] = (riff >> 8) & 255; hdr[6] = (riff >> 16) & 255; hdr[7] = (riff >> 24) & 255;
    std::memcpy(hdr + 8, "WAVEfmt ", 8);
    hdr[16] = 16;
    hdr[20] = 1;
    hdr[22] = channels;
    hdr[24] = rate & 255; hdr[25] = (rate >> 8) & 255; hdr[26] = (rate >> 16) & 255; hdr[27] = (rate >> 24) & 255;
    int const byte_rate = rate * channels * bits / 8;
    hdr[28] = byte_rate & 255; hdr[29] = (byte_rate >> 8) & 255; hdr[30] = (byte_rate >> 16) & 255; hdr[31] = (byte_rate >> 24) & 255;
    hdr[32] = channels * bits / 8;
    hdr[34] = bits;
    std::memcpy(hdr + 36, "data", 4);
    hdr[40] = data_bytes & 255; hdr[41] = (data_bytes >> 8) & 255; hdr[42] = (data_bytes >> 16) & 255; hdr[43] = (data_bytes >> 24) & 255;
    std::fwrite(hdr, 1, 44, file);
    for (double sample : samples) {
        long quantized = std::lround(sample * 8000.0);
        if (quantized < -32768) quantized = -32768;
        if (quantized > 32767) quantized = 32767;
        std::int16_t pcm = static_cast<std::int16_t>(quantized);
        std::fwrite(&pcm, 2, 1, file);
    }
    std::fclose(file);
    return 0;
}
