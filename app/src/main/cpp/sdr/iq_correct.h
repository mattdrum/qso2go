// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once
#include <stddef.h>
#include <stdint.h>

typedef struct {
    int dc, balance;
    double alpha, di, dq;
    unsigned count, window;
    double ii, iq, qq;
    float leak, scale;
} iq_correct;

void iq_correct_init(iq_correct *c, uint32_t rate, int dc, int balance);
// Interleaved complex samples. Input and output may be the same buffer.
void iq_correct_process(iq_correct *c, const float *in, float *out, size_t n);
