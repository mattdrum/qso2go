// Debug WAV hook. This is the ft8_lib bridge, not the WSJT-X decoder.
#include <stdbool.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#include <common/monitor.h>
#include <common/wave.h>
#include <ft8/decode.h>
#include <ft8/message.h>

#define LOG_LEVEL LOG_ERROR
#include <ft8/debug.h>

static const int kMin_score = 10;
static const int kMax_candidates = 140;
static const int kLDPC_iterations = 25;
static const int kMax_decoded_messages = 50;
static const int kFreq_osr = 2;
static const int kTime_osr = 2;

#define CALLSIGN_HASHTABLE_SIZE 256

static struct
{
    char callsign[12];
    uint32_t hash;
} callsign_hashtable[CALLSIGN_HASHTABLE_SIZE];

static void hashtable_init(void)
{
    memset(callsign_hashtable, 0, sizeof(callsign_hashtable));
}

static void hashtable_add(const char* callsign, uint32_t hash)
{
    uint16_t hash10 = (hash >> 12) & 0x3FFu;
    int idx_hash = (hash10 * 23) % CALLSIGN_HASHTABLE_SIZE;
    while (callsign_hashtable[idx_hash].callsign[0] != '\0')
    {
        if (((callsign_hashtable[idx_hash].hash & 0x3FFFFFu) == hash) &&
            (0 == strcmp(callsign_hashtable[idx_hash].callsign, callsign)))
        {
            callsign_hashtable[idx_hash].hash &= 0x3FFFFFu;
            return;
        }
        idx_hash = (idx_hash + 1) % CALLSIGN_HASHTABLE_SIZE;
    }
    strncpy(callsign_hashtable[idx_hash].callsign, callsign, 11);
    callsign_hashtable[idx_hash].callsign[11] = '\0';
    callsign_hashtable[idx_hash].hash = hash;
}

static bool hashtable_lookup(ftx_callsign_hash_type_t hash_type, uint32_t hash, char* callsign)
{
    uint8_t hash_shift = (hash_type == FTX_CALLSIGN_HASH_10_BITS) ? 12 : (hash_type == FTX_CALLSIGN_HASH_12_BITS ? 10 : 0);
    uint16_t hash10 = (hash >> (12 - hash_shift)) & 0x3FFu;
    int idx_hash = (hash10 * 23) % CALLSIGN_HASHTABLE_SIZE;
    while (callsign_hashtable[idx_hash].callsign[0] != '\0')
    {
        if (((callsign_hashtable[idx_hash].hash & 0x3FFFFFu) >> hash_shift) == hash)
        {
            strcpy(callsign, callsign_hashtable[idx_hash].callsign);
            return true;
        }
        idx_hash = (idx_hash + 1) % CALLSIGN_HASHTABLE_SIZE;
    }
    callsign[0] = '\0';
    return false;
}

static ftx_callsign_hash_interface_t hash_if = {
    .lookup_hash = hashtable_lookup,
    .save_hash = hashtable_add
};

int qrg_decode_ft8_wav(const char* path, char* out, int out_len)
{
    if (path == NULL || out == NULL || out_len < 8)
        return -1;
    out[0] = '\0';

    const int slot_samples = 15 * 12000;
    float* signal = (float*)malloc(sizeof(float) * slot_samples);
    if (signal == NULL)
        return -1;
    int num_samples = slot_samples;
    int sample_rate = 12000;
    int rc = load_wav(signal, &num_samples, &sample_rate, path);
    if (rc < 0)
    {
        free(signal);
        snprintf(out, out_len, "wav error %d", rc);
        return -1;
    }

    monitor_t mon;
    monitor_config_t mon_cfg = {
        .f_min = 200,
        .f_max = 3000,
        .sample_rate = sample_rate,
        .time_osr = kTime_osr,
        .freq_osr = kFreq_osr,
        .protocol = FTX_PROTOCOL_FT8
    };
    hashtable_init();
    monitor_init(&mon, &mon_cfg);

    for (int frame_pos = 0; frame_pos + mon.block_size <= num_samples; frame_pos += mon.block_size)
        monitor_process(&mon, signal + frame_pos);
    free(signal);

    const ftx_waterfall_t* wf = &mon.wf;
    ftx_candidate_t candidate_list[kMax_candidates];
    int num_candidates = ftx_find_candidates(wf, kMax_candidates, candidate_list, kMin_score);
    ftx_message_t decoded[kMax_decoded_messages];
    ftx_message_t* decoded_hashtable[kMax_decoded_messages];
    for (int i = 0; i < kMax_decoded_messages; ++i)
        decoded_hashtable[i] = NULL;

    int written = 0;
    int count = 0;
    for (int idx = 0; idx < num_candidates; ++idx)
    {
        const ftx_candidate_t* cand = &candidate_list[idx];
        ftx_message_t message;
        ftx_decode_status_t status;
        if (!ftx_decode_candidate(wf, cand, kLDPC_iterations, &message, &status))
            continue;

        int idx_hash = message.hash % kMax_decoded_messages;
        bool found_empty_slot = false;
        bool found_duplicate = false;
        do
        {
            if (decoded_hashtable[idx_hash] == NULL)
                found_empty_slot = true;
            else if ((decoded_hashtable[idx_hash]->hash == message.hash) &&
                     (0 == memcmp(decoded_hashtable[idx_hash]->payload, message.payload, sizeof(message.payload))))
                found_duplicate = true;
            else
                idx_hash = (idx_hash + 1) % kMax_decoded_messages;
        } while (!found_empty_slot && !found_duplicate);

        if (!found_empty_slot)
            continue;
        memcpy(&decoded[idx_hash], &message, sizeof(message));
        decoded_hashtable[idx_hash] = &decoded[idx_hash];
        char text[FTX_MAX_MESSAGE_LENGTH];
        ftx_message_offsets_t offsets;
        if (ftx_message_decode(&message, &hash_if, text, &offsets) != FTX_MESSAGE_RC_OK)
            continue;
        int n = snprintf(out + written, out_len - written, "%s%s", written ? "\n" : "", text);
        if (n < 0 || n >= out_len - written)
            break;
        written += n;
        ++count;
    }
    monitor_free(&mon);
    if (count == 0)
        snprintf(out, out_len, "no decode");
    return count;
}

#ifdef QRG_HOST_TEST
int main(int argc, char** argv)
{
    char out[256];
    if (argc < 2)
        return 2;
    int n = qrg_decode_ft8_wav(argv[1], out, sizeof(out));
    printf("%s\n", out);
    if (n < 1 || strstr(out, "K1ABC W9XYZ EN37") == NULL)
        return 1;
    return 0;
}
#endif
