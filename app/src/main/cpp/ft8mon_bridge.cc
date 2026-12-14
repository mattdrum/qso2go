// QSO2Go FT8 defaults: four frequency workers, four passes, and a nine-second
// slot deadline. QSO2GO_FT8MON_THREADS, QSO2GO_FT8MON_PASSES, and QSO2GO_FT8MON_BUDGET
// override them. QSO2GO_FT8MON_MISS (580) is divided by the worker count, with a
// minimum divisor of two, and limits consecutive attempts without a new message.
// QSO2GO_FT8MON_MIN_SYNC (7 of 21) gates soft decoding by Costas tone agreement.
// Zero disables the sync gate. Workers skip nearby seeds and stop when a pass
// leaves their residual unchanged. The slot cap has no final-pass extension.
// The decoder reuses FFT data, evaluates only needed DFT bins, and fits tones
// directly for subtraction. Each worker cancels its own signals before the last
// pass. LDPC check products and triple-symbol bit maxima are reused.
#include "ft8.h"
#include "ft8_message_filter.h"
#include "unpack.h"

#ifdef __ANDROID__
#include <jni.h>
#endif

#include <algorithm>
#include <cerrno>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <fstream>
#include <iomanip>
#include <locale>
#include <mutex>
#include <optional>
#include <sstream>
#include <string>
#include <vector>

extern int nthreads;
extern int candidate_misses;
extern int min_sync;
extern int npasses_one;
extern double tminus;
extern double tplus;

namespace {
constexpr double default_budget_seconds = 9.0;
constexpr int sample_rate = 12000;
constexpr int legacy_samples = 15 * sample_rate;
constexpr int window_samples = 18 * sample_rate;

std::mutex decode_mutex;
// entry() joins its workers before returning and serializes their callbacks.
struct DecodeDetails {
    std::optional<int> snr;
    double dt;
    int hz;
};

struct SlotDecodes {
    std::vector<std::string> messages;
    std::vector<DecodeDetails> details;
    double nominal_start;
};

SlotDecodes* slot;
// Keep each caller's statistics paired with its decode, including across JNI calls.
thread_local double last_median_dt = 0.0;
thread_local int last_dt_count = 0;
thread_local std::string last_details;

uint32_t little_endian(const unsigned char* bytes, int size)
{
    uint32_t value = 0;
    for (int i = 0; i < size; ++i)
        value |= uint32_t(bytes[i]) << (8 * i);
    return value;
}

bool read_slot(const char* path, std::vector<double>& samples)
{
    std::ifstream wav(path, std::ios::binary);
    unsigned char header[44];
    if (!wav.read(reinterpret_cast<char*>(header), sizeof(header)) ||
        std::memcmp(header, "RIFF", 4) ||
        std::memcmp(header + 8, "WAVEfmt ", 8) ||
        little_endian(header + 16, 4) != 16 ||
        little_endian(header + 20, 2) != 1 ||
        little_endian(header + 22, 2) != 1 ||
        little_endian(header + 24, 4) != sample_rate ||
        little_endian(header + 28, 4) != 2 * sample_rate ||
        little_endian(header + 32, 2) != 2 ||
        little_endian(header + 34, 2) != 16 ||
        std::memcmp(header + 36, "data", 4))
        return false;

    const uint32_t data_size = little_endian(header + 40, 4);
    if (data_size % 2 || uint64_t(data_size) + 36 > little_endian(header + 4, 4))
        return false;

    std::vector<unsigned char> pcm(std::min(data_size, uint32_t(2 * window_samples)));
    if (!pcm.empty() && !wav.read(reinterpret_cast<char*>(pcm.data()), pcm.size()))
        return false;

    samples.resize(data_size / 2 > legacy_samples ? window_samples : legacy_samples, 0.0);
    for (size_t i = 0; i < pcm.size() / 2; ++i) {
        int value = little_endian(pcm.data() + 2 * i, 2);
        if (value >= 32768)
            value -= 65536;
        samples[i] = value / 32768.0;
    }
    return true;
}

int bounded_int(const char* name, int fallback, int min, int max)
{
    const char* value = std::getenv(name);
    if (!value)
        return fallback;
    char* end;
    errno = 0;
    const long result = std::strtol(value, &end, 10);
    return !errno && end != value && !*end && result >= min && result <= max
        ? static_cast<int>(result) : fallback;
}

double budget_seconds()
{
    const char* value = std::getenv("QSO2GO_FT8MON_BUDGET");
    if (!value)
        return default_budget_seconds;
    char* end;
    const double seconds = std::strtod(value, &end);
    return end != value && !*end && std::isfinite(seconds) && seconds > 0
        ? seconds : default_budget_seconds;
}

int collect_message(int* bits, double hz0, double, double offset, const char*, double snr, int, int)
{
    std::string message = unpack(bits);
    // ft8mon marks unresolved hashes as <...22>/<...12>; WSJT-X shows <...>.
    for (const char* tag : {"<...22>", "<...12>", "<...10>"}) {
        for (auto at = message.find(tag); at != std::string::npos; at = message.find(tag))
            message.replace(at, std::strlen(tag), "<...>");
    }
    const bool free_text = std::all_of(bits + 71, bits + 77, [](int bit) { return bit == 0; });
    if (!(free_text ? qso2go_ft8_message_plausible(message.c_str())
                    : qso2go_ft8_structured_message_plausible(message.c_str())))
        return 0; // Let the decoder keep looking at this frequency.
    if (std::find(slot->messages.begin(), slot->messages.end(), message) != slot->messages.end())
        return 1; // Already reported. Workers may still cancel it locally.
    slot->messages.push_back(message);
    const std::optional<int> snr_db = std::isfinite(snr)
        ? std::optional<int>(static_cast<int>(std::lround(snr))) : std::nullopt;
    slot->details.push_back({snr_db, offset - slot->nominal_start, static_cast<int>(std::lround(hz0))});
    return 2; // New decode. Subtract it from the slot.
}
} // namespace

extern "C" double qso2go_ft8_last_median_dt(void) { return last_median_dt; }
extern "C" int qso2go_ft8_last_dt_count(void) { return last_dt_count; }

#ifdef __ANDROID__
extern "C" JNIEXPORT jstring JNICALL
Java_com_drummonds_qso2go_Ft8Bridge_lastDetails(JNIEnv* env, jobject)
{
    return env->NewStringUTF(last_details.c_str());
}
#endif

extern "C" int qso2go_decode_ft8_wav(const char* path, char* out, int out_len)
{
    last_median_dt = 0.0;
    last_dt_count = 0;
    last_details.clear();
    if (!out || out_len < 8)
        return -1;
    out[0] = '\0';

    std::vector<double> samples;
    if (!path || !read_slot(path, samples)) {
        std::snprintf(out, out_len, "wav error -1");
        return -1;
    }

    const bool extended = samples.size() == window_samples;
    SlotDecodes decoded{{}, {}, extended ? 1.5 : 0.5};
    {
        // Keep the slot-specific callback state and ft8mon globals exclusive.
        std::lock_guard<std::mutex> lock(decode_mutex);
        reset_callsign_hashes();
        nthreads = bounded_int("QSO2GO_FT8MON_THREADS", 4, 1, 32);
        candidate_misses = bounded_int("QSO2GO_FT8MON_MISS", 580, 1, 100000);
        min_sync = bounded_int("QSO2GO_FT8MON_MIN_SYNC", 7, 0, 21);
        npasses_one = bounded_int("QSO2GO_FT8MON_PASSES", 4, 1, 100);
        const double budget = budget_seconds();
        int hints[] = {2, 0}; // CQ
        tminus = extended ? 1.5 : 2.2;
        // Leave headroom above +3.5 s for stations already late at the receiver.
        // go() keeps the 216000 real samples and noise-pads its search tail.
        tplus = extended ? 4.4 : 2.4;
        slot = &decoded;
        entry(samples.data(), samples.size(), int(decoded.nominal_start * sample_rate), sample_rate,
              150, 3600, hints, hints, budget, budget, collect_message, 0, nullptr);
        slot = nullptr;
    }

    std::vector<double> dts;
    dts.reserve(decoded.details.size());
    for (const DecodeDetails& detail : decoded.details)
        dts.push_back(detail.dt);
    last_dt_count = dts.size();
    if (!dts.empty()) {
        std::sort(dts.begin(), dts.end());
        last_median_dt = (dts[(dts.size() - 1) / 2] + dts[dts.size() / 2]) / 2.0;
    }

    int written = 0;
    int count = 0;
    std::ostringstream details;
    details.imbue(std::locale::classic());
    details << std::fixed << std::setprecision(1);
    for (const std::string& message : decoded.messages) {
        if (message.size() + (written ? 1 : 0) >= static_cast<size_t>(out_len - written))
            break;
        const int n = std::snprintf(out + written, out_len - written, "%s%s",
                                    written ? "\n" : "", message.c_str());
        if (n < 0 || n >= out_len - written)
            break;
        written += n;
        if (count)
            details << '\n';
        const DecodeDetails& detail = decoded.details[count];
        if (detail.snr)
            details << *detail.snr;
        details << '\t' << detail.dt << '\t' << detail.hz;
        ++count;
    }
    if (!count)
        std::snprintf(out, out_len, "no decode");
    last_details = details.str();
    return count;
}
