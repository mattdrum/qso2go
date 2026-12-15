// SPDX-License-Identifier: GPL-3.0-or-later
#include <math.h>
#include <stdio.h>
#include <stdlib.h>
#include "iq_correct.h"

// Observe the actual audio just before PCM rounding, including demod AGC,
// fade, FM discriminator and audio filtering. Keep the production ABI intact.
static long capture(double x)
{
    float a = x;
    fwrite(&a, sizeof a, 1, stdout);
    return 0;
}
#define lrint capture
#ifdef DDC
#include "iq_ddc.c"
#else
#include "iq_demod.c"
#endif
#undef lrint

int main(int argc, char **argv)
{
    if (argc != 4) return 1;
    int rate = atoi(argv[1]), mode = atoi(argv[2]), flags = atoi(argv[3]);
    iq_correct corr;
    iq_correct_init(&corr, rate, flags & 1, flags & 2);
#ifdef DDC
    iq_ddc *d = iq_ddc_create(rate, 200000);
    if (!d) return 2;
    iq_ddc_set_agc(d, 0);
#else
    iq_demod *d = iq_demod_create(rate);
    if (iq_demod_set(d, mode, 0, 0, 200000)) return 2;
#endif
    float iq[2 * 8191];
    int16_t pcm[8191];
    size_t n;
    while ((n = fread(iq, 2 * sizeof(float), 8191, stdin))) {
        if (flags) iq_correct_process(&corr, iq, iq, n);
        if (mode == -2) fwrite(iq, 2 * sizeof(float), n, stdout);
#ifdef DDC
        else iq_ddc_process(d, iq, n, pcm, 8191);
#else
        else iq_demod_process(d, iq, n, pcm, 8191);
#endif
    }
#ifdef DDC
    iq_ddc_destroy(d);
#else
    iq_demod_destroy(d);
#endif
    return ferror(stdin) || ferror(stdout);
}
