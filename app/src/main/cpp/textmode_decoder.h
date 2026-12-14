// SPDX-License-Identifier: GPL-3.0-or-later
#ifndef Q2G_TEXTMODE_DECODER_H
#define Q2G_TEXTMODE_DECODER_H

#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

typedef struct q2g_textdec q2g_textdec;
enum { Q2G_MODE_CW = 0, Q2G_MODE_BPSK31 = 1, Q2G_MODE_QPSK31 = 2, Q2G_MODE_BPSK63 = 3 };

// One calling thread per decoder. Input is signed 16-bit mono PCM at 8000–48000 Hz.
// A nonpositive carrier starts acquisition across the passband.
q2g_textdec* q2g_textdec_create(int mode, int sample_rate, double carrier_hz);
void q2g_textdec_destroy(q2g_textdec* decoder);
void q2g_textdec_set_carrier(q2g_textdec* decoder, double hz);
// AFC defaults on, with a passband of 300–2700 Hz.
void q2g_textdec_set_afc(q2g_textdec* decoder, int on);
void q2g_textdec_set_passband(q2g_textdec* decoder, double lo_hz, double hi_hz);
// Squelch defaults off. The CW speed range defaults to 5–40 WPM.
void q2g_textdec_set_squelch(q2g_textdec* decoder, int on);
void q2g_textdec_set_cw_wpm_range(q2g_textdec* decoder, double lo, double hi);
// Returns UTF-8 bytes written, excluding the NUL terminator. Unread bytes
// stay queued. Pass n=0 to drain the queue without adding audio.
int q2g_textdec_process(q2g_textdec* decoder, const int16_t* pcm, int n, char* out, int out_len);
double q2g_textdec_carrier(const q2g_textdec* decoder);
double q2g_textdec_wpm(const q2g_textdec* decoder);
// CW envelope peak/noise ratio or PSK differential phase coherence odds in dB.
double q2g_textdec_snr_db(const q2g_textdec* decoder);
int q2g_textdec_dcd(const q2g_textdec* decoder);
// Returns a peak in Hz, or -1 when none is detected.
double q2g_peak_pick(const int16_t* pcm, int n, int sample_rate, double lo_hz, double hi_hz);
// Reads 16-bit mono PCM or the left stereo channel. A nonpositive carrier
// selects a peak from the first ten seconds. Errors return -1 with a message.
int q2g_decode_text_wav(const char* path, int mode, double carrier_hz, char* out, int out_len);

#ifdef __cplusplus
}
#endif
#endif
