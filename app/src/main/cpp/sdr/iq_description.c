// SPDX-License-Identifier: GPL-3.0-or-later
#include "iq_source.h"
#include <stdarg.h>

typedef struct { char *p; size_t left; } writer;

static void append(writer *w, const char *fmt, ...)
{
    if (!w->left) return;
    va_list ap;
    va_start(ap, fmt);
    int n = vsnprintf(w->p, w->left, fmt, ap);
    va_end(ap);
    if (n < 0 || (size_t)n >= w->left) {
        w->left = 0;
        return;
    }
    w->p += n;
    w->left -= n;
}

static void quoted(writer *w, const char *str)
{
    append(w, "\"");
    for (const unsigned char *p = (const unsigned char *)str; *p; ++p) {
        if (*p < 32 || *p == '"' || *p == '\\') append(w, "\\u%04x", *p);
        else append(w, "%c", *p);
    }
    append(w, "\"");
}

int iq_describe(iq_source *s, char *json, size_t size)
{
    writer w = {json, size};
    append(&w, "{\"kind\":");
    quoted(&w, s->kind);
    append(&w, ",\"model\":");
    quoted(&w, s->model);
    append(&w, ",\"tuner\":");
    quoted(&w, s->tuner);
    append(&w, ",\"manufacturer\":");
    quoted(&w, s->manufacturer);
    append(&w, ",\"product\":");
    quoted(&w, s->product);
    append(&w, ",\"serial\":");
    quoted(&w, s->serial);
    append(&w, ",\"sampleRates\":[1536000,3072000],\"gains\":[");
    int gains[160];
    int n = s->ops->gains(s, gains, 160);
    for (int i = 0; i < n; ++i) append(&w, "%s%d", i ? "," : "", gains[i]);
    append(&w, "],\"antennas\":[");
    if (s->ops->antenna) {
        const char *port;
        for (int i = 0; (port = s->ops->antenna(s, i)); ++i) {
            if (i) append(&w, ",");
            quoted(&w, port);
        }
    }
    append(&w, "],\"capabilities\":[");
    for (int i = 0; s->capabilities[i]; ++i) {
        if (i) append(&w, ",");
        quoted(&w, s->capabilities[i]);
    }
    append(&w, "]}");
    return w.left ? 0 : -1;
}

void iq_describe_rtl(iq_source *d, const char *tuner, int gain_count)
{
    d->kind = "rtl";
    d->tuner = tuner;
    int blog = strstr(d->manufacturer, "RTLSDRBlog") || strstr(d->product, "Blog");
    int v4 = blog && strstr(d->product, "V4");
    const char *model = v4 ? (strstr(d->product, "V4L") ? "RTL-SDR Blog V4 Lite" : "RTL-SDR Blog V4") :
                        blog && strstr(d->product, "V3") ? "RTL-SDR Blog V3" : "RTL2832U";
    snprintf(d->model, sizeof d->model, "%s · %s", model, d->tuner);
    int i = 0;
    if (gain_count > 1) d->capabilities[i++] = "tunerGain";
    d->capabilities[i++] = "digitalAgc";
    d->capabilities[i++] = "ppm";
    if (!strcmp(tuner, "R820T") || !strcmp(tuner, "R828D"))
        d->capabilities[i++] = "biasTee";
    if (!v4 && !strcmp(tuner, "R820T")) d->capabilities[i++] = "directSampling";
    if (!strcmp(tuner, "E4000")) d->capabilities[i++] = "offsetTuning";
    d->capabilities[i++] = "upconverter";
    d->capabilities[i++] = "sampleRate";
    d->capabilities[i++] = "dcRemoval";
    d->capabilities[i++] = "iqBalance";
    d->capabilities[i] = NULL;
}
