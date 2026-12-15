// SPDX-License-Identifier: GPL-3.0-or-later
#ifndef Q2G_SKIMMER_H
#define Q2G_SKIMMER_H

#include <stdint.h>
#ifdef __cplusplus
extern "C" {
#endif

/** Serialize all calls (including reads and destruction) per handle.
 * All times are seconds of input audio. IDs are unique within a handle.
 * pitch_hz is the positive audio offset a future transmit path should use
 * for "reply on this frequency". The radio layer supplies dial and sideband.
 */
typedef struct q2g_skim q2g_skim;
enum { Q2G_SKIM_CW = 0 };
enum { Q2G_SKIM_ACTIVE = 0, Q2G_SKIM_IDLE = 1 };
typedef struct {
    int id;
    double pitch_hz, rate, snr_db;
    int state;
    double last_active_s; // timestamp since stream start
    double age_s;         // elapsed since allocation, excluding replay
    const char* rate_unit; // static storage
} q2g_skim_info;

/** Returns NULL for unsupported modes, rates outside 8000..48000 or
 * nonpositive limits. Reducing capacity releases idle/weakest slots first. */
q2g_skim* q2g_skim_create(int mode, int sample_rate, int max_channels, double silence_timeout_s);
void q2g_skim_destroy(q2g_skim*);
void q2g_skim_set_max_channels(q2g_skim*, int max_channels);
void q2g_skim_set_silence_timeout(q2g_skim*, double seconds);
/** Signed 16-bit mono. Returns live count, or -1 on error. */
int q2g_skim_process(q2g_skim*, const int16_t* pcm, int n);
int q2g_skim_channel_count(const q2g_skim*);
/** Returns 1 on success, 0 for invalid index or argument. */
int q2g_skim_channel_info(const q2g_skim*, int index, q2g_skim_info*);
/** Consume up to len-1 UTF-8 bytes, NUL terminate and return byte count.
 * Poll regularly, including a final drain by ID after disappearance.
 * Text remains queued until consumed or the handle is destroyed. */
int q2g_skim_drain_text(q2g_skim*, int id, char* buf, int len);

#ifdef __cplusplus
}
#include <complex>
#include <functional>
#include <memory>
#include <string>
#include <vector>

namespace q2g::skim {
struct SkimConfig {
    int max_channels = 8;
    double silence_timeout_s = 30;
    double idle_after_s = 3;
    double merge_hz = 30;
    double replay_s = 2;
    double low_hz = 200, high_hz = 2800;
    double bin_hz = 15, hop_s = .008;
    // CW detector settings. down_db is the higher key-down threshold.
    double window_s = 3, analysis_s = .16;
    int min_transitions = 6;
    double min_duty = .10, max_duty = .90;
    double down_db = 11, up_db = 7;
    double min_coherence = .55;
    // Candidates below confident_coherence are decoded provisionally and stay hidden until they
    // have been re-detected probation_hits times over probation_s with gaps under probation_gap_s.
    double confident_coherence = .84, probation_s = 3.5, probation_gap_s = .8;
    int probation_hits = 12;
    double dynamic_range_db = 45; // reject distant keying sidebands below this range
};

/** One Hann STFT frame per call. power[k] is linear power at k*bin_hz,
 * DC through Nyquist. Copy any required history before returning. */
struct SpectrumFrameBlock {
    const std::vector<double>& power;
    const std::vector<std::complex<double>>& bins; // unscaled phase, same indexing
    double bin_hz, hop_s;
    int64_t end_sample;
};
/** confidence is the detector's 0..1 certainty; low-confidence candidates must persist
 * (see SkimConfig::probation_s) before a channel is spawned. */
struct Candidate { double hz, snr_db, strength; double confidence = 1; };

/** To add e.g. PSK31, implement a symbol/sideband detector here and
 * pair it with a decoder factory in q2g_skim_create. Append recent
 * detections only, with comparable linear strengths for slot admission.
 * Empty output between analyses is fine. The engine owns all timeouts. */
class ChannelDetector {
public:
    virtual ~ChannelDetector() = default;
    virtual void analyze(const SpectrumFrameBlock&, std::vector<Candidate>&) = 0;
    virtual const char* mode_name() const = 0;
};

/** One instance per live ID, renewed on resumption after idle. Append decoded UTF-8 to text_out. The first
 * calls replay full-band history in chronological order. Own AFC and
 * timing locally. Return the tracked reply offset and a static unit string
 * ("WPM" for CW or "baud" for PSK). */
class ChannelDecoder {
public:
    virtual ~ChannelDecoder() = default;
    virtual void process(const int16_t* pcm, int n, std::string& text_out) = 0;
    virtual void retune(double hz) = 0;
    virtual double pitch_hz() const = 0;
    virtual double rate() const = 0;
    virtual double snr_db() const = 0;
    virtual const char* rate_unit() const = 0;
};
using DecoderFactory = std::function<std::unique_ptr<ChannelDecoder>(int sample_rate, double hz)>;
/** Built-in plug-in pair. Pass the same config to cw_detector and Skimmer.
 * Detection assumes a phase-continuous keyed oscillator. Fast drift,
 * per-mark phase resets, fading or weak marks can prevent acquisition.
 * Decoder SNR is the current envelope peak/noise ratio, not the input
 * SNR referenced to 2500 Hz. It falls during silence. */
std::unique_ptr<ChannelDetector> cw_detector(SkimConfig = {});
DecoderFactory cw_factory();

enum class State { Active = Q2G_SKIM_ACTIVE, Idle = Q2G_SKIM_IDLE };
struct ChannelSnapshot {
    int id;
    double pitch_hz, rate;
    const char* rate_unit;
    double snr_db;
    State state;
    double last_active_s, age_s;
    std::string text_since_last_drain;
};

/** Construct with a detector and matching factory. CW merges unresolved
 * stations within merge_hz. At close spacing separate detections do not
 * guarantee readable text because the decoder filters overlap. A 20 Hz
 * pair can merge, and a 60 Hz pair can have errors even when resolved.
 * Idle decoder output is discarded. Reacquisition replays recent audio
 * under the same ID until the inactivity timeout releases that slot. */
class Skimmer {
public:
    Skimmer(int sample_rate, std::unique_ptr<ChannelDetector>, DecoderFactory, SkimConfig = {});
    ~Skimmer();
    void process(const int16_t*, int n);
    void set_max_channels(int);
    void set_silence_timeout_s(double);
    int channel_count() const;
    bool channel_info(int index, q2g_skim_info&) const;
    /** Non-consuming copy of all live channels. Use drain_text to acknowledge. */
    std::vector<ChannelSnapshot> snapshot() const;
    int drain_text(int id, char* buf, int len);
private:
    struct Impl;
    std::unique_ptr<Impl> impl;
};
}
#endif
#endif
