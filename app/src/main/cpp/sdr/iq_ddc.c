/* SPDX-License-Identifier: GPL-3.0-or-later */
#include "iq_ddc.h"
#include <math.h>
#include <stdlib.h>
#include <string.h>

#define PI 3.14159265358979323846
enum { AUDIO = 12000, HB = 23, LP = 127, MAX_STAGES = 8 };
typedef struct { float i, q; } sample;

struct stage {
    sample history[2 * HB];
    unsigned pos, odd;
};

struct iq_ddc {
    uint32_t rate;
    unsigned stages;
    double step_i, step_q, osc_i, osc_q;
    unsigned ticks, quarter;
    float half[HB], low[LP];
    struct stage stage[MAX_STAGES];
    sample history[2 * LP];
    unsigned pos;
    int agc;
    double power;
};

static double i0(double x)
{
    double sum = 1, term = 1;
    for (int n = 1; n <= 24; ++n) {
        term *= x * x / (4.0 * n * n);
        sum += term;
    }
    return sum;
}

static void design(float *h, int taps, double cutoff, double beta)
{
    int mid = taps / 2;
    double dc = 0;
    for (int j = 0; j < taps; ++j) {
        int n = j - mid;
        double x = (double)n / mid;
        double sinc = n ? sin(2 * PI * cutoff * n) / (PI * n) : 2 * cutoff;
        h[j] = (float)(sinc * i0(beta * sqrt(1 - x * x)));
        dc += h[j];
    }
    for (int j = 0; j < taps; ++j)
        h[j] /= dc;
}

void iq_ddc_set_shift(iq_ddc *d, double shift_hz)
{
    double angle = -2 * PI * (shift_hz + 3000) / d->rate;
    d->step_i = cos(angle);
    d->step_q = sin(angle);
}

void iq_ddc_set_agc(iq_ddc *d, int on)
{
    d->agc = on;
}

void iq_ddc_reset(iq_ddc *d)
{
    memset(d->stage, 0, sizeof d->stage);
    memset(d->history, 0, sizeof d->history);
    d->pos = d->quarter = d->ticks = 0;
    d->osc_i = 1;
    d->osc_q = 0;
    d->power = 0.01;
}

iq_ddc *iq_ddc_create(uint32_t in_rate, double shift_hz)
{
    unsigned k = 1;
    while (k <= MAX_STAGES && ((uint32_t)AUDIO << k) != in_rate)
        ++k;
    if (k > MAX_STAGES)
        return NULL;
    iq_ddc *d = calloc(1, sizeof *d);
    if (!d)
        return NULL;
    d->rate = in_rate;
    d->stages = k;
    d->agc = 1;
    design(d->half, HB, 0.25, 6);
    design(d->low, LP, 2850.0 / AUDIO, 8);
    iq_ddc_set_shift(d, shift_hz);
    iq_ddc_reset(d);
    return d;
}

void iq_ddc_destroy(iq_ddc *d)
{
    free(d);
}

// Mirror the ring so both halves of a symmetric FIR are contiguous.
static inline sample *push(sample *history, unsigned *pos, unsigned taps, sample x)
{
    *pos = *pos ? *pos - 1 : taps - 1;
    history[*pos] = history[*pos + taps] = x;
    return history + *pos;
}

static inline sample filter(const sample *x, const float *h, int taps, int stride)
{
    int mid = taps / 2;
    sample y = { h[mid] * x[mid].i, h[mid] * x[mid].q };
    for (int j = 0; j < mid; j += stride) {
        y.i += h[j] * (x[j].i + x[taps - 1 - j].i);
        y.q += h[j] * (x[j].q + x[taps - 1 - j].q);
    }
    return y;
}

static int16_t audio(iq_ddc *d, sample x)
{
    // Real part after modulation by exp(j*pi*n/2).
    double phases[] = { x.i, -x.q, -x.i, x.q };
    double a = phases[d->quarter++ & 3];
    double gain = 32767 * 0.25;
    if (d->agc) {
        double delta = a * a - d->power;
        d->power += delta / (AUDIO * (delta > 0 ? 0.5 : 3.0));
        gain = 3000 / sqrt(fmax(d->power, 1e-8));
        gain = fmax(1000, fmin(gain, 3e7));
    }
    return (int16_t)lrint(fmax(-32768, fmin(32767, a * gain)));
}

size_t iq_ddc_process(iq_ddc *d, const float *iq, size_t n_complex,
                      int16_t *out, size_t out_cap)
{
    size_t written = 0;
    for (size_t n = 0; n < n_complex; ++n, iq += 2) {
        double c = d->osc_i, s = d->osc_q;
        sample x = { iq[0] * c - iq[1] * s, iq[0] * s + iq[1] * c };
        d->osc_i = c * d->step_i - s * d->step_q;
        d->osc_q = s * d->step_i + c * d->step_q;
        if (++d->ticks == 4096) {
            double mag = hypot(d->osc_i, d->osc_q);
            d->osc_i /= mag;
            d->osc_q /= mag;
            d->ticks = 0;
        }

        unsigned k;
        for (k = 0; k < d->stages; ++k) {
            struct stage *st = &d->stage[k];
            sample *p = push(st->history, &st->pos, HB, x);
            st->odd ^= 1;
            if (st->odd)
                break;
            // All odd taps except the center are zero.
            x = filter(p, d->half, HB, 2);
        }
        if (k != d->stages)
            continue;
        sample *p = push(d->history, &d->pos, LP, x);
        int16_t y = audio(d, filter(p, d->low, LP, 1));
        if (written < out_cap)
            out[written++] = y;
    }
    return written;
}
