/* SPDX-License-Identifier: GPL-3.0-or-later */
#include "iq_source.h"
#include <mirisdr.h>
#include <math.h>
#include <pthread.h>
#include <stdatomic.h>
#include <stdio.h>
#include <stdlib.h>
#include <time.h>

enum { RATE = 1536000, MAX_GAINS = 160 };

typedef struct {
    iq_source source;
    mirisdr_dev_t *dev;
    const char *ports[3];
    int port_id[3], port_count, gain_count, gains[MAX_GAINS];
    uint32_t rate;
    pthread_t reader, agc;
    pthread_mutex_t control;
    int joinable, gain, ppm;
    atomic_int stopping, finished, automatic, peak;
    iq_sink_fn sink;
    iq_stopped_fn stopped;
    void *user;
} miri_source;

static const char *device_name(iq_source *source)
{
    miri_source *s = source->impl;
    const char *name = mirisdr_get_board_name(s->dev);
    return name ? name : "SDRplay";
}

static uint32_t sample_rate(iq_source *source)
{
    miri_source *s = source->impl;
    return s->rate;
}

static const char *antenna(iq_source *source, int index)
{
    miri_source *s = source->impl;
    return index >= 0 && index < s->port_count ? s->ports[index] : NULL;
}

static int gains(iq_source *source, int *out, int max)
{
    miri_source *s = source->impl;
    if (!out) return s->gain_count;
    int n = max < s->gain_count ? max : s->gain_count;
    for (int i = 0; i < n; ++i) out[i] = 10 * s->gains[i];
    return n;
}

static int configure(iq_source *source, int gain, int ppm, int bias, int direct, int port)
{
    miri_source *s = source->impl;
    (void)direct; // RTL V3 Q branch only
    source->last_error[0] = source->warnings[0] = 0;
    if (port < 0 || port > s->port_count)
        return iq_step(source, "antenna port", -1, IQ_ERROR);
    pthread_mutex_lock(&s->control);
    int rc = mirisdr_set_antenna(s->dev, port ? s->port_id[port - 1] : MIRISDR_ANTENNA_A);
    iq_step(source, "antenna", rc, rc < 0 ? IQ_ERROR : IQ_INFO);
    if (!rc) {
        rc = mirisdr_set_bias(s->dev, bias);
        iq_step(source, "bias-T", rc, rc < 0 ? IQ_WARN : IQ_INFO);
        if (rc < 0) rc = 0;
    }
    int automatic = 0;
    if (!rc && gain < 0) {
        int mode = mirisdr_set_tuner_gain_mode(s->dev, 0);
        automatic = mode < 0;
        iq_step(source, "gain mode (hardware auto)", mode, automatic ? IQ_WARN : IQ_INFO);
    }
    if (!rc && (automatic || gain >= 0)) {
        rc = mirisdr_set_tuner_gain_mode(s->dev, 1);
        iq_step(source, "gain mode (manual)", rc, rc < 0 ? IQ_ERROR : IQ_INFO);
        int db = automatic ? 50 : (int)(((long long)gain + 5) / 10);
        if (db >= s->gain_count) db = s->gain_count - 1;
        if (!rc) {
            rc = mirisdr_set_tuner_gain(s->dev, db);
            iq_step(source, "set gain", rc, rc < 0 ? IQ_ERROR : IQ_INFO);
        }
        if (!rc) s->gain = db;
    }
    if (!rc) {
        s->ppm = ppm;
        atomic_store(&s->automatic, automatic);
    }
    pthread_mutex_unlock(&s->control);
    return rc;
}

static int set_center(iq_source *source, uint64_t hz)
{
    miri_source *s = source->impl;
    pthread_mutex_lock(&s->control);
    // The library's frequency correction setter is a stub.
    double corrected = hz * (1.0 - s->ppm * 1e-6);
    int rc = corrected >= 0 && corrected <= UINT32_MAX ?
        mirisdr_set_center_freq(s->dev, (uint32_t)llround(corrected)) : -1;
    mirisdr_stream_result_t result;
    if (!rc && (mirisdr_get_stream(s->dev, NULL, &result) ||
                result.rate != s->rate || !result.baseband)) rc = -1;
    pthread_mutex_unlock(&s->control);
    return rc;
}

static void receive(unsigned char *bytes, uint32_t len, void *ctx)
{
    miri_source *s = ctx;
    if (atomic_load(&s->stopping)) return;
    const float *iq = (const float *)bytes;
    if (atomic_load(&s->automatic)) {
        float peak = 0;
        for (size_t i = 0; i < len / sizeof(float); ++i)
            if (fabsf(iq[i]) > peak) peak = fabsf(iq[i]);
        int level = (int)ceilf(1000 * fminf(peak, 1));
        int old = atomic_load(&s->peak);
        while (old < level && !atomic_compare_exchange_weak(&s->peak, &old, level)) {}
    }
    s->sink(s->user, iq, len / (2 * sizeof(float)));
}

// This library revision refuses hardware AGC. Control calls are forbidden in
// read callbacks, so adjust total gain on a separate thread, serialized with tune.
static void *adjust_gain(void *ctx)
{
    miri_source *s = ctx;
    while (!atomic_load(&s->finished) && !atomic_load(&s->stopping)) {
        nanosleep(&(struct timespec){ .tv_nsec = 100000000 }, NULL);
        int peak = atomic_exchange(&s->peak, 0);
        if (!peak || (peak >= 100 && peak <= 700)) continue;
        pthread_mutex_lock(&s->control);
        if (atomic_load(&s->automatic) && !atomic_load(&s->stopping) && !atomic_load(&s->finished)) {
            int gain = s->gain + (peak > 700 ? -6 : 2);
            if (gain < 0) gain = 0;
            if (gain >= s->gain_count) gain = s->gain_count - 1;
            if (gain != s->gain && !mirisdr_set_tuner_gain(s->dev, gain)) s->gain = gain;
        }
        pthread_mutex_unlock(&s->control);
    }
    return NULL;
}

static void *read_stream(void *ctx)
{
    miri_source *s = ctx;
    if (!atomic_load(&s->stopping))
        mirisdr_read_async(s->dev, receive, s, 0, 262144);
    atomic_store(&s->finished, 1);
    if (!atomic_load(&s->stopping)) s->stopped(s->user, "SDRplay stream ended");
    return NULL;
}

static int start(iq_source *source, iq_sink_fn sink, iq_stopped_fn stopped, void *user)
{
    miri_source *s = source->impl;
    if (s->joinable || !sink || !stopped) return -1;
    s->sink = sink;
    s->stopped = stopped;
    s->user = user;
    atomic_store(&s->peak, 0);
    atomic_store(&s->stopping, 0);
    atomic_store(&s->finished, 0);
    int rc = pthread_create(&s->agc, NULL, adjust_gain, s);
    if (rc) return -rc;
    rc = pthread_create(&s->reader, NULL, read_stream, s);
    if (rc) {
        atomic_store(&s->stopping, 1);
        pthread_join(s->agc, NULL);
        return -rc;
    }
    s->joinable = 1;
    return 0;
}

static void stop(iq_source *source)
{
    miri_source *s = source->impl;
    if (!s->joinable) return;
    atomic_store(&s->stopping, 1);
    while (!atomic_load(&s->finished) && mirisdr_cancel_async(s->dev) < 0)
        nanosleep(&(struct timespec){ .tv_nsec = 1000000 }, NULL);
    pthread_join(s->reader, NULL);
    pthread_join(s->agc, NULL);
    s->joinable = 0;
}

static void close_source(iq_source *source)
{
    miri_source *s = source->impl;
    stop(source);
    mirisdr_close(s->dev);
    pthread_mutex_destroy(&s->control);
    free(s);
}

static const struct iq_source_ops ops = {
    .name = device_name, .sample_rate = sample_rate, .gains = gains, .antenna = antenna,
    .configure = configure, .set_center = set_center, .start = start,
    .stop = stop, .close = close_source
};

iq_source *mirisdr_source_open_fd(int fd, int *reopen, char *err, size_t errlen)
{
    *reopen = 0;
    miri_source *s = calloc(1, sizeof *s);
    if (!s || pthread_mutex_init(&s->control, NULL)) {
        free(s);
        snprintf(err, errlen, "Cannot initialize SDRplay receiver");
        return NULL;
    }
    s->source = (iq_source){ .ops = &ops, .impl = s };
    atomic_init(&s->stopping, 0);
    atomic_init(&s->finished, 0);
    atomic_init(&s->automatic, 0);
    atomic_init(&s->peak, 0);
    int rc = mirisdr_open_fd(&s->dev, fd);
    if (rc || !s->dev) {
        *reopen = rc == MIRISDR_REOPEN;
        snprintf(err, errlen, "SDRplay open failed (%d)", rc);
        pthread_mutex_destroy(&s->control);
        free(s);
        return NULL;
    }
    mirisdr_stream_config_t cfg;
    mirisdr_stream_result_t result;
    mirisdr_stream_config_default(&cfg);
    cfg.baseband = 1;
    cfg.transfer = "BULK";
    cfg.rate = RATE;
    cfg.strict = 1;
    mirisdr_frontend_caps_t caps;
    s->gain_count = mirisdr_get_tuner_gains(s->dev, NULL);
    if (mirisdr_set_stream(s->dev, &cfg, &result) || result.rate != RATE ||
        !result.baseband || mirisdr_get_frontend_caps(s->dev, 0, &caps) ||
        s->gain_count <= 0 || s->gain_count > MAX_GAINS ||
        mirisdr_get_tuner_gains(s->dev, s->gains) != s->gain_count) {
        snprintf(err, errlen, "SDRplay setup failed at %d Hz", RATE);
        close_source(&s->source);
        return NULL;
    }
    s->rate = result.rate;
    static const char *const labels[] = {"A", "B", "C"};
    for (int i = 0; i <= MIRISDR_ANTENNA_C; ++i) {
        if (!(caps.antennas & (1u << i))) continue;
        s->port_id[s->port_count] = i;
        s->ports[s->port_count++] = i == caps.antenna_hiz ? "Hi-Z" : labels[i];
    }
    return &s->source;
}
