// SPDX-License-Identifier: GPL-3.0-or-later
#include "rtl_config_plan.h"
#include <stdlib.h>

int rtl_configure(iq_source *s, const struct rtl_config_ops *ops,
                  struct rtlsdr_dev *dev, const int *gains, int count,
                  int gain, int ppm, int bias, int direct)
{
    s->last_error[0] = s->warnings[0] = 0;
    // Disabling direct sampling reinitializes the tuner and retunes even at 0 Hz.
    int rc = ops->get_direct(dev);
    iq_step(s, "get direct sampling", rc, rc < 0 ? IQ_WARN : IQ_INFO);
    if (direct || rc != 0) {
        rc = ops->set_direct(dev, direct);
        iq_step(s, "direct sampling", rc, rc < 0 ? IQ_WARN : IQ_INFO);
    }
    rc = ops->correction(dev, ppm);
    // librtlsdr returns -2 when the correction is unchanged.
    iq_step(s, "freq correction", rc, rc < 0 && rc != -2 ? IQ_WARN : IQ_INFO);
    rc = ops->bias(dev, bias);
    iq_step(s, "bias-T", rc, rc < 0 ? IQ_WARN : IQ_INFO);

    if (count <= 0)
        iq_step(s, count ? "gain list failed, using auto" : "empty gain list, using auto",
                count, IQ_WARN);
    if (gain == -1 || count <= 0) {
        rc = ops->gain_mode(dev, 0);
        return iq_step(s, "gain mode (auto)", rc, rc < 0 ? IQ_ERROR : IQ_INFO);
    }

    const char *step = "gain mode (manual)";
    rc = ops->gain_mode(dev, 1);
    if (rc >= 0) {
        iq_step(s, step, rc, IQ_INFO);
        int nearest = gains[0];
        for (int i = 1; i < count; ++i) {
            if (llabs((long long)gain - gains[i]) < llabs((long long)gain - nearest))
                nearest = gains[i];
        }
        step = "set gain";
        rc = ops->set_gain(dev, nearest);
        if (rc >= 0) return iq_step(s, step, rc, IQ_INFO);
    }

    int retry = ops->gain_mode(dev, 0);
    iq_step(s, step, rc, retry < 0 ? IQ_ERROR : IQ_WARN);
    iq_step(s, "gain mode (auto fallback)", retry, retry < 0 ? IQ_WARN : IQ_INFO);
    return retry < 0 ? rc : 0;
}
