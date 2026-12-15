// SPDX-License-Identifier: GPL-3.0-or-later
#include "iq_correct.h"
#include <math.h>

void iq_correct_init(iq_correct *c, uint32_t rate, int dc, int balance)
{
    *c = (iq_correct){
        .dc = dc, .balance = balance, .scale = 1,
        .alpha = -expm1(-2 * 3.141592653589793 * 10 / rate),
        .window = rate / 25
    };
}

// For circular IQ, remove Q's projection on I, then match residual power.
// Reject silence and implausible estimates (e.g. a real-only input).
static void update(iq_correct *c)
{
    if (c->ii > 1e-12 * c->window) {
        double leak = c->iq / c->ii;
        double ratio = c->qq / c->ii - leak * leak;
        if (fabs(leak) < 0.25 && ratio > 0.5 && ratio < 2) {
            c->leak += 0.5 * (leak - c->leak);
            c->scale += 0.5 * (1 / sqrt(ratio) - c->scale);
        }
    }
    c->ii = c->iq = c->qq = 0;
    c->count = 0;
}

void iq_correct_process(iq_correct *c, const float *in, float *out, size_t n)
{
    for (; n; --n, in += 2, out += 2) {
        double i = in[0], q = in[1];
        if (c->dc) {
            c->di += c->alpha * (i - c->di);
            c->dq += c->alpha * (q - c->dq);
            i -= c->di;
            q -= c->dq;
        }
        if (c->balance) {
            c->ii += i*i;
            c->iq += i*q;
            c->qq += q*q;
            q = (q - c->leak * i) * c->scale;
            if (++c->count == c->window) update(c);
        }
        out[0] = i;
        out[1] = q;
    }
}
