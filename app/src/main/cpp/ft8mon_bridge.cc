#include "ft8.h"
#include "unpack.h"

#include <algorithm>
#include <cerrno>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <fstream>
#include <mutex>
#include <string>
#include <vector>

extern int nthreads;
extern int npasses_one;

namespace {
constexpr int sample_rate = 12000;
constexpr int slot_samples = 15 * sample_rate;

std::mutex decode_mutex;
// entry() joins its workers before returning and serializes their callbacks.
std::vector<std::string>* messages;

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

    std::vector<unsigned char> pcm(std::min(data_size, uint32_t(2 * slot_samples)));
    if (!pcm.empty() && !wav.read(reinterpret_cast<char*>(pcm.data()), pcm.size()))
        return false;

    samples.resize(slot_samples, 0.0);
    for (size_t i = 0; i < pcm.size() / 2; ++i) {
        int value = little_endian(pcm.data() + 2 * i, 2);
        if (value >= 32768)
            value -= 65536;
        samples[i] = value / 32768.0;
    }
    return true;
}

int positive_int(const char* name, int fallback, int max)
{
    const char* value = std::getenv(name);
    if (!value)
        return fallback;
    char* end;
    errno = 0;
    const long result = std::strtol(value, &end, 10);
    return !errno && end != value && !*end && result > 0 && result <= max
        ? static_cast<int>(result) : fallback;
}

double budget_seconds()
{
    const char* value = std::getenv("QRG_FT8MON_BUDGET");
    if (!value)
        return 5.0;
    char* end;
    const double seconds = std::strtod(value, &end);
    return end != value && !*end && std::isfinite(seconds) && seconds > 0
        ? seconds : 5.0;
}

int collect_message(int* bits, double, double, double, const char*, double, int, int)
{
    const std::string message = unpack(bits);
    if (std::find(messages->begin(), messages->end(), message) != messages->end())
        return 1; // Already seen. Skip subtraction.
    messages->push_back(message);
    return 2; // New decode. Subtract it from the slot.
}
} // namespace

extern "C" int qrg_decode_ft8_wav(const char* path, char* out, int out_len)
{
    if (!out || out_len < 8)
        return -1;
    out[0] = '\0';

    std::vector<double> samples;
    if (!path || !read_slot(path, samples)) {
        std::snprintf(out, out_len, "wav error -1");
        return -1;
    }

    std::vector<std::string> decoded;
    {
        // Keep the slot-specific callback state and ft8mon globals exclusive.
        std::lock_guard<std::mutex> lock(decode_mutex);
        reset_callsign_hashes();
        nthreads = positive_int("QRG_FT8MON_THREADS", 4, 32);
        npasses_one = positive_int("QRG_FT8MON_PASSES", 3, 100);
        const double budget = budget_seconds();
        int hints[] = {2, 0}; // CQ
        messages = &decoded;
        entry(samples.data(), samples.size(), sample_rate / 2, sample_rate,
              150, 3600, hints, hints, budget, budget, collect_message, 0, nullptr);
        messages = nullptr;
    }

    int written = 0;
    int count = 0;
    for (const std::string& message : decoded) {
        const int n = std::snprintf(out + written, out_len - written, "%s%s",
                                    written ? "\n" : "", message.c_str());
        if (n < 0 || n >= out_len - written)
            break;
        written += n;
        ++count;
    }
    if (!count)
        std::snprintf(out, out_len, "no decode");
    return count;
}
