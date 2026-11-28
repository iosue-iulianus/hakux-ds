/*
 * hakuX native core: the console's memory size for a boot
 * (native/core/ram.c): the setting, and a savestate's own size winning.
 */
#include "hle_test.h"

#include "native/core/ram.h"

#define MIB(n) ((uint32_t)(n) << 20)

int main(void)
{
    /* the setting alone */
    HT_EQ_U32(nc_ram_size(NULL, 0), MIB(64));
    HT_EQ_U32(nc_ram_size("64", 0), MIB(64));
    HT_EQ_U32(nc_ram_size("128", 0), MIB(128));
    /* only the two sizes a console has: anything else is retail */
    HT_EQ_U32(nc_ram_size("", 0), MIB(64));
    HT_EQ_U32(nc_ram_size("256", 0), MIB(64));
    HT_EQ_U32(nc_ram_size("128 ", 0), MIB(64));
    /* a savestate boots at its own size, whatever the setting */
    HT_EQ_U32(nc_ram_size("128", MIB(64)), MIB(64));
    HT_EQ_U32(nc_ram_size(NULL, MIB(128)), MIB(128));
    HT_EQ_U32(nc_ram_size("64", MIB(128)), MIB(128));
    /* a state naming a size no console has: the setting's */
    HT_EQ_U32(nc_ram_size("128", MIB(32)), MIB(128));
    HT_EQ_U32(nc_ram_size(NULL, 0xFFFFFFFFu), MIB(64));
    HT_DONE();
}
