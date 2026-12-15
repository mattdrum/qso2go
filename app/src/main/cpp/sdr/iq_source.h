// SPDX-License-Identifier: GPL-3.0-or-later
#ifndef QSO2GO_IQ_SOURCE_H
#define QSO2GO_IQ_SOURCE_H

#include <stddef.h>
#include <stdint.h>

typedef void (*iq_sink_fn)(void *user, const float *iq_interleaved, size_t n_complex);
typedef void (*iq_stopped_fn)(void *user, const char *reason);

typedef struct iq_source {
    const struct iq_source_ops *ops;
    void *impl;
} iq_source;

// Serialize control calls. Call stop/close outside callbacks, as they join the reader.
struct iq_source_ops {
    const char *(*name)(iq_source *);
    uint32_t (*sample_rate)(iq_source *);
    int (*gains)(iq_source *, int *out, int max);
    const char *(*antenna)(iq_source *, int index); // zero-based, NULL at end
    int (*configure)(iq_source *, int gain_tenths /* <0 auto */, int ppm,
                     int bias_tee, int direct_sampling, int antenna);
    int (*set_center)(iq_source *, uint64_t hz);
    int (*start)(iq_source *, iq_sink_fn, iq_stopped_fn, void *user);
    void (*stop)(iq_source *);
    void (*close)(iq_source *);
};

iq_source *rtlsdr_source_open_fd(int fd, char *err, size_t errlen);

iq_source *mirisdr_source_open_fd(int fd, int *reopen, char *err, size_t errlen);

#endif
