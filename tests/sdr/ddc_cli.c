/* SPDX-License-Identifier: GPL-3.0-or-later */
#include "iq_ddc.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

enum { CHUNK = 65536 };
static float iq[2 * CHUNK];
static int16_t pcm[CHUNK / 2];

static void le32(FILE *f, uint32_t x)
{
    for (int i = 0; i < 4; ++i)
        fputc((x >> (8 * i)) & 255, f);
}

static void header(FILE *f, uint32_t bytes)
{
    fwrite("RIFF", 1, 4, f);
    le32(f, bytes + 36);
    fwrite("WAVEfmt ", 1, 8, f);
    le32(f, 16);
    le32(f, 1 | (1 << 16));  // PCM, mono
    le32(f, 12000);
    le32(f, 24000);
    le32(f, 2 | (16 << 16));
    fwrite("data", 1, 4, f);
    le32(f, bytes);
}

int main(int argc, char **argv)
{
    if (argc == 3 && !strcmp(argv[1], "--check-rate")) {
        iq_ddc *d = iq_ddc_create(strtoul(argv[2], NULL, 10), 0);
        if (!d)
            return 0;
        iq_ddc_destroy(d);
        return 1;
    }
    if (argc != 6) {
        fprintf(stderr, "usage: ddc_cli <in_rate> <shift_hz> <agc 0|1> <in.cf32> <out.wav>\n");
        return 2;
    }
    iq_ddc *d = iq_ddc_create(strtoul(argv[1], NULL, 10), strtod(argv[2], NULL));
    if (!d)
        return 1;
    iq_ddc_set_agc(d, atoi(argv[3]));
    FILE *in = fopen(argv[4], "rb");
    FILE *out = in ? fopen(argv[5], "wb") : NULL;
    int result = 1;
    if (!out) {
        perror("ddc_cli");
        goto done;
    }
    header(out, 0);
    uint32_t bytes = 0;
    size_t n;
    while ((n = fread(iq, sizeof(float), 2 * CHUNK, in))) {
        if (n % 2)
            goto done;
        size_t count = iq_ddc_process(d, iq, n / 2, pcm, CHUNK / 2);
        if (count * 2 > UINT32_MAX - 36 - bytes)
            goto done;
        for (size_t i = 0; i < count; ++i) {
            fputc(pcm[i] & 255, out);
            fputc((uint16_t)pcm[i] >> 8, out);
        }
        bytes += count * 2;
    }
    if (ferror(in) || fseek(out, 0, SEEK_SET))
        goto done;
    header(out, bytes);
    result = !!ferror(out);
done:
    if (in) fclose(in);
    if (out && fclose(out)) result = 1;
    iq_ddc_destroy(d);
    return result;
}
