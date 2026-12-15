// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once

#include <stdarg.h>
#include <stdio.h>

enum { ANDROID_LOG_DEBUG = 3, ANDROID_LOG_INFO, ANDROID_LOG_WARN, ANDROID_LOG_ERROR };

static inline int __android_log_print(int priority, const char *tag, const char *fmt, ...)
{
    if (priority < ANDROID_LOG_WARN) return 0;
    fprintf(stderr, "%s: ", tag);
    va_list args;
    va_start(args, fmt);
    int n = vfprintf(stderr, fmt, args);
    va_end(args);
    fputc('\n', stderr);
    return n;
}
