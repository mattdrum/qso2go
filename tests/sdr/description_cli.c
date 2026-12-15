// SPDX-License-Identifier: GPL-3.0-or-later
#include "iq_source.h"
#include <assert.h>

static int gains(iq_source *s, int *out, int max)
{
    (void)s;
    assert(max >= 2);
    out[0] = -99;
    out[1] = 71;
    return 2;
}

int main(void)
{
    const struct iq_source_ops ops = { .gains = gains };
    iq_source s = { .ops = &ops, .kind = "rtl", .model = "RTL2832U · FC0012",
        .manufacturer = "A\"B", .product = "USB\nSDR", .serial = "\\001", .tuner = "FC0012",
        .capabilities = {"tunerGain", "ppm"} };
    char json[8192];
    assert(iq_describe(&s, json, 8) < 0);
    assert(!iq_describe(&s, json, sizeof json));
    puts(json);
    strcpy(s.manufacturer, "RTLSDRBlog");
    strcpy(s.product, "Blog V3");
    iq_describe_rtl(&s, "R820T", 29);
    assert(!strcmp(s.model, "RTL-SDR Blog V3 · R820T"));
    assert(iq_supports(&s, "directSampling") && !iq_supports(&s, "offsetTuning"));
    strcpy(s.product, "Blog V4");
    iq_describe_rtl(&s, "R828D", 29);
    assert(!strcmp(s.model, "RTL-SDR Blog V4 · R828D"));
    assert(iq_supports(&s, "biasTee") && !iq_supports(&s, "directSampling"));
    s.manufacturer[0] = s.product[0] = 0;
    iq_describe_rtl(&s, "E4000", 14);
    assert(iq_supports(&s, "offsetTuning") && !iq_supports(&s, "directSampling"));
    iq_describe_rtl(&s, "FC2580", 1);
    assert(!iq_supports(&s, "tunerGain") && !iq_supports(&s, "offsetTuning"));
}
