/*
 * hakuX native core: the console's memory size for a boot. A retail Xbox has
 * 64 MiB; a debug kit (and xemu's 128 MiB setting) 128 MiB, which some mods
 * need. Pure C, host tested (tests/hle/test_ram.c).
 */
#ifndef NATIVE_CORE_RAM_H
#define NATIVE_CORE_RAM_H

#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

#define NC_RAM_DEBUG_KIT (128u << 20)

/* The RAM for a boot, in bytes. setting: the front end's ram= (or the
 * NC_RAM_MB switch), "128" for a debug kit's, anything else (NULL too) the
 * retail 64 MiB. state_ram: a savestate's (NcStateInfo.ram_size), 0 for no
 * state; a state loads only at its own size, so it wins when it is one of
 * the two. */
uint32_t nc_ram_size(const char *setting, uint32_t state_ram);

#ifdef __cplusplus
}
#endif

#endif
