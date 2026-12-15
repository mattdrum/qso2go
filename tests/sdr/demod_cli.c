/* SPDX-License-Identifier: GPL-3.0-or-later */
#include "iq_demod.h"
#include <stdio.h>
#include <stdlib.h>

int main(int argc, char **argv)
{
    if (argc != 6) return 1;
    iq_demod *d = iq_demod_create(atoi(argv[1]));
    if (iq_demod_set(d, atoi(argv[2]), atoi(argv[3]), atoi(argv[4]), atof(argv[5]))) {
        iq_demod_destroy(d);
        return 2;
    }
    float iq[2 * 8191];
    int16_t pcm[2 * 8191];
    size_t n;
    while ((n = fread(iq, 2 * sizeof(float), 8191, stdin))) {
        size_t m = iq_demod_process(d, iq, n, pcm, 2 * 8191);
        if (fwrite(pcm, sizeof *pcm, m, stdout) != m) return 3;
    }
    iq_demod_destroy(d);
    return ferror(stdin);
}
