/*
 * hakuX DS: the core's calls for the app's second screen
 * (com.rfandango.haku_x.ds.DsNative).
 */
#include "native/ds/ds.h"

#include "native/core/vm.h"
#include "hw/xbox/hle/vk/back.h"

#include <jni.h>

#define EXPORT __attribute__((visibility("default")))

/* Guest physical RAM as a direct buffer over the VM's own view (no copy),
 * or null before the game has booted. The app reads it read only
 * (asReadOnlyBuffer): nothing on the second screen writes to the game. */
EXPORT JNIEXPORT jobject JNICALL Java_com_rfandango_haku_1x_ds_DsNative_nativeRam(JNIEnv *env, jclass cls)
{
    const NcVm *vm = nc_ds_vm();
    return vm ? (*env)->NewDirectByteBuffer(env, vm->phys, vm->ram_size) : NULL;
}

/* The guest's page table as a direct buffer (a u32 a 4 KiB page of the 4 GiB
 * space: physical address | 1, or 0 when unmapped), so the app translates an
 * address without a call into the core; null before boot. Read only too. */
EXPORT JNIEXPORT jobject JNICALL Java_com_rfandango_haku_1x_ds_DsNative_nativePageTable(JNIEnv *env, jclass cls)
{
    const NcVm *vm = nc_ds_vm();
    return vm ? (*env)->NewDirectByteBuffer(env, vm->pte, (jlong)((1ull << 32) / NC_PAGE) * 4) : NULL;
}

/* The physical address behind a guest virtual address, or -1. */
EXPORT JNIEXPORT jint JNICALL Java_com_rfandango_haku_1x_ds_DsNative_nativePhys(JNIEnv *env, jclass cls, jint va)
{
    const NcVm *vm = nc_ds_vm();
    if (!vm) {
        return -1;
    }
    const uint32_t pa = nc_vm_phys(vm, (uint32_t)va);
    return pa < vm->ram_size ? (jint)pa : -1;
}

/* The game's presented frames so far. */
EXPORT JNIEXPORT jlong JNICALL Java_com_rfandango_haku_1x_ds_DsNative_nativeFrame(JNIEnv *env, jclass cls)
{
    return (jlong)hle_back_swap_count();
}

/* Presses for player 1, two ints a step: buttons | analog << 16, and
 * down | up << 8 (frames). False: they don't fit in the queue. */
EXPORT JNIEXPORT jboolean JNICALL Java_com_rfandango_haku_1x_ds_DsNative_nativePress(JNIEnv *env, jclass cls,
                                                                                  jintArray steps)
{
    const jsize n = (*env)->GetArrayLength(env, steps) / 2;
    if (n <= 0 || n > NC_DS_QUEUE) {
        return JNI_FALSE;
    }
    jint v[2 * NC_DS_QUEUE];
    (*env)->GetIntArrayRegion(env, steps, 0, 2 * n, v);
    NcDsStep st[NC_DS_QUEUE];
    for (jsize i = 0; i < n; i++) {
        st[i].buttons = (uint16_t)v[2 * i];
        st[i].analog = (uint8_t)(v[2 * i] >> 16);
        st[i].sticks = (uint8_t)((uint32_t)v[2 * i] >> 24);
        st[i].down = (uint8_t)v[2 * i + 1];
        st[i].up = (uint8_t)(v[2 * i + 1] >> 8);
    }
    return nc_ds_press(st, (unsigned)n) ? JNI_TRUE : JNI_FALSE;
}

/* Presses still queued or playing. */
EXPORT JNIEXPORT jint JNICALL Java_com_rfandango_haku_1x_ds_DsNative_nativePending(JNIEnv *env, jclass cls)
{
    return (jint)nc_ds_pending();
}
