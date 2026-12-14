// SPDX-License-Identifier: GPL-3.0-or-later
#include "textmode_decoder.h"
#include "textmode_wav.h"

#include "pocketfft_hdronly.h"
#include "receive.h"

#include <algorithm>
#include <array>
#include <cmath>
#include <cstdio>
#include <cstring>
#include <memory>
#include <optional>
#include <vector>

namespace {
using q2g::fldigi::Complex;
using q2g::fldigi::rate;
using q2g::fldigi::tau;

bool valid_rate(int sample_rate)
{
    return sample_rate >= 8000 && sample_rate <= 48000;
}

class Resampler {
public:
    explicit Resampler(int input_rate) : input_rate(input_rate)
    {
        if (input_rate == rate) return;
        const double cutoff = 3650.0 / input_rate;
        for (unsigned p = 0; p < weights.size(); ++p) {
            double total = 0;
            for (unsigned i = 0; i < history.size(); ++i) {
                const double offset = i - 31.0 + static_cast<double>(p) / weights.size();
                const double x = tau * cutoff * offset;
                const double angle = tau * i / (history.size() - 1);
                weights[p][i] = (x == 0 ? 1 : std::sin(x) / x) *
                                (0.42 - 0.5 * std::cos(angle) + 0.08 * std::cos(2 * angle));
                total += weights[p][i];
            }
            for (auto& w : weights[p]) w /= total;
        }
    }

    template<class Sink> void push(double value, Sink&& sink)
    {
        if (input_rate == rate) {
            sink(value);
            return;
        }
        history[pos] = value;
        pos = (pos + 1) % history.size();
        phase += rate;
        if (phase < input_rate) return;
        phase -= input_rate;
        const auto& taps = weights[phase * weights.size() / rate];
        double sum = 0;
        unsigned index = pos;
        for (double w : taps) {
            sum += w * history[index];
            if (++index == history.size()) index = 0;
        }
        sink(sum);
    }

private:
    const int input_rate;
    int phase = 0;
    unsigned pos = 0;
    std::array<double, 63> history{};
    std::array<std::array<double, 63>, 128> weights{};
};

template<class Sample>
double pick_peak(const Sample* samples, int n, int sample_rate, double lo, double hi,
                 double sideband = 0)
{
    if (!samples || n < 16 || !std::isfinite(lo) || !std::isfinite(hi) ||
        lo > hi || hi < 0 || lo > sample_rate / 2.0) return -1;
    const int window = std::min(n, sample_rate);
    size_t fft_size = 32;
    while (fft_size < static_cast<size_t>(2 * window)) fft_size *= 2;
    const double hz_per_bin = sample_rate / static_cast<double>(fft_size);
    const int first = std::max(1, static_cast<int>(std::ceil(std::max(0.0, lo) / hz_per_bin)));
    const int last = std::min(static_cast<int>(fft_size / 2) - 1,
                              static_cast<int>(std::floor(std::min(sample_rate / 2.0, hi) / hz_per_bin)));
    if (first > last) return -1;

    std::vector<double> hann(window), time(fft_size), power(fft_size / 2 + 1);
    std::vector<Complex> bins(power.size());
    for (int i = 0; i < window; ++i)
        hann[i] = 0.5 - 0.5 * std::cos(tau * i / (window - 1));
    for (int offset = 0;;) {
        for (int i = 0; i < window; ++i) time[i] = samples[offset + i] * hann[i];
        pocketfft::r2c({fft_size}, {sizeof(double)}, {sizeof(Complex)}, 0,
                       true, time.data(), bins.data(), 1.0);
        for (size_t k = 0; k < bins.size(); ++k) power[k] += std::norm(bins[k]);
        if (offset == n - window) break;
        offset += std::min(window / 2, n - window - offset);
    }
    auto at = [&](double bin) {
        bin = std::clamp(bin, 0.0, static_cast<double>(power.size() - 2));
        const auto index = static_cast<size_t>(bin);
        return power[index] + (bin - index) * (power[index + 1] - power[index]);
    };
    const double shift = sideband / hz_per_bin;
    auto score = [&](int k) {
        return sideband == 0 ? power[k] : std::min(at(k - shift), at(k + shift));
    };
    int best = first;
    for (int k = first + 1; k <= last; ++k)
        if (score(k) > score(best)) best = k;
    // Compare against the mean away from DC/Nyquist so silence and
    // unstructured wideband noise do not trigger acquisition.
    double background = 0;
    for (size_t k = 4; k + 4 < power.size(); ++k) background += power[k];
    background /= power.size() - 8;
    const double y = score(best);
    if (y <= 0 || y < 6 * background) return -1;
    const double left = score(best - 1), right = score(best + 1);
    const double curvature = 2 * y - left - right;
    const double delta = curvature > 0 ? std::clamp(0.5 * (right - left) / curvature, -0.5, 0.5) : 0;
    return std::clamp((best + delta) * hz_per_bin, lo, hi);
}

int copy_text(std::string_view text, char* out, int capacity)
{
    if (!out || capacity <= 0) return 0;
    auto count = std::min(text.size(), static_cast<size_t>(capacity - 1));
    // Keep each output buffer valid UTF-8 even when truncated.
    while (count > 0 && count < text.size() && (static_cast<unsigned char>(text[count]) & 0xc0) == 0x80)
        --count;
    if (count) std::memcpy(out, text.data(), count);
    out[count] = '\0';
    return static_cast<int>(count);
}
}

struct q2g_textdec {
    q2g_textdec(int mode, int sample_rate, double initial)
        : mode(mode), resampler(sample_rate), automatic(initial <= 0),
          tuned(automatic ? 1500 : initial), frequency(tuned)
    {
        if (!automatic) extend_tuning_range(initial);
        if (mode == Q2G_MODE_CW) cw.emplace();
        else psk.emplace(mode);
        search.reserve(search_size);
    }

    void extend_tuning_range(double hz)
    {
        if (custom_passband) return;
        lo = std::min(300.0, std::max(1.0, hz - 36));
        hi = std::max(2700.0, std::min(std::nextafter(rate / 2.0, 0.0), hz + 36));
    }

    void demodulate(double value)
    {
        const Complex mixed = std::polar(1.0, phase) * value;
        phase += tau * frequency / rate;
        if (phase >= tau) phase -= tau;
        if (cw) cw->sample(mixed, squelch, pending);
        else {
            const double correction = psk->sample(mixed, squelch, pending);
            if (afc && frequency >= lo && frequency <= hi)
                frequency = std::clamp(frequency + correction, lo, hi);
        }
    }

    void prime_cw()
    {
        // Estimate key-down amplitude at the tuned frequency before replay.
        // A short coherent average rejects noise ahead of the first mark.
        const Complex rotation = std::polar(1.0, tau * frequency / rate);
        Complex oscillator{1, 0}, sum{};
        std::array<Complex, rate / 50> history{};
        size_t pos = 0;
        double maximum = 0;
        for (double input : search) {
            const Complex z = oscillator * input;
            oscillator *= rotation;
            sum += z - history[pos];
            history[pos] = z;
            pos = (pos + 1) % history.size();
            maximum = std::max(maximum, std::abs(sum));
        }
        cw->prime(maximum / history.size());
    }

    void sample(double value)
    {
        if (!afc && (!cw || acquired)) {
            demodulate(value);
            return;
        }
        if (!acquired || cw) {
            search.push_back(value);
            if (search.size() == search_size) {
                const double baud = mode == Q2G_MODE_BPSK63 ? 62.5 : 31.25;
                const double width = cw ? (acquired ? 10 : 110) : 36;
                const double center = acquired ? frequency : tuned;
                const double low = automatic && !acquired ? lo : std::max(lo, center - width);
                const double high = automatic && !acquired ? hi : std::min(hi, center + width);
                const double peak = afc ? pick_peak(search.data(), search_size, rate, low, high,
                                                    cw ? 0 : baud / 2) : -1;
                if (peak >= 0) frequency = acquired ? 0.90 * frequency + 0.10 * peak : peak;
                if (!acquired) {
                    // Do not seed CW mark timing from a window without a carrier.
                    // Tuned PSK can fall back to phase AFC around the requested frequency.
                    acquired = peak >= 0 || !afc || (!automatic && psk.has_value());
                    if (acquired) {
                        if (cw) prime_cw();
                        for (double buffered : search) demodulate(buffered);
                    }
                    search.clear();
                    return;
                }
                search.clear();
            }
        }
        if (acquired) demodulate(value);
    }

    static constexpr int search_size = 4800;
    int mode;
    Resampler resampler;
    bool automatic;
    double tuned, frequency, lo = 300, hi = 2700, phase = 0;
    bool custom_passband = false;
    bool afc = true, squelch = false, acquired = false;
    std::optional<q2g::fldigi::Cw> cw;
    std::optional<q2g::fldigi::Psk> psk;
    std::vector<double> search;
    std::string pending;
};

extern "C" q2g_textdec* q2g_textdec_create(int mode, int sample_rate, double carrier_hz)
{
    if (mode < Q2G_MODE_CW || mode > Q2G_MODE_BPSK63 || !valid_rate(sample_rate) ||
        !std::isfinite(carrier_hz) || carrier_hz >= rate / 2.0) return nullptr;
    try { return new q2g_textdec(mode, sample_rate, carrier_hz); }
    catch (...) { return nullptr; }
}

extern "C" void q2g_textdec_destroy(q2g_textdec* d) { delete d; }

extern "C" void q2g_textdec_set_carrier(q2g_textdec* d, double hz)
{
    if (!d || !std::isfinite(hz) || hz <= 0 || hz >= rate / 2.0) return;
    d->automatic = false;
    d->extend_tuning_range(hz);
    d->tuned = d->frequency = hz;
    d->acquired = false;
    d->search.clear();
}

extern "C" void q2g_textdec_set_afc(q2g_textdec* d, int on)
{
    if (!d || d->afc == static_cast<bool>(on)) return;
    d->afc = on != 0;
    if (!d->afc && !d->acquired) {
        if (d->cw) d->prime_cw();
        try {
            for (double value : d->search) d->demodulate(value);
        } catch (...) {
            d->pending.clear();
        }
    }
    d->acquired = !d->afc && (d->acquired || !d->search.empty());
    d->search.clear();
    d->tuned = d->frequency;
}

extern "C" void q2g_textdec_set_passband(q2g_textdec* d, double lo_hz, double hi_hz)
{
    if (!d || !std::isfinite(lo_hz) || !std::isfinite(hi_hz) ||
        lo_hz <= 0 || lo_hz >= hi_hz || hi_hz >= rate / 2.0) return;
    d->custom_passband = true;
    d->lo = lo_hz;
    d->hi = hi_hz;
    if (d->afc && (d->frequency < lo_hz || d->frequency > hi_hz)) {
        d->tuned = d->frequency = std::clamp(d->frequency, lo_hz, hi_hz);
        d->acquired = false;
        d->search.clear();
    }
}

extern "C" void q2g_textdec_set_squelch(q2g_textdec* d, int on)
{
    if (d) d->squelch = on != 0;
}

extern "C" void q2g_textdec_set_cw_wpm_range(q2g_textdec* d, double lo, double hi)
{
    if (d && d->cw && std::isfinite(lo) && std::isfinite(hi) && lo >= 1 && hi <= 100 && lo <= hi)
        d->cw->set_range(lo, hi);
}

extern "C" int q2g_textdec_process(q2g_textdec* d, const int16_t* pcm, int n, char* out, int out_len)
{
    if (out && out_len > 0) out[0] = 0;
    if (!d) return 0;
    try {
        for (int i = 0; pcm && i < n; ++i)
            d->resampler.push(pcm[i] / 32768.0, [d](double v) { d->sample(v); });
        const int bytes = copy_text(d->pending, out, out_len);
        d->pending.erase(0, bytes);
        return bytes;
    } catch (...) { return 0; }
}

extern "C" double q2g_textdec_carrier(const q2g_textdec* d) { return d ? d->frequency : 0; }
extern "C" double q2g_textdec_wpm(const q2g_textdec* d) { return d && d->cw ? d->cw->wpm() : 0; }
extern "C" double q2g_textdec_snr_db(const q2g_textdec* d)
{
    return d ? (d->cw ? d->cw->snr() : d->psk->snr()) : 0;
}
extern "C" int q2g_textdec_dcd(const q2g_textdec* d)
{
    return d && (d->cw ? d->cw->dcd() : d->psk->dcd());
}

extern "C" double q2g_peak_pick(const int16_t* pcm, int n, int sample_rate, double lo, double hi)
{
    if (!valid_rate(sample_rate)) return -1;
    try { return pick_peak(pcm, n, sample_rate, lo, hi); }
    catch (...) { return -1; }
}

namespace {
unsigned le16(const unsigned char* p)
{
    return p[0] | (static_cast<unsigned>(p[1]) << 8);
}

uint32_t le32(const unsigned char* p)
{
    return le16(p) | (static_cast<uint32_t>(le16(p + 2)) << 16);
}

struct CloseFile {
    void operator()(FILE* file) const { std::fclose(file); }
};

struct Wav {
    std::unique_ptr<FILE, CloseFile> file;
    int sample_rate = 0;
    unsigned channels = 0;
    long data_offset = 0;
    uint32_t frames = 0;
    std::vector<unsigned char> bytes;

    bool open(const char* path)
    {
        if (!path) return false;
        file.reset(std::fopen(path, "rb"));
        unsigned char buf[16];
        if (!file || std::fseek(file.get(), 0, SEEK_END) != 0) return false;
        const long file_size = std::ftell(file.get());
        if (file_size < 12 || std::fseek(file.get(), 0, SEEK_SET) != 0 ||
            std::fread(buf, 1, 12, file.get()) != 12 ||
            std::memcmp(buf, "RIFF", 4) || std::memcmp(buf + 8, "WAVE", 4)) return false;

        const uint64_t limit = static_cast<uint64_t>(le32(buf + 4)) + 8;
        if (limit > static_cast<uint64_t>(file_size)) return false;
        uint32_t data_size = 0;
        bool format = false;
        for (uint64_t offset = 12; offset + 8 <= limit && (!format || !data_offset);) {
            if (std::fseek(file.get(), static_cast<long>(offset), SEEK_SET) != 0 ||
                std::fread(buf, 1, 8, file.get()) != 8) return false;
            const uint32_t size = le32(buf + 4);
            offset += 8;
            if (offset + size > limit) return false;
            if (!format && !std::memcmp(buf, "fmt ", 4)) {
                if (size < 16 || std::fread(buf, 1, 16, file.get()) != 16 ||
                    le16(buf) != 1 || le16(buf + 14) != 16) return false;
                channels = le16(buf + 2);
                const uint32_t hz = le32(buf + 4);
                if ((channels != 1 && channels != 2) || hz < 8000 || hz > 48000 ||
                    le16(buf + 12) != 2 * channels) return false;
                sample_rate = static_cast<int>(hz);
                format = true;
            } else if (!data_offset && !std::memcmp(buf, "data", 4)) {
                data_offset = static_cast<long>(offset);
                data_size = size;
            }
            offset += static_cast<uint64_t>(size) + (size & 1);
        }
        if (!format || !data_offset || data_size % (2 * channels)) return false;
        frames = data_size / (2 * channels);
        return rewind_data();
    }

    bool rewind_data() { return std::fseek(file.get(), data_offset, SEEK_SET) == 0; }

    bool read(int16_t* out, size_t count)
    {
        bytes.resize(count * channels * 2);
        if (std::fread(bytes.data(), 1, bytes.size(), file.get()) != bytes.size()) return false;
        for (size_t i = 0; i < count; ++i) {
            const int value = le16(bytes.data() + i * channels * 2);
            out[i] = static_cast<int16_t>(value >= 32768 ? value - 65536 : value);
        }
        return true;
    }
};
}

std::string q2g::stream_text_wav(const char* path, int mode, double carrier, bool squelch,
                                 const std::function<void(std::string_view)>& emit,
                                 TextWavStats& stats)
{
    Wav wav;
    if (!wav.open(path)) return "wav error: expected 16-bit PCM mono or stereo at 8000–48000 Hz";
    if (carrier <= 0) {
        std::vector<int16_t> first(std::min(wav.frames, static_cast<uint32_t>(10 * wav.sample_rate)));
        if (!wav.read(first.data(), first.size()) || !wav.rewind_data())
            return "wav error: could not read audio";
        carrier = q2g_peak_pick(first.data(), static_cast<int>(first.size()), wav.sample_rate, 300, 2700);
        if (carrier < 0) return "wav error: no spectral peak in passband";
    }
    std::unique_ptr<q2g_textdec, decltype(&q2g_textdec_destroy)> decoder(
        q2g_textdec_create(mode, wav.sample_rate, carrier), q2g_textdec_destroy);
    if (!decoder) return "wav error: invalid decoder settings";
    q2g_textdec_set_squelch(decoder.get(), squelch);
    const unsigned chunk = static_cast<unsigned>(wav.sample_rate / 50);
    std::vector<int16_t> pcm(chunk);
    auto feed = [&](const int16_t* data, int size) {
        char text[1024];
        int written = q2g_textdec_process(decoder.get(), data, size, text, sizeof(text));
        while (written > 0) {
            emit(std::string_view(text, written));
            written = q2g_textdec_process(decoder.get(), nullptr, 0, text, sizeof(text));
        }
    };
    for (uint32_t remaining = wav.frames; remaining > 0;) {
        const unsigned count = std::min(remaining, chunk);
        if (!wav.read(pcm.data(), count)) return "wav error: truncated audio";
        feed(pcm.data(), count);
        remaining -= count;
    }
    stats.carrier = q2g_textdec_carrier(decoder.get());
    stats.audio_s = wav.frames / static_cast<double>(wav.sample_rate);
    if (mode == Q2G_MODE_CW) {
        // End-of-file provides a final key-up gap for the CW timing machine.
        q2g_textdec_set_afc(decoder.get(), 0);
        std::fill(pcm.begin(), pcm.end(), 0);
        for (int i = 0; i < 60; ++i) feed(pcm.data(), chunk);
    }
    stats.wpm = q2g_textdec_wpm(decoder.get());
    return {};
}

extern "C" int q2g_decode_text_wav(const char* path, int mode, double carrier_hz, char* out, int out_len)
{
    int written = 0;
    bool full = false;
    if (out && out_len > 0) out[0] = 0;
    try {
        q2g::TextWavStats stats;
        const auto error = q2g::stream_text_wav(path, mode, carrier_hz, false, [&](std::string_view text) {
            if (full || !out || out_len <= 0) return;
            const int copied = copy_text(text, out + written, out_len - written);
            written += copied;
            full = static_cast<size_t>(copied) < text.size();
        }, stats);
        if (error.empty()) return written;
        copy_text(error, out, out_len);
    } catch (...) {
        copy_text("wav error: decoder failure", out, out_len);
    }
    return -1;
}
