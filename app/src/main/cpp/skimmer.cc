// SPDX-License-Identifier: GPL-3.0-or-later
#include "skimmer.h"
#include "textmode_decoder.h"
#include "pocketfft_hdronly.h"

#include <algorithm>
#include <cmath>
#include <complex>
#include <cstring>
#include <deque>
#include <map>
#include <stdexcept>

namespace q2g::skim {
using std::vector;
namespace {
class CwDetector final : public ChannelDetector {
    SkimConfig cfg;
    std::deque<vector<double>> frames;
    std::deque<vector<std::complex<double>>> spectra;
    vector<double> sum, floor;
    int countdown = 0;

    void inspect(int k, double bin, double hop, vector<Candidate>& out)
    {
        // Min statistics over the rolling window. A low percentile follows
        // quiet gaps while ignoring both short fades and strong marks.
        vector<double> levels;
        for (const auto& p : frames) levels.push_back(p[k]);
        const int n = levels.size();
        auto low = levels.begin() + n / 10;
        std::nth_element(levels.begin(), low, levels.end());
        floor[k] = std::max(1e-12, *low * 3);
        auto high = levels.begin() + n * 94 / 100;
        std::nth_element(levels.begin(), high, levels.end());
        const double peak = *high;
        const double down = std::max(peak * .32, floor[k] * std::pow(10., cfg.down_db / 10));
        const double up = std::max(peak * .15, floor[k] * std::pow(10., cfg.up_db / 10));
        if (peak < down) return;

        // During a real space the entire main lobe disappears. A hopping
        // tone leaves the centre bin but keeps energy in the surrounding
        // ~60 Hz. Also require repeated returns to the same sub-bin pitch.
        const int radius = std::max(1, int(std::round(30 / bin)));
        int edges = 0, last = 0, duty = 0, quiet = 0, strong = 0;
        double x = 0, xx = 0;
        bool on = false;
        for (int i = 0; i < n; ++i) {
            const auto& p = frames[i];
            const bool next = p[k] > (on ? up : down);
            if (next != on) {
                const double duration = (i - last) * hop;
                if (!edges || (duration >= .016 && (!on || duration <= .52))) ++edges;
                last = i;
                on = next;
            }
            duty += on;
            double cluster = 0;
            for (int j = k - radius; j <= k + radius; ++j) cluster += p[j];
            if (cluster < .18 * peak) ++quiet;
            if (p[k] > .60 * peak) {
                const double a = std::log(p[k] / std::max(1e-15, p[k-1]));
                const double b = std::log(p[k] / std::max(1e-15, p[k+1]));
                const double offset = .5 * (a - b) / std::max(.01, a + b);
                x += offset;
                xx += offset * offset;
                ++strong;
            }
        }
        if (edges < cfg.min_transitions || (n-last)*hop > 1.0 ||
            duty < cfg.min_duty*n || duty > cfg.max_duty*n || quiet < .10*n || !strong) return;
        x /= strong;
        if (xx / strong - x*x > .1225) return;
        // A keyed oscillator retains phase across spaces. Search around
        // the interpolated peak on a quarter-cycle grid. Hopping tones
        // and PSK lose coherence even when the envelope looks Morse-like.
        double hz = (k + x) * bin;
        double amplitude = 0;
        for (const auto& p : frames) amplitude += std::sqrt(p[k]);
        double best = 0;
        const double step = .25 / (n * hop);
        for (double f = hz - 4; f <= hz + 4; f += step) {
            auto rotation = std::polar(1., -2 * std::acos(-1.) * f * hop);
            std::complex<double> z{};
            for (const auto& spectrum : spectra) z = z * rotation + std::conj(spectrum[k]);
            best = std::max(best, std::abs(z));
            if (best >= cfg.min_coherence * amplitude) break;
        }
        if (best < cfg.min_coherence * amplitude) return;
        if (hz >= cfg.low_hz && hz <= cfg.high_hz)
            out.push_back({hz, 10 * std::log10(peak / floor[k]), peak, std::min(1., best / amplitude)});
    }

public:
    explicit CwDetector(SkimConfig c) : cfg(c)
    {
        if (!(c.low_hz > 0 && c.low_hz < c.high_hz && c.high_hz <= 24000 &&
              c.window_s > 0 && std::isfinite(c.window_s) &&
              c.analysis_s > 0 && c.analysis_s <= c.window_s &&
              c.min_duty >= 0 && c.min_duty < c.max_duty && c.max_duty <= 1 &&
              c.min_coherence >= 0 && c.min_coherence <= 1 && c.down_db > c.up_db))
            throw std::invalid_argument("Invalid CW detector configuration");
    }
    const char* mode_name() const override { return "CW"; }
    void analyze(const SpectrumFrameBlock& f, vector<Candidate>& out) override
    {
        if (sum.empty()) {
            sum.resize(f.power.size());
            floor.resize(sum.size());
        }
        frames.push_back(f.power);
        spectra.push_back(f.bins);
        for (size_t k = 0; k < sum.size(); ++k) sum[k] += f.power[k];
        if (frames.size() * f.hop_s > cfg.window_s) {
            for (size_t k = 0; k < sum.size(); ++k) sum[k] -= frames.front()[k];
            frames.pop_front();
            spectra.pop_front();
        }
        if (--countdown > 0) return;
        countdown = std::max(1, int(cfg.analysis_s / f.hop_s));
        if (frames.size() * f.hop_s < std::min(.8, cfg.window_s * .95)) return;
        const int margin = std::max(1, int(std::round(30 / f.bin_hz)));
        const int first = std::max(margin, int(cfg.low_hz / f.bin_hz));
        const int end = std::min(int(sum.size()) - margin, int(cfg.high_hz / f.bin_hz) + 2);
        if (end <= first) return;
        vector<double> band(sum.begin()+first, sum.begin()+end);
        auto median = band.begin() + band.size()/2;
        std::nth_element(band.begin(), median, band.end());
        // Even far from the main lobe, keying edges create coherent
        // sidebands in very quiet recordings. Limit the search dynamic
        // range as well as requiring prominence over broadband noise.
        const double cutoff = std::max(4 * *median, *std::max_element(band.begin(), band.end())
                                                   * std::pow(10., -cfg.dynamic_range_db / 10));
        for (int k = first; k < end; ++k) {
            if (sum[k] < cutoff || sum[k] <= sum[k-1] || sum[k] < sum[k+1]) continue;
            // Reject weak local sidelobes in the skirts of a louder peak.
            const auto loudest = std::max_element(sum.begin()+std::max(first,k-6),
                                                   sum.begin()+std::min(end,k+7));
            if (sum[k] >= .025 * *loudest) inspect(k, f.bin_hz, f.hop_s, out);
        }
    }
};

class CwChannelDecoder final : public ChannelDecoder {
    std::unique_ptr<q2g_textdec, decltype(&q2g_textdec_destroy)> d;
public:
    CwChannelDecoder(int sr, double hz)
        : d(q2g_textdec_create(Q2G_MODE_CW, sr, hz), q2g_textdec_destroy)
    {
        if (!d) throw std::runtime_error("CW decoder creation failed");
        q2g_textdec_set_afc(d.get(), 1);
        q2g_textdec_set_squelch(d.get(), 1);
        q2g_textdec_set_cw_wpm_range(d.get(), 5, 35);
        retune(hz);
    }
    void retune(double hz) override
    {
        q2g_textdec_set_passband(d.get(), hz - 50, hz + 50);
        // Routine adjustments move the AFC fence without resetting timing.
        if (std::abs(hz - pitch_hz()) > 8) q2g_textdec_set_carrier(d.get(), hz);
    }
    void process(const int16_t* pcm, int n, std::string& text) override
    {
        char buf[256];
        while (int bytes = q2g_textdec_process(d.get(), pcm, n, buf, sizeof(buf))) {
            text.append(buf, bytes);
            n = 0;
        }
    }
    double pitch_hz() const override { return q2g_textdec_carrier(d.get()); }
    double rate() const override { return q2g_textdec_wpm(d.get()); }
    double snr_db() const override { return q2g_textdec_snr_db(d.get()); }
    const char* rate_unit() const override { return "WPM"; }
};
}

std::unique_ptr<ChannelDetector> cw_detector(SkimConfig cfg)
{
    return std::make_unique<CwDetector>(cfg);
}

DecoderFactory cw_factory()
{
    return [](int rate, double hz) { return std::make_unique<CwChannelDecoder>(rate, hz); };
}

struct Skimmer::Impl {
    struct Slot {
        int id;
        double target, strength;
        int64_t birth, last;
        std::unique_ptr<ChannelDecoder> decoder;
    };
    int sr, hop, until_frame, pos = 0, next_id = 1;
    int64_t samples = 0;
    SkimConfig cfg;
    std::unique_ptr<ChannelDetector> detector;
    DecoderFactory factory;
    vector<int16_t> ring;
    vector<double> hann, time, power;
    vector<std::complex<double>> bins;
    vector<Slot> slots;
    std::map<int, std::string> pending;
    // Provisional channels decode silently from the first detection but stay hidden (no ID,
    // not counted, not drained) until the detection is confident or has persisted.
    struct Prov { Slot slot; std::string text; int64_t first; int hits; };
    vector<Prov> prov;

    Impl(int rate, std::unique_ptr<ChannelDetector> det, DecoderFactory make, SkimConfig c)
        : sr(rate), cfg(c), detector(std::move(det)), factory(std::move(make))
    {
        if (sr < 8000 || sr > 48000 || !detector || !factory || c.max_channels < 1 ||
            !(c.silence_timeout_s > 0 && std::isfinite(c.silence_timeout_s)) ||
            !(c.hop_s > 0 && c.hop_s <= 1 && c.bin_hz >= 1 && c.bin_hz <= sr/4 &&
              c.replay_s >= 0 && c.replay_s <= 60))
            throw std::invalid_argument("Invalid skimmer configuration");
        hop = std::max(1, int(sr*c.hop_s));
        int size = 1;
        while (size * c.bin_hz * std::sqrt(2.) < sr) size *= 2;
        until_frame = size;
        ring.resize(std::max(size, int(sr*c.replay_s)));
        hann.resize(size);
        time.resize(size);
        bins.resize(size/2+1);
        power.resize(bins.size());
        for (int i = 0; i < size; ++i) hann[i] = .5 - .5*std::cos(2*std::acos(-1.)*i/(size-1));
    }

    bool idle(const Slot& s) const { return samples - s.last >= sr*cfg.idle_after_s; }

    auto weakest()
    {
        return std::min_element(slots.begin(), slots.end(), [&](const Slot& a, const Slot& b) {
            return idle(a) != idle(b) ? idle(a) : a.strength < b.strength;
        });
    }

    void retire(const Slot& s)
    {
        auto it = pending.find(s.id);
        if (it != pending.end() && it->second.empty()) pending.erase(it);
    }

    void replay_into(Slot& s, double seconds, std::string& text)
    {
        int count = std::min<int64_t>(samples, int(seconds*sr));
        int start = (pos + int(ring.size()) - count) % ring.size();
        int first = std::min(count, int(ring.size()) - start);
        if (first) s.decoder->process(ring.data()+start, first, text);
        if (count > first) s.decoder->process(ring.data(), count-first, text);
    }

    void replay(Slot& s, double seconds) { replay_into(s, seconds, pending[s.id]); }

    void admit(const Candidate& c)
    {
        for (auto& s : slots) {
            if (std::abs(s.target-c.hz) > cfg.merge_hz) continue;
            if (s.last != samples) {
                if (idle(s)) {
                    // Recover the first marks after a gap without carrying
                    // timing learned from idle noise into the next message.
                    auto fresh = factory(sr, c.hz);
                    if (!fresh) return;
                    s.decoder = std::move(fresh);
                    s.target = c.hz;
                    replay(s, std::min(cfg.replay_s, 2.));
                } else {
                    s.target += .25*(c.hz-s.target);
                    s.decoder->retune(s.target);
                }
                s.strength = c.strength;
                s.last = samples;
            }
            return;
        }
        const bool confident = c.confidence >= cfg.confident_coherence;
        Prov p{};
        auto pv = std::find_if(prov.begin(), prov.end(), [&](const Prov& q) {
            return std::abs(q.slot.target - c.hz) <= cfg.merge_hz;
        });
        if (pv == prov.end()) {
            Slot s{0, c.hz, c.strength, samples, samples, factory(sr, c.hz)};
            if (!s.decoder) return;
            p = Prov{std::move(s), {}, samples, 1};
            replay_into(p.slot, std::min(cfg.replay_s, 2.), p.text);
            if (!confident) {
                // Weakly coherent (QSB, chirp, drift): keep decoding but stay hidden.
                if (prov.size() < 16) prov.push_back(std::move(p));
                return;
            }
        } else {
            auto& q = pv->slot;
            if (q.last != samples) {
                q.target += .3*(c.hz - q.target);
                q.decoder->retune(q.target);
                q.strength = std::max(q.strength, c.strength);
                q.last = samples;
                ++pv->hits;
            }
            if (!confident && (pv->hits < cfg.probation_hits ||
                               samples - pv->first < sr*cfg.probation_s)) return;
            p = std::move(*pv);
            prov.erase(pv);
        }
        if (int(slots.size()) >= cfg.max_channels) {
            auto victim = weakest();
            if (!idle(*victim) && c.strength <= 1.5*victim->strength) return;
            retire(*victim);
            slots.erase(victim);
        }
        p.slot.id = next_id++;
        p.slot.birth = p.first;
        pending[p.slot.id] = std::move(p.text);
        slots.push_back(std::move(p.slot));
    }

    void frame()
    {
        const size_t size = time.size();
        size_t start = (pos + ring.size() - size) % ring.size();
        for (size_t i = 0; i < size; ++i) {
            time[i] = hann[i] * ring[start];
            if (++start == ring.size()) start = 0;
        }
        pocketfft::r2c({size}, {sizeof(double)}, {sizeof(bins[0])}, 0, true,
                       time.data(), bins.data(), 1./size);
        for (size_t i = 0; i < bins.size(); ++i) power[i] = std::norm(bins[i]);
        vector<Candidate> candidates;
        detector->analyze({power, bins, double(sr)/size, double(hop)/sr, samples}, candidates);
        slots.erase(std::remove_if(slots.begin(), slots.end(), [&](const Slot& s) {
            if (samples-s.last < sr*cfg.silence_timeout_s) return false;
            retire(s);
            return true;
        }), slots.end());
        prov.erase(std::remove_if(prov.begin(), prov.end(), [&](const Prov& q) {
            return samples - q.slot.last > sr*cfg.probation_gap_s;
        }), prov.end());
        std::sort(candidates.begin(), candidates.end(), [](auto a, auto b) {
            return a.strength > b.strength;
        });
        for (const auto& c : candidates) admit(c);
    }

    void process(const int16_t* pcm, int n)
    {
        while (pcm && n > 0) {
            int m = std::min({n, until_frame, int(ring.size())-pos});
            for (auto& s : slots) {
                std::string discarded;
                s.decoder->process(pcm, m, idle(s) ? discarded : pending[s.id]);
            }
            for (auto& q : prov) q.slot.decoder->process(pcm, m, q.text);
            std::copy_n(pcm, m, ring.data()+pos);
            pos = (pos+m) % ring.size();
            samples += m;
            pcm += m;
            n -= m;
            until_frame -= m;
            if (!until_frame) {
                frame();
                until_frame = hop;
            }
        }
    }
};

Skimmer::Skimmer(int sr, std::unique_ptr<ChannelDetector> d, DecoderFactory f, SkimConfig c)
    : impl(std::make_unique<Impl>(sr, std::move(d), std::move(f), c)) {}
Skimmer::~Skimmer() = default;
void Skimmer::process(const int16_t* p, int n) { impl->process(p,n); }
int Skimmer::channel_count() const { return impl->slots.size(); }

void Skimmer::set_max_channels(int n)
{
    if (n < 1) return;
    impl->cfg.max_channels = n;
    while (channel_count() > n) {
        auto victim = impl->weakest();
        impl->retire(*victim);
        impl->slots.erase(victim);
    }
}

void Skimmer::set_silence_timeout_s(double t)
{
    if (std::isfinite(t) && t > 0) impl->cfg.silence_timeout_s = t;
}

bool Skimmer::channel_info(int i, q2g_skim_info& out) const
{
    if (i < 0 || i >= channel_count()) return false;
    const auto& s = impl->slots[i];
    const auto& d = *s.decoder;
    out = {s.id, d.pitch_hz(), d.rate(), d.snr_db(),
           impl->idle(s) ? Q2G_SKIM_IDLE : Q2G_SKIM_ACTIVE,
           double(s.last)/impl->sr, double(impl->samples-s.birth)/impl->sr, d.rate_unit()};
    return true;
}

vector<ChannelSnapshot> Skimmer::snapshot() const
{
    vector<ChannelSnapshot> result;
    for (int i = 0; i < channel_count(); ++i) {
        q2g_skim_info a{};
        channel_info(i,a);
        result.push_back({a.id,a.pitch_hz,a.rate,a.rate_unit,a.snr_db,State(a.state),
                          a.last_active_s,a.age_s,impl->pending.at(a.id)});
    }
    return result;
}

int Skimmer::drain_text(int id, char* buf, int len)
{
    if (!buf || len < 1) return 0;
    buf[0] = 0;
    auto it = impl->pending.find(id);
    if (it == impl->pending.end()) return 0;
    auto& text = it->second;
    size_t n = std::min<size_t>(len-1,text.size());
    while (n && n < text.size() && (text[n] & 0xc0) == 0x80) --n;
    std::memcpy(buf,text.data(),n);
    buf[n] = 0;
    text.erase(0,n);
    if (text.empty() && std::none_of(impl->slots.begin(), impl->slots.end(),
                                    [id](const auto& s){ return s.id == id; }))
        impl->pending.erase(it);
    return n;
}
}

using namespace q2g::skim;
struct q2g_skim { Skimmer engine; };

extern "C" q2g_skim* q2g_skim_create(int mode, int sr, int max_channels, double timeout)
{
    if (mode != Q2G_SKIM_CW) return nullptr;
    try {
        SkimConfig cfg;
        cfg.max_channels = max_channels;
        cfg.silence_timeout_s = timeout;
        return new q2g_skim{{sr, cw_detector(cfg), cw_factory(), cfg}};
    } catch (...) { return nullptr; }
}

extern "C" void q2g_skim_destroy(q2g_skim* s) { delete s; }
extern "C" void q2g_skim_set_max_channels(q2g_skim* s, int n)
{
    if (s) s->engine.set_max_channels(n);
}
extern "C" void q2g_skim_set_silence_timeout(q2g_skim* s, double t)
{
    if (s) s->engine.set_silence_timeout_s(t);
}
extern "C" int q2g_skim_process(q2g_skim* s, const int16_t* p, int n)
{
    if (!s || n < 0 || (!p && n)) return -1;
    try {
        s->engine.process(p,n);
        return s->engine.channel_count();
    } catch (...) { return -1; }
}
extern "C" int q2g_skim_channel_count(const q2g_skim* s)
{
    return s ? s->engine.channel_count() : 0;
}
extern "C" int q2g_skim_channel_info(const q2g_skim* s, int i, q2g_skim_info* a)
{
    return s && a && s->engine.channel_info(i,*a);
}
extern "C" int q2g_skim_drain_text(q2g_skim* s, int id, char* buf, int len)
{
    return s ? s->engine.drain_text(id,buf,len) : 0;
}
