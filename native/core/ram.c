/*
 * hakuX native core: the console's memory size for a boot (ram.h).
 */
#include "native/core/ram.h"

#include <stdlib.h>
#include <string.h>

#define NC_RAM_RETAIL_SIZE (64u << 20) /* vm.h NC_RAM_RETAIL, without its dependencies */

uint32_t nc_ram_size(const char *setting, uint32_t state_ram)
{
    if (state_ram == NC_RAM_RETAIL_SIZE || state_ram == NC_RAM_DEBUG_KIT) {
        return state_ram;
    }
    return setting && !strcmp(setting, "128") ? NC_RAM_DEBUG_KIT : NC_RAM_RETAIL_SIZE;
}
