// SPDX-License-Identifier: GPL-3.0-or-later
#include "iq_source.h"
#include <jni.h>
#include <pthread.h>
#include <stdlib.h>

// Registration and open run on the test thread. Each receiver owns its file.
static char *path;
static uint32_t rate = 1536000;

JNIEXPORT void JNICALL Java_com_drummonds_qso2go_HostIqFeed_load(
        JNIEnv *env, jclass cls, jstring file, jint sample_rate)
{
    const char *name = (*env)->GetStringUTFChars(env, file, NULL);
    if (!name) return;
    free(path);
    path = strdup(name);
    (*env)->ReleaseStringUTFChars(env, file, name);
    rate = sample_rate > 0 ? sample_rate : 1536000;
}

typedef struct {
    iq_source source;
    uint32_t rate;
    FILE *file;
    pthread_t thread;
    int started;
    iq_sink_fn sink;
    iq_stopped_fn stopped;
    void *user;
    float iq[2 * 16384];
} host_source;

static const char *name(iq_source *s) { return "Host test source"; }
static uint32_t sample_rate(iq_source *s) { return ((host_source *)s)->rate; }
static int gains(iq_source *s, int *out, int max) { return 0; }
static const char *antenna(iq_source *s, int index) { return NULL; }
static int configure(iq_source *s, int gain, int ppm, int bias, int direct, int ant) { return 0; }
static int set_center(iq_source *s, uint64_t hz) { return 0; }

static void *read_iq(void *arg)
{
    host_source *h = arg;
    size_t n;
    while ((n = fread(h->iq, 2 * sizeof(float), 16384, h->file)) > 0)
        h->sink(h->user, h->iq, n);
    h->stopped(h->user, ferror(h->file) ? "read error" : "end of file");
    return NULL;
}

static int start(iq_source *s, iq_sink_fn sink, iq_stopped_fn stopped, void *user)
{
    host_source *h = (host_source *)s;
    if (h->started) return -1;
    rewind(h->file);
    h->sink = sink;
    h->stopped = stopped;
    h->user = user;
    if (pthread_create(&h->thread, NULL, read_iq, h)) return -1;
    h->started = 1;
    return 0;
}

static void stop(iq_source *s)
{
    host_source *h = (host_source *)s;
    if (h->started) pthread_join(h->thread, NULL);
    h->started = 0;
}

static void close_source(iq_source *s)
{
    host_source *h = (host_source *)s;
    stop(s);
    fclose(h->file);
    free(h);
}

static const struct iq_source_ops ops = {
    .name = name, .sample_rate = sample_rate, .gains = gains, .antenna = antenna,
    .configure = configure, .set_center = set_center, .start = start,
    .stop = stop, .close = close_source,
};

iq_source *rtlsdr_source_open_fd(int fd, iq_log_fn log_step, char *err, size_t errlen)
{
    host_source *h = calloc(1, sizeof *h);
    if (!h || !path || !(h->file = fopen(path, "rb"))) {
        snprintf(err, errlen, "Cannot open host IQ file");
        free(h);
        return NULL;
    }
    h->source.ops = &ops;
    h->source.log_step = log_step;
    h->rate = rate;
    return &h->source;
}

iq_source *mirisdr_source_open_fd(int fd, int *reopen, char *err, size_t errlen)
{
    *reopen = 0;
    return rtlsdr_source_open_fd(fd, NULL, err, errlen);
}
