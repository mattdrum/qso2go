// SPDX-License-Identifier: GPL-3.0-or-later
#ifndef QSO2GO_IQ_SOURCE_H
#define QSO2GO_IQ_SOURCE_H

#include <stddef.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>

typedef void (*iq_sink_fn)(void *user, const float *iq_interleaved, size_t n_complex);
typedef void (*iq_stopped_fn)(void *user, const char *reason);

enum iq_level { IQ_INFO, IQ_WARN, IQ_ERROR };

typedef void (*iq_log_fn)(enum iq_level, const char *, int rc);

typedef struct iq_source {
    const struct iq_source_ops *ops;
    void *impl;
    iq_log_fn log_step;
    char last_error[128], warnings[256];
    char manufacturer[256], product[256], serial[256], model[96];
    const char *kind, *tuner, *capabilities[24];
} iq_source;

// Keep setup diagnostics on the source until the next configure call.
static inline int iq_step(iq_source *s, const char *step, int rc, enum iq_level level)
{
    if (s->log_step) s->log_step(level, step, rc);
    if (level == IQ_ERROR)
        snprintf(s->last_error, sizeof s->last_error, "%s rc=%d", step, rc);
    if (level == IQ_WARN) {
        size_t n = strlen(s->warnings);
        snprintf(s->warnings + n, sizeof s->warnings - n, "%s%s rc=%d", n ? ", " : "", step, rc);
    }
    return rc;
}

void iq_describe_rtl(iq_source *s, const char *tuner, int gain_count);
int iq_describe(iq_source *s, char *json, size_t size);

static inline int iq_supports(const iq_source *s, const char *name)
{
    for (int i = 0; s->capabilities[i]; ++i)
        if (!strcmp(name, s->capabilities[i])) return 1;
    return 0;
}

// Serialize control calls. Call stop/close outside callbacks, as they join the reader.
struct iq_source_ops {
    const char *(*name)(iq_source *);
    uint32_t (*sample_rate)(iq_source *);
    int (*gains)(iq_source *, int *out, int max);
    const char *(*antenna)(iq_source *, int index); // zero-based, NULL at end
    int (*configure)(iq_source *, int gain_tenths /* -1 auto */, int ppm,
                     int bias_tee, int direct_sampling, int antenna);
    int (*set_center)(iq_source *, uint64_t hz);
    int (*set_option)(iq_source *, const char *key, int value);
    int (*start)(iq_source *, iq_sink_fn, iq_stopped_fn, void *user);
    void (*stop)(iq_source *);
    void (*close)(iq_source *);
};

iq_source *rtlsdr_source_open_fd(int fd, iq_log_fn log_step, char *err, size_t errlen);

iq_source *mirisdr_source_open_fd(int fd, int *reopen, char *err, size_t errlen);

#endif
