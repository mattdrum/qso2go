// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once
#include <stddef.h>
#include <stdint.h>

enum { IQ_DEMOD_USB, IQ_DEMOD_LSB, IQ_DEMOD_AM, IQ_DEMOD_NFM, IQ_DEMOD_WFM, IQ_DEMOD_CW };
typedef struct iq_demod iq_demod;

iq_demod *iq_demod_create(uint32_t in_rate);
int iq_demod_set(iq_demod *d, int mode, int bandwidth_hz, int cw_pitch_hz, double tune_hz);
// Interleaved float IQ in, 48 kHz mono out. Consumes all IQ even when out_cap is small.
size_t iq_demod_process(iq_demod *d, const float *iq, size_t n_complex,
                        int16_t *out, size_t out_cap);
void iq_demod_destroy(iq_demod *d);
int iq_demod_default_bandwidth(int mode);
