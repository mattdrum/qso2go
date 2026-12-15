// SPDX-License-Identifier: GPL-3.0-or-later
#ifndef QSO2GO_IQ_DDC_H
#define QSO2GO_IQ_DDC_H

#include <stddef.h>
#include <stdint.h>

typedef struct iq_ddc iq_ddc;

// Caller serializes all operations. Input rate must be 12000 * 2^k, k = 1..8.
iq_ddc *iq_ddc_create(uint32_t in_rate, double shift_hz);
void iq_ddc_set_shift(iq_ddc *d, double shift_hz);
void iq_ddc_set_agc(iq_ddc *d, int on);
// Consumes all input. Allow ceil(n_complex * 12000 / in_rate) to avoid dropping audio.
size_t iq_ddc_process(iq_ddc *d, const float *iq, size_t n_complex,
                      int16_t *out, size_t out_cap);
void iq_ddc_reset(iq_ddc *d);
void iq_ddc_destroy(iq_ddc *d);

#endif
