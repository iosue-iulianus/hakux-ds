/*
 * hakuX DS: guest RAM for the second screen, and its queued button presses
 * (ds.h).
 */
#include "native/ds/ds.h"

#include "native/core/vm.h"
#include "native/dev/usb.h"
#include "hw/xbox/hle/vk/back.h"

#include <pthread.h>
#include <stdarg.h>
#include <stdio.h>
#ifdef __ANDROID__
#include <android/log.h>
#endif
#include <string.h>

/* The log (tag hakuX-ds) at error level: the Retroid Pocket Duo drops every
 * line below error (nc_log writes info), as the app's DsLog explains. */
__attribute__((format(printf, 1, 2))) static void ds_log(const char *fmt, ...)
{
    char buf[512];
    va_list ap;
    va_start(ap, fmt);
    vsnprintf(buf, sizeof(buf), fmt, ap);
    va_end(ap);
#ifdef __ANDROID__
    __android_log_write(ANDROID_LOG_ERROR, "hakuX-ds", buf);
#else
    fprintf(stderr, "hakuX-ds: %s\n", buf);
#endif
}

static struct NcVm *volatile g_vm;

void nc_ds_bind(struct NcVm *vm)
{
    g_vm = vm;
    ds_log("guest RAM: %u MiB", vm->ram_size >> 20);
}

const struct NcVm *nc_ds_vm(void)
{
    return g_vm;
}

const uint8_t *nc_ds_ram(uint32_t *size)
{
    const NcVm *vm = g_vm;
    *size = vm ? vm->ram_size : 0;
    return vm ? vm->phys : NULL;
}

const uint32_t *nc_ds_pages(void)
{
    const NcVm *vm = g_vm;
    return vm ? vm->pte : NULL;
}

uint32_t nc_ds_phys(uint32_t va)
{
    const NcVm *vm = g_vm;
    if (!vm) {
        return UINT32_MAX;
    }
    const uint32_t pa = nc_vm_phys(vm, va);
    return pa < vm->ram_size ? pa : UINT32_MAX;
}

/* The queue: g_q[g_head], ... (g_len of them), the first playing since the
 * game's frame g_t0 once g_started. Frames are the game's presented frames
 * (hle_back_swap_count), so a press lasts as many frames as the game draws,
 * whatever its frame rate, and waits while the game draws none (loading). */
static pthread_mutex_t g_lock = PTHREAD_MUTEX_INITIALIZER;
static NcDsStep g_q[NC_DS_QUEUE];
static unsigned g_head, g_len;
static uint64_t g_t0;
static bool g_started;

bool nc_ds_press(const NcDsStep *steps, unsigned n)
{
    pthread_mutex_lock(&g_lock);
    const bool fits = g_len + n <= NC_DS_QUEUE;
    if (fits) {
        for (unsigned i = 0; i < n; i++) {
            g_q[(g_head + g_len++) % NC_DS_QUEUE] = steps[i];
        }
    }
    pthread_mutex_unlock(&g_lock);
    if (!fits) {
        ds_log("presses: %u don't fit (%u queued)", n, g_len);
    }
    return fits;
}

unsigned nc_ds_pending(void)
{
    pthread_mutex_lock(&g_lock);
    const unsigned n = g_len;
    pthread_mutex_unlock(&g_lock);
    return n;
}

void nc_ds_pad(unsigned player, NcPadState *p)
{
    if (player != 0) {
        return;
    }
    pthread_mutex_lock(&g_lock);
    if (g_len) {
        const uint64_t f = hle_back_swap_count();
        if (!g_started) {
            g_started = true;
            g_t0 = f;
        }
        /* a step over: the next starts now (not where the last should have
         * ended, so none is skipped after the game stood still) */
        if (f - g_t0 >= (uint64_t)g_q[g_head].down + g_q[g_head].up) {
            g_head = (g_head + 1) % NC_DS_QUEUE;
            g_len--;
            g_t0 = f;
        }
        if (g_len) {
            const NcDsStep *st = &g_q[g_head];
            memset(p, 0, sizeof(*p));
            if (f - g_t0 < st->down) {
                p->buttons = st->buttons;
                for (unsigned b = 0; b < 8; b++) {
                    if (st->analog & (1u << b)) {
                        p->analog[b] = 0xff;
                    }
                }
                int16_t *axes[4] = {&p->rx, &p->ry, &p->lx, &p->ly};
                for (unsigned a = 0; a < 4; a++) {
                    const unsigned v = (st->sticks >> (2 * a)) & 3u;
                    *axes[a] = v == 1 ? 32767 : v == 2 ? -32767 : 0;
                }
            }
        } else {
            g_started = false;
        }
    }
    pthread_mutex_unlock(&g_lock);
}
