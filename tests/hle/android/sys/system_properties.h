/* Android's system properties, for host builds of the core's sources: none
 * set (the debug switches read as unset). */
#ifndef TESTS_HLE_ANDROID_SYS_SYSTEM_PROPERTIES_H
#define TESTS_HLE_ANDROID_SYS_SYSTEM_PROPERTIES_H

#define PROP_VALUE_MAX 92

static inline int __system_property_get(const char *name, char *value)
{
    (void)name;
    value[0] = 0;
    return 0;
}

#endif
