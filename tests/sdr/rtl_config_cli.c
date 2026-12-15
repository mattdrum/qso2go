// SPDX-License-Identifier: GPL-3.0-or-later
#include "rtl_config_plan.h"

struct rtlsdr_dev {
    const char *fault;
    int direct_calls, auto_calls, manual_calls, gain;
};

static int fault(struct rtlsdr_dev *d, const char *name)
{
    return !strcmp(d->fault, name);
}

static int get_direct(struct rtlsdr_dev *d) { return fault(d, "direct"); }
static int set_direct(struct rtlsdr_dev *d, int on)
{
    ++d->direct_calls;
    return on ? 0 : -5;
}

static int correction(struct rtlsdr_dev *d, int ppm)
{
    return !ppm ? -2 : fault(d, "ppm") ? -7 : 0;
}

static int bias(struct rtlsdr_dev *d, int on)
{
    return on && fault(d, "bias") ? -8 : 0;
}

static int mode(struct rtlsdr_dev *d, int manual)
{
    if (manual) {
        ++d->manual_calls;
        return fault(d, "mode") || fault(d, "retry-mode") ? -6 : 0;
    }
    ++d->auto_calls;
    return fault(d, "mode") || fault(d, "gain") || fault(d, "auto") ? -4 : 0;
}

static int set_gain(struct rtlsdr_dev *d, int gain)
{
    d->gain = gain;
    return fault(d, "gain") || fault(d, "retry-gain") ? -9 : 0;
}

int main(int argc, char **argv)
{
    if (argc != 2) return 2;
    struct rtlsdr_dev dev = { .fault = argv[1] };
    const struct rtl_config_ops ops = { get_direct, set_direct, correction, bias, mode, set_gain };
    iq_source source = {0};
    int gains[] = {-10, 90, 140};
    int count = fault(&dev, "empty") ? 0 : fault(&dev, "list") ? -3 : 3;
    int requested = fault(&dev, "auto") ? -1 : fault(&dev, "negative") ? -10 : 110;
    int rc = rtl_configure(&source, &ops, &dev, gains, count, requested,
                           fault(&dev, "unchanged") ? 0 : 1, 1, 0);
    printf("%d|%s|%s|%d|%d|%d|%d\n", rc, source.last_error, source.warnings,
           dev.direct_calls, dev.manual_calls, dev.auto_calls, dev.gain);
    return 0;
}
