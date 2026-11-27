/*
 * hakuX native core — logging to stderr and the Android log.
 */
#include "native/core/nc.h"

#include <stdio.h>
#include <unistd.h>

#ifdef __ANDROID__
#include <android/log.h>
#include <sys/system_properties.h>

/* debug.hakux.logprio "e": the log at error level, for devices whose
 * Android drops every line below it (the Retroid Pocket Duo's, from every
 * app); else info. Read at the first line. */
static int log_prio(void)
{
    static int prio;
    if (!prio) {
        char v[PROP_VALUE_MAX] = "";
        __system_property_get("debug.hakux.logprio", v);
        prio = v[0] == 'e' ? ANDROID_LOG_ERROR : ANDROID_LOG_INFO;
    }
    return prio;
}
#endif

void nc_log(const char *tag, const char *fmt, ...)
{
    char buf[1024];
    va_list ap;
    va_start(ap, fmt);
    vsnprintf(buf, sizeof(buf), fmt, ap);
    va_end(ap);
    fprintf(stderr, "%s: %s\n", tag, buf);
#ifdef __ANDROID__
    __android_log_write(log_prio(), tag, buf);
#endif
}

void nc_dump_line(int fd, const char *line, size_t len)
{
    if (fd >= 0) {
        write(fd, line, len);
        return;
    }
    char tag[64] = "hakuX-native";
    const char *colon = memchr(line, ':', len);
    if (colon && (size_t)(colon - line) < sizeof(tag)) {
        memcpy(tag, line, (size_t)(colon - line));
        tag[colon - line] = '\0';
        len -= (size_t)(colon - line) + 1;
        line = colon + 1;
    }
    while (len && *line == ' ') {
        line++;
        len--;
    }
    while (len && line[len - 1] == '\n') {
        len--;
    }
    nc_log(tag, "%.*s", (int)len, line);
}
