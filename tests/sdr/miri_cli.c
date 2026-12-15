// SPDX-License-Identifier: GPL-3.0-or-later
#include <assert.h>
#include <mirisdr.h>

// Only replace USB open. Exercise the real planner, tune, readback, bulk
// parser and float conversion on libmirisdr's built-in null receiver.
static int open_board(mirisdr_dev_t **out, int model)
{
    if (mirisdr_open_null(out, "252_S16")) return -1;
    return mirisdr_set_hw_flavour(*out, model);
}
#define mirisdr_open_fd open_board
#include "mirisdr_source.c"

static void check_samples(unsigned char *buf, uint32_t bytes, void *ctx)
{
    const float *x = (const float *)buf;
    for (size_t j = 0; j < bytes / sizeof(float); j += 2) {
        assert(x[j] == -1 && x[j+1] == 8191.0f/8192);
        ++*(int *)ctx;
    }
}

int main(void)
{
    int reopen;
    char error[256];
    iq_source *s = mirisdr_source_open_fd(MIRISDR_HW_DEFAULT, &reopen, error, sizeof error);
    assert(s);
    miri_source *m = s->impl;
    mirisdr_stream_result_t stream;
    assert(!mirisdr_get_stream(m->dev, NULL, &stream));
    assert(stream.rate == 3072000 && stream.decimation == 1);
    assert(stream.baseband == MIRISDR_BASEBAND_ZERO_IF && !strcmp(stream.format, "252_S16"));
    assert(!mirisdr_get_notch(m->dev));
    assert(s->ops->set_option(s, "notch_fm", 1) < 0); // no expander
    assert(!configure(s, -1, 0, 0, 0, 0) && m->gain == 30);
    assert(gain_step(0) == 0 && gain_step(100) == 1 && gain_step(250) == 0);
    assert(gain_step(500) == -7 && gain_step(1000) == -13);
    assert(!configure(s, 456, 0, 0, 0, 0));
    const int hz[] = {7000000, 132000000, 500000000};
    const mirisdr_band_t band[] = {MIRISDR_BAND_AM2, MIRISDR_BAND_3, MIRISDR_BAND_45};
    for (int j = 0; j < 3; ++j) {
        assert(!set_center(s, hz[j]));
        mirisdr_tune_result_t t;
        assert(!mirisdr_get_tune(m->dev, 0, NULL, &t));
        assert(t.bandwidth == 1536000 && t.band == band[j] && t.gain.total == 46);
        assert(m->ceiling == (j == 2 ? 85 : 102));
    }
    unsigned char bulk[4096] = {0};
    for (int k = 0; k < 4; ++k) {
        unsigned char *packet = bulk + 1024*k;
        unsigned addr = 252*k;
        packet[0] = addr;
        packet[1] = addr >> 8;
        memcpy(packet + 8, "BVDB", 4);
        for (int i = 16; i < 1024; i += 4)
            memcpy(packet + i, "\x00\x20\xff\x1f", 4);
    }
    int count = 0;
    assert(!mirisdr_feed_bulk(m->dev, check_samples, &count, 0, bulk, sizeof bulk));
    assert(count >= 3 * 252);
    s->ops->close(s);

    const int models[] = {MIRISDR_HW_RSP1A, MIRISDR_HW_RSP1B, MIRISDR_HW_RSPDXR2,
                          MIRISDR_HW_RSPDUO, MIRISDR_HW_RSP2};
    for (size_t i = 0; i < sizeof models / sizeof models[0]; ++i) {
        s = mirisdr_source_open_fd(models[i], &reopen, error, sizeof error);
        assert(s);
        m = s->impl;
        assert(!mirisdr_get_notch(m->dev));
        assert(iq_supports(s, "biasTee") == (models[i] != MIRISDR_HW_RSPDUO));
        assert(iq_supports(s, "antenna") == (i >= 2));
        assert(iq_supports(s, "hiZ") == (i >= 3));
        assert(iq_supports(s, "notchDab") == (models[i] != MIRISDR_HW_RSP2));
        assert(set_option(s, "digitalAgc", 1) < 0);
        assert(set_option(s, "sampleRate", 2304000) < 0);
        const int modes[] = {450000, 1620000, 2048000, 0};
        const int widths[][7] = {
            {200000, 300000, 600000}, {600000, 1536000}, {600000, 1536000},
            {1536000, 5000000, 6000000, 7000000, 8000000, 14000000}
        };
        for (int rate = 1536000; rate <= 3072000; rate *= 2) {
            assert(!set_option(s, "sampleRate", rate));
            for (int j = 0; j < 4; j++) {
                assert(!set_option(s, "ifMode", modes[j]));
                for (int k = 0; widths[j][k]; ++k) {
                    assert(!set_option(s, "ifBandwidth", widths[j][k]));
                    assert(!set_center(s, 7074000));
                    assert(!mirisdr_get_stream(m->dev, NULL, &stream));
                    assert(stream.rate == (uint32_t)rate);
                    assert(mirisdr_get_bandwidth(m->dev) == (uint32_t)widths[j][k]);
                }
            }
        }
        if (iq_supports(s, "hiZ")) {
            assert(!set_option(s, "hiZ", 1));
            assert(mirisdr_get_antenna(m->dev) == m->hiz);
            assert(!set_option(s, "hiZ", 0));
        }
        assert(!set_option(s, "tunerGain", 300));
        assert(!set_option(s, "ifGain", 12));
        assert(!set_option(s, "lnaState", 1));
        assert(!set_option(s, "tunerGain", -1));
        assert(set_option(s, "ifGain", 12) < 0);
        assert(!s->ops->set_option(s, "notch_fm", 1));
        assert(!set_center(s, 132000000));
        mirisdr_tune_result_t t;
        assert(!mirisdr_get_tune(m->dev, 0, NULL, &t));
        assert(t.band == MIRISDR_BAND_3);
        assert(t.frontend.notch == (MIRISDR_NOTCH_FM | MIRISDR_NOTCH_MW));
        int dab = models[i] != MIRISDR_HW_RSP2;
        assert((s->ops->set_option(s, "notch_dab", 1) == 0) == dab);
        assert(!s->ops->set_option(s, "notch_mw", 0));
        assert(!set_center(s, 7000000));
        assert(!mirisdr_get_tune(m->dev, 0, NULL, &t));
        assert(t.band == MIRISDR_BAND_AM2);
        assert(t.frontend.notch == (dab ? MIRISDR_NOTCH_DAB : 0));
        s->ops->close(s);
    }
}
