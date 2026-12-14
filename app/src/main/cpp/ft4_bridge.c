// SPDX-License-Identifier: GPL-3.0-or-later
#include <common/monitor.h>
#include <ft8/message.h>

#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

enum { sample_rate = 12000, max_candidates = 300, min_score = 5,
       ldpc_iterations = 50, hash_slots = 2 * max_candidates };

static _Thread_local char last_details[max_candidates * 32];

const char* qso2go_ft4_last_details(void)
{
    return last_details;
}

static uint32_t little_endian(const unsigned char* bytes, int size)
{
    uint32_t value = 0;
    for (int i = 0; i < size; ++i)
        value |= (uint32_t)bytes[i] << (8 * i);
    return value;
}

static bool read_waterfall(FILE* wav, monitor_t* monitor, uint32_t* samples)
{
    unsigned char header[44];
    if (fread(header, 1, sizeof(header), wav) != sizeof(header) ||
        memcmp(header, "RIFF", 4) || memcmp(header + 8, "WAVEfmt ", 8) ||
        little_endian(header + 16, 4) != 16 || little_endian(header + 20, 2) != 1 ||
        little_endian(header + 22, 2) != 1 || little_endian(header + 24, 4) != sample_rate ||
        little_endian(header + 28, 4) != 2 * sample_rate ||
        little_endian(header + 32, 2) != 2 || little_endian(header + 34, 2) != 16 ||
        memcmp(header + 36, "data", 4))
        return false;

    const uint32_t bytes = little_endian(header + 40, 4);
    if (bytes % 2 || (uint64_t)bytes + 36 > little_endian(header + 4, 4))
        return false;

    *samples = bytes / 2;
    const int block_size = (int)(sample_rate * FT4_SYMBOL_PERIOD);
    const uint32_t blocks = (*samples + block_size - 1) / block_size;
    // ft8_lib stores candidate time offsets in int16_t.
    if (blocks > INT16_MAX)
        return false;

    const monitor_config_t config = {
        .f_min = 100, .f_max = 3000, .sample_rate = sample_rate,
        .time_osr = 2, .freq_osr = 2, .protocol = FTX_PROTOCOL_FT4,
        .max_blocks = blocks,
    };
    monitor_init(monitor, &config);
    if (!monitor->wf.mag)
        return false;

    unsigned char pcm[2 * block_size];
    float frame[block_size];
    for (uint32_t offset = 0; offset < *samples; offset += block_size) {
        uint32_t count = *samples - offset;
        if (count > (uint32_t)block_size)
            count = block_size;
        if (fread(pcm, 2, count, wav) != count)
            return false;
        for (uint32_t i = 0; i < count; ++i) {
            int value = little_endian(pcm + 2 * i, 2);
            frame[i] = (value < 32768 ? value : value - 65536) / 32768.0f;
        }
        for (int i = count; i < block_size; ++i)
            frame[i] = 0.0f;
        monitor_process(monitor, frame);
    }
    return true;
}

int qso2go_decode_ft4_wav(const char* path, char* out, int out_len)
{
    last_details[0] = '\0';
    if (!out || out_len < 8)
        return -1;

    monitor_t monitor = {0};
    uint32_t samples;
    FILE* wav = path ? fopen(path, "rb") : NULL;
    bool valid = wav && read_waterfall(wav, &monitor, &samples);
    if (wav)
        fclose(wav);
    if (!valid) {
        monitor_free(&monitor);
        snprintf(out, out_len, "wav error -1");
        return -1;
    }

    ftx_candidate_t candidates[max_candidates];
    int found = ftx_find_candidates(&monitor.wf, max_candidates, candidates, min_score);
    int written = 0;
    int details_written = 0;
    int count = 0;
    ftx_message_t messages[max_candidates];
    const ftx_message_t* seen[hash_slots] = {0};
    for (int i = 0; i < found; ++i) {
        const ftx_candidate_t* candidate = &candidates[i];
        ftx_message_t message;
        ftx_decode_status_t status;
        if (!ftx_decode_candidate(&monitor.wf, candidate, ldpc_iterations, &message, &status))
            continue;

        int bucket = message.hash % hash_slots;
        while (seen[bucket] &&
               (seen[bucket]->hash != message.hash ||
                memcmp(seen[bucket]->payload, message.payload, sizeof(message.payload))))
            bucket = (bucket + 1) % hash_slots;
        if (seen[bucket])
            continue;

        char text[FTX_MAX_MESSAGE_LENGTH];
        ftx_message_offsets_t offsets;
        if (ftx_message_decode(&message, NULL, text, &offsets) != FTX_MESSAGE_RC_OK)
            continue;
        if (strlen(text) + (count != 0) >= (size_t)(out_len - written))
            break;

        messages[count] = message;
        seen[bucket] = &messages[count];
        written += snprintf(out + written, out_len - written, "%s%s", count ? "\n" : "", text);

        const float hz = (monitor.min_bin + candidate->freq_offset +
                          (float)candidate->freq_sub / monitor.wf.freq_osr) / monitor.symbol_period;
        const float time = (candidate->time_offset +
                            (float)candidate->time_sub / monitor.wf.time_osr) * monitor.symbol_period;
        // App windows have one second of lead-in. Sync score is not an SNR measurement.
        const long dt = lroundf(10 * (time - (samples > 7.5 * sample_rate ? 1.0f : 0.0f)));
        details_written += snprintf(last_details + details_written, sizeof(last_details) - details_written,
                                    "%s\t%s%ld.%ld\t%ld", count ? "\n" : "", dt < 0 ? "-" : "",
                                    labs(dt / 10), labs(dt % 10), lroundf(hz));
        ++count;
    }
    monitor_free(&monitor);
    if (!count)
        snprintf(out, out_len, "no decode");
    return count;
}
