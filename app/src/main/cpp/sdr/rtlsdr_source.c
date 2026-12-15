/* SPDX-License-Identifier: GPL-3.0-or-later */
#include "rtl_config_plan.h"
#include <rtl-sdr.h>
#include <pthread.h>
#include <stdatomic.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

enum { RATE = 1536000, BUFFER = 262144, MAX_GAINS = 64 };

typedef struct {
    iq_source source;
    rtlsdr_dev_t *dev;
    uint32_t rate;
    int gains[MAX_GAINS], count, gain_error;
    pthread_t reader;
    int joinable;
    atomic_int stopping, finished;
    iq_sink_fn sink;
    iq_stopped_fn stopped;
    void *user;
    float iq[BUFFER];
} rtl_source;

static const char *device_name(iq_source *source)
{
    rtl_source *s = source->impl;
    return s->source.model;
}

static uint32_t sample_rate(iq_source *source)
{
    return ((rtl_source *)source->impl)->rate;
}

static int gains(iq_source *source, int *out, int max)
{
    rtl_source *s = source->impl;
    if (!out)
        return s->count;
    if (max <= 0)
        return 0;
    int n = s->count < max ? s->count : max;
    memcpy(out, s->gains, n * sizeof(int));
    return n;
}

static int configure(iq_source *source, int gain, int ppm, int bias, int direct, int antenna)
{
    rtl_source *s = source->impl;
    (void)antenna;
    static const struct rtl_config_ops config = {
        .get_direct = rtlsdr_get_direct_sampling, .set_direct = rtlsdr_set_direct_sampling,
        .correction = rtlsdr_set_freq_correction, .bias = rtlsdr_set_bias_tee,
        .gain_mode = rtlsdr_set_tuner_gain_mode, .set_gain = rtlsdr_set_tuner_gain
    };
    return rtl_configure(source, &config, s->dev, s->gains, s->count ? s->count : s->gain_error,
                         gain, ppm, bias, direct);
}

static int set_option(iq_source *source, const char *key, int value)
{
    rtl_source *s = source->impl;
    if (!key || !iq_supports(source, key)) return -1;
    if (!strcmp(key, "sampleRate")) {
        if (s->joinable || (value != RATE && value != 2 * RATE)) return -1;
        int rc = rtlsdr_set_sample_rate(s->dev, value);
        if (!rc) s->rate = value;
        return rc;
    }
    if (!strcmp(key, "tunerGain")) {
        int rc = rtlsdr_set_tuner_gain_mode(s->dev, value != -1);
        return rc || value == -1 ? rc : rtlsdr_set_tuner_gain(s->dev, value);
    }
    if (!strcmp(key, "ppm")) {
        int rc = rtlsdr_set_freq_correction(s->dev, value);
        return rc == -2 ? 0 : rc;
    }
    if (!strcmp(key, "directSampling") && value >= 0 && value <= 2)
        return rtlsdr_set_direct_sampling(s->dev, value);
    if (value != 0 && value != 1) return -1;
    if (!strcmp(key, "biasTee")) return rtlsdr_set_bias_tee(s->dev, value);
    if (!strcmp(key, "digitalAgc")) return rtlsdr_set_agc_mode(s->dev, value);
    if (!strcmp(key, "offsetTuning")) return rtlsdr_set_offset_tuning(s->dev, value);
    return -1;
}

static int set_center(iq_source *source, uint64_t hz)
{
    rtl_source *s = source->impl;
    return rtlsdr_set_center_freq(s->dev, hz > UINT32_MAX ? UINT32_MAX : (uint32_t)hz);
}

static void receive(unsigned char *bytes, uint32_t len, void *ctx)
{
    rtl_source *s = ctx;
    if (atomic_load(&s->stopping) || len > BUFFER)
        return;
    for (uint32_t i = 0; i < len; ++i)
        s->iq[i] = (bytes[i] - 127.5f) / 127.5f;
    s->sink(s->user, s->iq, len / 2);
}

static void *read_stream(void *ctx)
{
    rtl_source *s = ctx;
    if (!atomic_load(&s->stopping))
        rtlsdr_read_async(s->dev, receive, s, 0, BUFFER);
    atomic_store(&s->finished, 1);
    if (!atomic_load(&s->stopping))
        s->stopped(s->user, "USB SDR stream ended");
    return NULL;
}

static int start(iq_source *source, iq_sink_fn sink, iq_stopped_fn stopped, void *user)
{
    rtl_source *s = source->impl;
    if (s->joinable || !sink || !stopped)
        return -1;
    int rc = rtlsdr_reset_buffer(s->dev);
    if (rc < 0) return rc;
    s->sink = sink;
    s->stopped = stopped;
    s->user = user;
    atomic_store(&s->stopping, 0);
    atomic_store(&s->finished, 0);
    rc = pthread_create(&s->reader, NULL, read_stream, s);
    if (rc) return -rc;
    s->joinable = 1;
    return 0;
}

static void stop(iq_source *source)
{
    rtl_source *s = source->impl;
    if (!s->joinable)
        return;
    atomic_store(&s->stopping, 1);
    // A stop immediately after pthread_create may precede read_async's RUNNING state.
    while (!atomic_load(&s->finished) && rtlsdr_cancel_async(s->dev) == -2)
        nanosleep(&(struct timespec){ .tv_nsec = 1000000 }, NULL);
    pthread_join(s->reader, NULL);
    s->joinable = 0;
}

static void close_source(iq_source *source)
{
    rtl_source *s = source->impl;
    stop(source);
    rtlsdr_close(s->dev);
    free(s);
}

static const struct iq_source_ops ops = {
    .name = device_name, .sample_rate = sample_rate, .gains = gains,
    .configure = configure, .set_option = set_option, .set_center = set_center, .start = start,
    .stop = stop, .close = close_source
};

iq_source *rtlsdr_source_open_fd(int fd, iq_log_fn log_step, char *err, size_t errlen)
{
    rtl_source *s = calloc(1, sizeof *s);
    if (!s) {
        snprintf(err, errlen, "Cannot allocate RTL-SDR buffer");
        return NULL;
    }
    atomic_init(&s->stopping, 0);
    atomic_init(&s->finished, 0);
    s->source = (iq_source){ .ops = &ops, .impl = s, .log_step = log_step };
    int rc = rtlsdr_open_fd(&s->dev, fd);
    if (rc || !s->dev) {
        snprintf(err, errlen, "RTL-SDR open failed (%d)", rc);
        free(s);
        return NULL;
    }
    const char *step = "sample rate";
    rc = rtlsdr_set_sample_rate(s->dev, RATE);
    if (rc >= 0) {
        iq_step(&s->source, step, rc, IQ_INFO);
        step = "AGC mode";
        rc = rtlsdr_set_agc_mode(s->dev, 0);
    }
    if (rc < 0) {
        snprintf(err, errlen, "RTL-SDR %s rc=%d", step, rc);
        close_source(&s->source);
        return NULL;
    }
    iq_step(&s->source, step, rc, IQ_INFO);
    int n = rtlsdr_get_tuner_gains(s->dev, NULL);
    iq_step(&s->source, "tuner gain count", n, n <= 0 ? IQ_WARN : IQ_INFO);
    int loaded = n > 0 && n <= MAX_GAINS ? rtlsdr_get_tuner_gains(s->dev, s->gains) : n;
    if (n > 0 && n <= MAX_GAINS && loaded == n)
        s->count = n;
    else
        s->gain_error = loaded <= 0 ? loaded : -1;

    static const char *const tuners[] = {
        "unknown", "E4000", "FC0012", "FC0013", "FC2580", "R820T", "R828D"
    };
    unsigned type = rtlsdr_get_tuner_type(s->dev);
    if (type >= sizeof tuners / sizeof tuners[0]) type = 0;
    s->rate = RATE;
    iq_source *d = &s->source;
    rtlsdr_get_usb_strings(s->dev, d->manufacturer, d->product, d->serial);
    iq_describe_rtl(d, tuners[type], s->count);
    return d;
}
