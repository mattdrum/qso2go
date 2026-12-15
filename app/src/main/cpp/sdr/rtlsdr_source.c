/* SPDX-License-Identifier: GPL-3.0-or-later */
#include "iq_source.h"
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
    char name[550];
    int gains[MAX_GAINS], count;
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
    return s->name;
}

static uint32_t sample_rate(iq_source *source)
{
    (void)source;
    return RATE;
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
    // Switching out of direct sampling reinitializes the tuner, so set gain last.
    int rc = rtlsdr_set_direct_sampling(s->dev, direct);
    if (rc < 0) return rc;
    rc = rtlsdr_set_freq_correction(s->dev, ppm);
    if (rc < 0 && rc != -2) return rc;
    rc = rtlsdr_set_bias_tee(s->dev, bias);
    if (rc < 0) return rc;
    rc = rtlsdr_set_tuner_gain_mode(s->dev, gain >= 0);
    if (rc < 0 || gain < 0) return rc;
    if (!s->count) return -1;
    int nearest = s->gains[0];
    for (int i = 1; i < s->count; ++i) {
        if (llabs((long long)gain - s->gains[i]) < llabs((long long)gain - nearest))
            nearest = s->gains[i];
    }
    return rtlsdr_set_tuner_gain(s->dev, nearest);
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
    .configure = configure, .set_center = set_center, .start = start,
    .stop = stop, .close = close_source
};

iq_source *rtlsdr_source_open_fd(int fd, char *err, size_t errlen)
{
    rtl_source *s = calloc(1, sizeof *s);
    if (!s) {
        snprintf(err, errlen, "Cannot allocate RTL-SDR buffer");
        return NULL;
    }
    atomic_init(&s->stopping, 0);
    atomic_init(&s->finished, 0);
    s->source = (iq_source){ &ops, s };
    int rc = rtlsdr_open_fd(&s->dev, fd);
    if (rc || !s->dev) {
        snprintf(err, errlen, "RTL-SDR open failed (%d)", rc);
        free(s);
        return NULL;
    }
    rc = rtlsdr_set_sample_rate(s->dev, RATE);
    if (rc >= 0)
        rc = rtlsdr_set_agc_mode(s->dev, 0);
    if (rc < 0) {
        snprintf(err, errlen, "RTL-SDR setup failed (%d)", rc);
        close_source(&s->source);
        return NULL;
    }
    int n = rtlsdr_get_tuner_gains(s->dev, NULL);
    if (n > 0 && n <= MAX_GAINS && rtlsdr_get_tuner_gains(s->dev, s->gains) == n)
        s->count = n;

    static const char *const tuners[] = {
        "unknown", "E4000", "FC0012", "FC0013", "FC2580", "R820T", "R828D"
    };
    unsigned type = rtlsdr_get_tuner_type(s->dev);
    if (type >= sizeof tuners / sizeof tuners[0]) type = 0;
    char vendor[256] = "", product[256] = "";
    rtlsdr_get_usb_strings(s->dev, vendor, product, NULL);
    snprintf(s->name, sizeof s->name, "RTL-SDR (%s)%s%s%s%s", tuners[type],
             *vendor ? " " : "", vendor, *product ? " " : "", product);
    return &s->source;
}
