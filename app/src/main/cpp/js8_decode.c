// GPL-3.0-or-later. JS8-specific receive path, adapted from pinned JS8Call
// bpdecode174.f90, JS8.cpp and Varicode. See third_party/js8call/README.md.
// Only the shared 8-FSK spectrogram/candidate search comes from MIT ft8_lib.
#include <math.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <common/monitor.h>
#include <ft8/decode.h>
#include "js8_tables.h"
#include "js8_dictionary.h"

static uint64_t bits_value(const uint8_t *bits, int start, int length) {
    uint64_t v = 0;
    for (int i = 0; i < length; ++i) v = (v << 1) | bits[start+i];
    return v;
}

// Boost augmented_crc<12,0xc06>(11 zero-CRC bytes) XOR 42, as JS8Call.
static unsigned js8_crc(const uint8_t bits[87]) {
    unsigned crc = 0;
    for (int i = 0; i < 88; ++i) {
        unsigned top = crc & 0x800;
        crc = ((crc << 1) | (i < 75 ? bits[i] : 0)) & 0xfff;
        if (top) crc ^= 0xc06;
    }
    return crc ^ 42;
}

// Sum-product decoding on the JS8 (174,87) graph, NOT FT8 (174,91).
static int js8_bp(const float llr[174], uint8_t message[87]) {
    float to_check[87][7] = {{0}}, from_check[87][7] = {{0}}, belief[174];
    uint8_t hard[174];
    for (int iteration = 0; iteration <= 50; ++iteration) {
        memcpy(belief, llr, sizeof belief);
        for (int c = 0; c < 87; ++c)
            for (int e = 0; e < 7 && js8_checks[c][e] >= 0; ++e)
                belief[js8_checks[c][e]] += from_check[c][e];
        for (int i = 0; i < 174; ++i) hard[i] = belief[i] > 0;
        int failed = 0;
        for (int c = 0; c < 87; ++c) {
            int parity = 0;
            for (int e = 0; e < 7 && js8_checks[c][e] >= 0; ++e) parity ^= hard[js8_checks[c][e]];
            failed += parity;
        }
        if (!failed) {
            memcpy(message, hard + 87, 87);
            return bits_value(message, 75, 12) == js8_crc(message);
        }
        for (int c = 0; c < 87; ++c) {
            int degree = 0;
            while (degree < 7 && js8_checks[c][degree] >= 0) ++degree;
            for (int e = 0; e < degree; ++e)
                to_check[c][e] = tanhf(-0.5f * (belief[js8_checks[c][e]] - from_check[c][e]));
            for (int e = 0; e < degree; ++e) {
                float product = 1;
                for (int k = 0; k < degree; ++k) if (k != e) product *= to_check[c][k];
                product = fmaxf(-0.999999f, fminf(0.999999f, product));
                from_check[c][e] = -2 * atanhf(product);
            }
        }
    }
    return 0;
}

static int js8_find_candidates(const ftx_waterfall_t *wf, ftx_candidate_t candidates[140]) {
    static const int costas[7] = {4,2,5,6,1,3,0};
    int count = 0;
    for (int time = -6; time < wf->num_blocks - 73; ++time)
    for (int ts = 0; ts < wf->time_osr; ++ts)
    for (int fs = 0; fs < wf->freq_osr; ++fs)
    for (int freq = 0; freq + 7 < wf->num_bins; ++freq) {
        int sum = 0, samples = 0;
        for (int group = 0; group < 3; ++group)
        for (int s = 0; s < 7; ++s) {
            int block = time + 36*group + s;
            if (block < 0 || block >= wf->num_blocks) continue;
            int off = (((block*wf->time_osr+ts)*wf->freq_osr+fs)*wf->num_bins)+freq;
            const WF_ELEM_T *mag = wf->mag + off;
            int tone = costas[s];
            for (int other=0; other<8; ++other) if (other != tone) {
                sum += WF_ELEM_MAG_INT(mag[tone]) - WF_ELEM_MAG_INT(mag[other]);
                ++samples;
            }
        }
        int score = samples ? sum/samples : 0;
        if (score < 10) continue;
        ftx_candidate_t candidate = {.time_offset=time,.time_sub=ts,.freq_offset=freq,.freq_sub=fs,.score=score};
        if (count < 140) candidates[count++] = candidate;
        else {
            int worst = 0;
            for (int i=1; i<count; ++i) if (candidates[i].score < candidates[worst].score) worst=i;
            if (score > candidates[worst].score) candidates[worst] = candidate;
        }
    }
    // Strongest first; deterministic order for equal scores.
    for (int i=1; i<count; ++i) {
        ftx_candidate_t value = candidates[i]; int j=i;
        while(j>0 && candidates[j-1].score < value.score) {candidates[j]=candidates[j-1]; --j;}
        candidates[j]=value;
    }
    return count;
}

static int js8_extract(const ftx_waterfall_t *wf, const ftx_candidate_t *cand, float llr[174]) {
    for (int s = 0; s < 58; ++s) {
        int block = cand->time_offset + s + (s < 29 ? 7 : 14);
        if (block < 0 || block >= wf->num_blocks) return 0;
        int offset = (((block * wf->time_osr + cand->time_sub) * wf->freq_osr + cand->freq_sub)
                      * wf->num_bins) + cand->freq_offset;
        const WF_ELEM_T *mag = wf->mag + offset;
        // JS8 uses straight binary tone mapping, not FT8 Gray mapping.
        for (int b = 0; b < 3; ++b) {
            float one = -1000, zero = -1000;
            for (int tone = 0; tone < 8; ++tone) {
                float level = WF_ELEM_MAG_INT(mag[tone]);
                if (tone & (4 >> b)) one = fmaxf(one, level); else zero = fmaxf(zero, level);
            }
            llr[3*s+b] = (one-zero) * 0.2f;
        }
    }
    float sum = 0;
    for (int i = 0; i < 174; ++i) sum += llr[i] * llr[i];
    if (sum < 0.001f) return 0;
    float scale = sqrtf(174 * 8.0f / sum);
    for (int i = 0; i < 174; ++i) llr[i] *= scale;
    return 1;
}

static int unpack_compound_cq(const uint8_t *bits, char *out, int size) {
    if (bits_value(bits, 0, 3) != 0) return 0;
    static const char alphabet[] = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ /@";
    uint64_t call = bits_value(bits, 3, 50);
    char word[12], compact[12]; word[11] = 0;
    for (int i = 10; i >= 0; --i) {
        int base = i == 0 ? 39 : (i == 3 || i == 7 ? 2 : 38);
        int digit = call % base; call /= base;
        word[i] = i == 3 || i == 7 ? (digit ? '/' : ' ') : alphabet[digit];
    }
    if (call) return 0;
    int used = 0;
    for (int i = 0; i < 11; ++i) if (word[i] != ' ') compact[used++] = word[i];
    compact[used] = 0;
    if (!used) return 0;
    unsigned extra = (bits_value(bits, 53, 11) << 5) | bits_value(bits, 64, 5);
    unsigned grid = extra & 32767;
    char locator[5] = "";
    if (grid < 32400) {
        unsigned lon = 179 - grid / 180, lat = grid % 180;
        locator[0] = 'A' + lon / 10; locator[1] = 'A' + lat / 10;
        locator[2] = '0' + lon % 10; locator[3] = '0' + lat % 10; locator[4] = 0;
    }
    static const char *cq[] = {"CQ CQ CQ","CQ DX","CQ QRP","CQ CONTEST","CQ FIELD","CQ FD","CQ CQ","CQ"};
    const char *kind = extra & 32768 ? cq[bits_value(bits,69,3)] : "HB";
    int n = snprintf(out, size, "%s: %s%s%s", compact, kind, locator[0] ? " " : "", locator);
    return n > 0 && n < size;
}

// Strict dense decoding: reject incomplete/out-of-range words rather than
// emitting a plausible prefix of a malformed frame.
static int unpack_dense(const uint8_t *bits, int start, int end, char *out, int size) {
    int written = 0;
    while (start < end) {
        unsigned index = 0, base = 0, power = 7;
        int continuation = 0;
        for (;;) {
            if (end-start < 4) return 0;
            unsigned word = bits_value(bits,start,4); start += 4;
            if (word < 7) {
                index = index*7 + word + base;
                break;
            }
            if (++continuation > 7) return 0;
            index = index*9 + word-7;
            base += power; power *= 9;
        }
        if (index >= 262144 || start >= end) return 0;
        int separate = bits[start++];
        const unsigned char *word = (const unsigned char *)js8_dictionary[index];
        while (*word) {
            unsigned ch = *word++;
            int need = ch < 128 ? 1 : 2;
            if (written+need >= size) return 0;
            if (ch >= 128) out[written++] = 0xc0 | (ch >> 6);
            out[written++] = ch < 128 ? ch : (0x80 | (ch & 63));
        }
        if (separate) {
            if (written+1 >= size) return 0;
            out[written++] = ' ';
        }
    }
    out[written] = 0;
    return written > 0;
}

static int unpack_js8(const uint8_t *bits, char *out, int size) {
    int header = bits_value(bits,72,3);
    if (header & 4) {
        int end = 71;
        while (end >= 0 && bits[end]) --end;
        return end > 0 && unpack_dense(bits,0,end,out,size);
    }
    return unpack_compound_cq(bits,out,size);
}

static unsigned le16(const unsigned char *p) { return p[0] | (unsigned)p[1]<<8; }
static unsigned le32(const unsigned char *p) { return le16(p) | le16(p+2)<<16; }

// Bounds-checked RIFF reader: mono 16-bit PCM, 12 kHz, at most two Slow periods.
// Reject truncation, malformed headers and unsupported formats before DSP.
static int js8_load_wav(const char *path, float *signal) {
    FILE *file = fopen(path,"rb");
    if (!file) return -1;
    unsigned char header[16]; int result = -1, have_format = 0;
    if (fseek(file,0,SEEK_END)) goto done;
    long length = ftell(file);
    if (length < 44 || length > 16*1024*1024 || fseek(file,0,SEEK_SET)) goto done;
    if (fread(header,1,12,file) != 12 || memcmp(header,"RIFF",4) || memcmp(header+8,"WAVE",4)
        || le32(header+4) != (unsigned long)length-8) goto done;
    while (ftell(file)+8 <= length) {
        if (fread(header,1,8,file) != 8) goto done;
        unsigned size = le32(header+4);
        long next = ftell(file) + size + (size & 1);
        if (next > length) goto done;
        if (!memcmp(header,"fmt ",4)) {
            if (size < 16 || fread(header,1,16,file) != 16) goto done;
            if (le16(header)!=1 || le16(header+2)!=1 || le32(header+4)!=12000
                || le32(header+8)!=24000 || le16(header+12)!=2 || le16(header+14)!=16) goto done;
            have_format = 1;
        } else if (!memcmp(header,"data",4)) {
            if (!have_format || size%2 || size/2 < 79*384 || size/2 > 60*12000) goto done;
            for (unsigned i=0;i<size/2;++i) {
                unsigned char sample[2];
                if (fread(sample,1,2,file)!=2) goto done;
                signal[i] = (int16_t)le16(sample)/32768.0f;
            }
            result = size/2;
            goto done;
        }
        if (fseek(file,next,SEEK_SET)) goto done;
    }
 done:
    fclose(file);
    return result;
}

int qso2go_decode_js8_wav(const char *path, char *out, int out_len) {
    if (!out || out_len < 16) return -1;
    out[0] = 0;
    if (!path) { snprintf(out,out_len,"wav error"); return -1; }
    float *signal = malloc(60 * 12000 * sizeof *signal);
    if (!signal) { snprintf(out,out_len,"memory error"); return -1; }
    int count = js8_load_wav(path,signal);
    if (count < 0) {
        free(signal); snprintf(out,out_len,"wav error: expected 12 kHz mono PCM slot"); return -1;
    }
    monitor_t mon;
    monitor_config_t cfg = {.f_min=200,.f_max=3000,.sample_rate=12000,.time_osr=2,.freq_osr=2,.protocol=FTX_PROTOCOL_FT8};
    monitor_init(&mon,&cfg);
    // ft8_lib initializes for a 15 s slot; expand the waterfall for the entire
    // bounded WAV before feeding it. Do not silently discard the second half.
    if (count > 15 * 12000) {
        free(mon.wf.mag);
        mon.wf.max_blocks = count / mon.block_size;
        mon.wf.mag = calloc((size_t)mon.wf.max_blocks * mon.wf.block_stride, sizeof *mon.wf.mag);
        if (!mon.wf.mag) {
            monitor_free(&mon); free(signal); snprintf(out,out_len,"memory error"); return -1;
        }
    }
    for (int i=0;i+mon.block_size<=count;i+=mon.block_size) monitor_process(&mon,signal+i);
    free(signal);
    ftx_candidate_t candidates[140];
    int total = js8_find_candidates(&mon.wf,candidates);
    uint8_t seen[80][75]; int decoded=0,written=0;
    for (int c=0;c<total && decoded<80;++c) {
        float llr[174]; uint8_t bits[87]; char text[256];
        if (!js8_extract(&mon.wf,&candidates[c],llr) || !js8_bp(llr,bits)) continue;
        if (!unpack_js8(bits,text,sizeof text)) continue;
        int duplicate=0;
        for(int i=0;i<decoded;++i) if(!memcmp(bits,seen[i],75)) duplicate=1;
        if(duplicate) continue;
        int n=snprintf(out+written,out_len-written,"%s%s",written ? "\n" : "",text);
        if(n<0 || n>=out_len-written) break;
        memcpy(seen[decoded++],bits,75); written+=n;
    }
    monitor_free(&mon);
    if(!decoded) snprintf(out,out_len,"no decode");
    return decoded;
}

static int js8_find_speed_candidates(const ftx_waterfall_t *wf, const int costas[3][7], ftx_candidate_t candidates[140]) {
    int count = 0;
    for (int time = -8; time < wf->num_blocks - 73; ++time)
    for (int ts = 0; ts < wf->time_osr; ++ts)
    for (int fs = 0; fs < wf->freq_osr; ++fs)
    for (int freq = 0; freq + 7 < wf->num_bins; ++freq) {
        int sum = 0, samples = 0;
        for (int group = 0; group < 3; ++group)
        for (int s = 0; s < 7; ++s) {
            int block = time + 36*group + s;
            if (block < 0 || block >= wf->num_blocks) continue;
            int off = (((block*wf->time_osr+ts)*wf->freq_osr+fs)*wf->num_bins)+freq;
            const WF_ELEM_T *mag = wf->mag + off;
            int tone = costas[group][s];
            for (int other=0; other<8; ++other) if (other != tone) {
                sum += WF_ELEM_MAG_INT(mag[tone]) - WF_ELEM_MAG_INT(mag[other]);
                ++samples;
            }
        }
        int score = samples ? sum/samples : 0;
        if (score < 10) continue;
        ftx_candidate_t candidate = {.time_offset=time,.time_sub=ts,.freq_offset=freq,.freq_sub=fs,.score=score};
        if (count < 140) candidates[count++] = candidate;
        else {
            int worst = 0;
            for (int i=1; i<count; ++i) if (candidates[i].score < candidates[worst].score) worst=i;
            if (score > candidates[worst].score) candidates[worst] = candidate;
        }
    }
    for (int i=1; i<count; ++i) {
        ftx_candidate_t value = candidates[i]; int j=i;
        while(j>0 && candidates[j-1].score < value.score) {candidates[j]=candidates[j-1]; --j;}
        candidates[j]=value;
    }
    return count;
}

static int js8_decode_grid(const ftx_waterfall_t *wf, const int costas[3][7], char *out, int out_len) {
    ftx_candidate_t candidates[140];
    int total = js8_find_speed_candidates(wf, costas, candidates);
    uint8_t seen[80][75]; int decoded=0, written=0;
    for (int c=0;c<total && decoded<80;++c) {
        float llr[174]; uint8_t bits[87]; char text[256];
        if (!js8_extract(wf,&candidates[c],llr) || !js8_bp(llr,bits)) continue;
        if (!unpack_js8(bits,text,sizeof text)) continue;
        int duplicate=0;
        for(int i=0;i<decoded;++i) if(!memcmp(bits,seen[i],75)) duplicate=1;
        if(duplicate) continue;
        int n=snprintf(out+written,out_len-written,"%s%s",written ? "\n" : "",text);
        if(n<0 || n>=out_len-written) break;
        memcpy(seen[decoded++],bits,75); written+=n;
    }
    if(!decoded) snprintf(out,out_len,"no decode");
    return decoded;
}

int qso2go_decode_js8_wav_speed(const char *path, int speed, char *out, int out_len) {
    static const int original[3][7] = {{4,2,5,6,1,3,0},{4,2,5,6,1,3,0},{4,2,5,6,1,3,0}};
    static const int modified[3][7] = {{0,6,2,3,5,4,1},{1,5,0,2,3,6,4},{2,5,0,6,4,1,3}};
    int samples = 0;
    switch (speed) {
        case 0: samples = 1920; break;
        case 1: samples = 1200; break;
        case 2: samples = 600; break;
        case 4: samples = 3840; break;
        case 8: samples = 384; break;
        default: if (out && out_len > 0) snprintf(out,out_len,"no decode"); return 0;
    }
    if (speed == 0) return qso2go_decode_js8_wav(path, out, out_len);
    if (!out || out_len < 16) return -1;
    out[0] = 0;
    if (!path) { snprintf(out,out_len,"wav error"); return -1; }
    float *signal = malloc(60 * 12000 * sizeof *signal);
    if (!signal) { snprintf(out,out_len,"memory error"); return -1; }
    int count = js8_load_wav(path, signal);
    if (count < 79 * samples) {
        free(signal); snprintf(out,out_len, count < 0 ? "wav error: expected 12 kHz mono PCM slot" : "no decode"); return count < 0 ? -1 : 0;
    }
    const int time_osr = 2, freq_osr = 2, nfft = samples * freq_osr;
    const int min_bin = (int)(200.0 * samples / 12000.0);
    const int max_bin = (int)(3000.0 * samples / 12000.0) + 8;
    const int num_bins = max_bin - min_bin;
    const int max_blocks = count / samples;
    ftx_waterfall_t wf = {.max_blocks=max_blocks,.num_blocks=0,.num_bins=num_bins,.time_osr=time_osr,.freq_osr=freq_osr,
        .block_stride=time_osr*freq_osr*num_bins,.protocol=FTX_PROTOCOL_FT8};
    wf.mag = calloc((size_t)max_blocks * wf.block_stride, sizeof *wf.mag);
    size_t work_size = 0;
    kiss_fftr_alloc(nfft, 0, 0, &work_size);
    void *work = malloc(work_size);
    kiss_fftr_cfg cfg = kiss_fftr_alloc(nfft, 0, work, &work_size);
    float *window = malloc(nfft * sizeof *window);
    float *frame = calloc(nfft, sizeof *frame);
    kiss_fft_scalar *timedata = malloc(nfft * sizeof *timedata);
    kiss_fft_cpx *freqdata = malloc((nfft/2+1) * sizeof *freqdata);
    for (int i = 0; i < nfft; ++i) { float x = sinf((float)M_PI * i / nfft); window[i] = (2.0f / nfft) * x * x; }
    int result = 0;
    if (wf.mag && cfg && window && frame && timedata && freqdata) {
        for (int block = 0; block < max_blocks; ++block) {
            int offset = block * wf.block_stride;
            int frame_pos = block * samples;
            for (int time_sub = 0; time_sub < time_osr; ++time_sub) {
                int shift = samples / time_osr;
                memmove(frame, frame + shift, (nfft - shift) * sizeof *frame);
                for (int pos = nfft - shift; pos < nfft; ++pos) frame[pos] = signal[frame_pos++];
                for (int pos = 0; pos < nfft; ++pos) timedata[pos] = window[pos] * frame[pos];
                kiss_fftr(cfg, timedata, freqdata);
                for (int freq_sub = 0; freq_sub < freq_osr; ++freq_sub)
                for (int bin = min_bin; bin < max_bin; ++bin) {
                    int src = bin * freq_osr + freq_sub;
                    float mag2 = freqdata[src].i * freqdata[src].i + freqdata[src].r * freqdata[src].r;
                    float db = 10.0f * log10f(1E-12f + mag2);
                    int scaled = (int)(2 * db + 240);
                    wf.mag[offset++] = (scaled < 0) ? 0 : (scaled > 255 ? 255 : scaled);
                }
            }
            wf.num_blocks++;
        }
        result = js8_decode_grid(&wf, speed == 0 ? original : modified, out, out_len);
    } else snprintf(out,out_len,"memory error");
    free(freqdata); free(timedata); free(frame); free(window); free(work); free(wf.mag); free(signal);
    return result;
}

int qso2go_decode_js8_wav_all(const char *path, char *out, int out_len) {
    static const int codes[] = {0, 1, 2, 4, 8};
    static const char *names[] = {"Normal", "Fast", "Turbo", "Slow", "Ultra"};
    if (!out || out_len < 16) return -1;
    out[0] = 0;
    int found = 0, written = 0;
    for (int i = 0; i < 5; ++i) {
        char one[8192];
        int n = qso2go_decode_js8_wav_speed(path, codes[i], one, sizeof one);
        if (n <= 0 || !strcmp(one, "no decode") || !strncmp(one, "wav error", 9)) continue;
        for (char *line = one; line && *line; ) {
            char *next = strchr(line, '\n');
            if (next) *next = 0;
            int added = snprintf(out + written, out_len - written, "%s%s\t%s", written ? "\n" : "", names[i], line);
            if (added < 0 || added >= out_len - written) return found;
            written += added;
            found++;
            line = next ? next + 1 : NULL;
        }
    }
    if (!found) snprintf(out, out_len, "no decode");
    return found;
}
