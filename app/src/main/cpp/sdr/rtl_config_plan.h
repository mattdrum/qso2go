// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once
#include "iq_source.h"

struct rtlsdr_dev;
struct rtl_config_ops {
    int (*get_direct)(struct rtlsdr_dev *);
    int (*set_direct)(struct rtlsdr_dev *, int);
    int (*correction)(struct rtlsdr_dev *, int);
    int (*bias)(struct rtlsdr_dev *, int);
    int (*gain_mode)(struct rtlsdr_dev *, int);
    int (*set_gain)(struct rtlsdr_dev *, int);
};

// count is zero or negative if the gain list could not be read.
int rtl_configure(iq_source *source, const struct rtl_config_ops *ops,
                  struct rtlsdr_dev *dev, const int *gains, int count,
                  int gain, int ppm, int bias, int direct);
