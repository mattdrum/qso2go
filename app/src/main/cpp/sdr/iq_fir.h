// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once
#include <math.h>

#define PI 3.14159265358979323846
// Early folds land near Nyquist. The last two halvings need a wider
// protected band. Both lengths are 4n-1 for the stride-two symmetric FIR.
enum { HB_EARLY = 23, HB = 43 };
typedef struct { float early[HB_EARLY], late[HB]; } halfbands;
typedef struct { float i, q; } sample;

struct stage {
    sample history[2 * HB];
    unsigned pos, odd;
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

static inline void design_halfbands(halfbands *h)
{
    design(h->early, HB_EARLY, 0.25, 11);
    design(h->late, HB, 0.25, 11);
}

static inline int halve(struct stage *st, const halfbands *h, int remaining, sample *x)
{
    int taps = remaining > 2 ? HB_EARLY : HB;
    sample *p = push(st->history, &st->pos, taps, *x);
    if ((st->odd ^= 1)) return 0;
    *x = filter(p, remaining > 2 ? h->early : h->late, taps, 2);
    return 1;
}
