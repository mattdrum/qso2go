/* SPDX-License-Identifier: GPL-3.0-or-later */
#include "iq_demod.h"
#include "iq_fir.h"
#include <stdlib.h>
#include <string.h>

enum { AUDIO = 48000, WFM_RATE = 8 * AUDIO, MAX_TAPS = 4095, AF = 191, FADE = 240 };
static const struct { int def, min, max; } bands[] = {
    {2700, 500, 4000}, {2700, 500, 4000}, {8000, 2000, 12000},
    {12500, 5000, 25000}, {180000, 50000, 220000}, {500, 50, 2000}
};

int iq_demod_default_bandwidth(int mode)
{
    return mode >= 0 && mode <= IQ_DEMOD_CW ? bands[mode].def : 0;
}

typedef struct { double c, s, dc, ds; unsigned ticks; } oscillator;

static void frequency(oscillator *o, double hz, int rate)
{
    double angle = 2 * PI * remainder(hz, rate) / rate;
    o->dc = cos(angle);
    o->ds = sin(angle);
}

static inline sample mix(oscillator *o, sample x)
{
    double c = o->c, s = o->s;
    o->c = c * o->dc - s * o->ds;
    o->s = s * o->dc + c * o->ds;
    if (++o->ticks == 4096) {
        double mag = hypot(o->c, o->s);
        o->c /= mag;
        o->s /= mag;
        o->ticks = 0;
    }
    return (sample){ x.i * c - x.q * s, x.i * s + x.q * c };
}

struct iq_demod {
    int rate, mode, bw, taps, stages, interpolation;
    oscillator carrier, select, restore;
    halfbands half;
    float channel[MAX_TAPS], audio[AF];
    double last, before;
    int fade;
    struct {
        struct stage stage[6];
        sample history[2 * MAX_TAPS], af[2 * AF], previous;
        unsigned pos, af_pos, phase;
        double power, dc, emphasis;
    } state;
};

int iq_demod_set(iq_demod *d, int mode, int bw, int pitch, double tune)
{
    if (!d || !iq_demod_default_bandwidth(mode) || !isfinite(tune)) return -1;
    if (bw <= 0) bw = bands[mode].def;
    if (bw < bands[mode].min) bw = bands[mode].min;
    if (bw > bands[mode].max) bw = bands[mode].max;
    frequency(&d->carrier, -tune, d->rate);
    if (mode == IQ_DEMOD_CW)
        frequency(&d->restore, pitch > 0 ? pitch : 600, AUDIO);
    if (d->mode == mode && d->bw == bw) return 0;

    d->mode = mode;
    d->bw = bw;
    d->before = d->last;
    d->fade = FADE;
    memset(&d->state, 0, sizeof d->state);
    d->state.power = 0.01;
    // 192 kHz cannot hold the widest 220 kHz channel, let alone the
    // transition band needed to prevent folding before discrimination.
    int rate = mode == IQ_DEMOD_WFM ? WFM_RATE : AUDIO;
    d->stages = 0;
    for (int r = d->rate; r > rate; r /= 2) ++d->stages;
    d->interpolation = d->rate < rate ? rate / d->rate : 1;

    // Translate the selected sideband to DC for a symmetric complex FIR,
    // then undo that translation before taking the real part.
    double cutoff = bw * 0.5;
    d->taps = 159;
    if (mode <= IQ_DEMOD_LSB) {
        double center = (mode == IQ_DEMOD_USB ? 1 : -1) * (cutoff + 75);
        frequency(&d->select, -center, rate);
        frequency(&d->restore, center, rate);
        cutoff -= 75;
        d->taps = 1023;
    } else if (mode == IQ_DEMOD_CW) {
        d->taps = (int)fmin(MAX_TAPS, fmax(767, 6 * AUDIO / bw)) | 1;
    } else if (mode == IQ_DEMOD_WFM || mode == IQ_DEMOD_NFM) {
        design(d->audio, AF, (mode == IQ_DEMOD_WFM ? 15000.0 : 3000.0) / rate, 11);
    }
    design(d->channel, d->taps, fmin(0.499, cutoff / rate), 11);
    return 0;
}

iq_demod *iq_demod_create(uint32_t rate)
{
    if (rate < 24000 || rate > 3072000 || rate % 12000) return NULL;
    unsigned ratio = rate / 12000;
    if (ratio & (ratio - 1)) return NULL;
    iq_demod *d = calloc(1, sizeof *d);
    if (!d) return NULL;
    d->rate = rate;
    d->carrier.c = d->select.c = d->restore.c = 1;
    design_halfbands(&d->half);
    iq_demod_set(d, IQ_DEMOD_USB, 0, 0, 0);
    return d;
}

void iq_demod_destroy(iq_demod *d)
{
    free(d);
}

static int demodulate(iq_demod *d, sample x, int16_t *pcm)
{
    int mode = d->mode;
    if (mode <= IQ_DEMOD_LSB) x = mix(&d->select, x);
    sample *p = push(d->state.history, &d->state.pos, d->taps, x);
    x = filter(p, d->channel, d->taps, 1);
    double a;
    if (mode == IQ_DEMOD_NFM || mode == IQ_DEMOD_WFM) {
        sample prev = d->state.previous;
        d->state.previous = x;
        a = atan2(x.q * prev.i - x.i * prev.q, x.i * prev.i + x.q * prev.q);
        if (mode == IQ_DEMOD_WFM) {
            // 75 us de-emphasis, at the discriminator rate.
            d->state.emphasis += (1 - exp(-1.0 / (WFM_RATE * 75e-6))) * (a - d->state.emphasis);
            a = d->state.emphasis;
        }
        p = push(d->state.af, &d->state.af_pos, AF, (sample){a, 0});
        if (mode == IQ_DEMOD_WFM && (++d->state.phase % (WFM_RATE / AUDIO))) return 0;
        a = filter(p, d->audio, AF, 1).i * 20000 / (2 * PI) *
            (mode == IQ_DEMOD_WFM ? WFM_RATE / 75000.0 : 48000.0 / 5000);
    } else {
        if (mode == IQ_DEMOD_AM) {
            a = hypot(x.i, x.q);
            d->state.dc += 0.005 * (a - d->state.dc);
            a -= d->state.dc;
        } else {
            a = mix(&d->restore, x).i;
        }
        double delta = a * a - d->state.power;
        d->state.power += delta / (delta > 0 ? 2400 : 48000);
        a *= 6000 / sqrt(fmax(1e-6, d->state.power));
    }
    a = fmax(-32768, fmin(32767, a));
    if (d->fade) a += (d->before - a) * d->fade-- / FADE;
    d->last = a;
    *pcm = (int16_t)lrint(a);
    return 1;
}

size_t iq_demod_process(iq_demod *d, const float *iq, size_t count, int16_t *out, size_t cap)
{
    size_t written = 0;
    for (size_t n = 0; n < count; ++n, iq += 2) {
        sample block[WFM_RATE / 24000];
        block[0] = mix(&d->carrier, (sample){iq[0], iq[1]});
        int k;
        for (k = 0; k < d->stages; ++k) {
            if (!halve(&d->state.stage[k], &d->half, d->stages - k, &block[0])) break;
        }
        if (k != d->stages) continue;
        // Low input rates use the same half-bands as 2x interpolators.
        for (int m = 1, j = 0; m < d->interpolation; m *= 2, ++j) {
            struct stage *st = &d->state.stage[j];
            for (int i = m - 1; i >= 0; --i) block[2*i] = block[i];
            for (int i = 0; i < 2*m; ++i) {
                sample x = i & 1 ? (sample){0, 0} : block[i];
                sample *p = push(st->history, &st->pos, HB, x);
                x = filter(p, d->half.late, HB, 2);
                block[i] = (sample){2*x.i, 2*x.q};
            }
        }
        for (int i = 0; i < d->interpolation; ++i) {
            int16_t y;
            if (demodulate(d, block[i], &y) && written < cap) out[written++] = y;
        }
    }
    return written;
}
