/*
 * hakuX DS: the core's calls for the app's second screen
 * (com.rfandango.haku_x.ds.DsNative).
 */
#include "native/ds/ds.h"

#include "native/core/vm.h"
#include "hw/xbox/hle/vk/back.h"
#include "hw/xbox/hle/ds_split.h"

#include <android/bitmap.h>
#include <jni.h>

#define EXPORT __attribute__((visibility("default")))

/* Guest physical RAM as a direct buffer over the VM's own view (no copy),
 * or null before the game has booted. The app reads it read only
 * (asReadOnlyBuffer): nothing on the second screen writes to the game. */
EXPORT JNIEXPORT jobject JNICALL Java_com_rfandango_haku_1x_ds_DsNative_nativeRam(JNIEnv *env, jclass cls)
{
    uint32_t size;
    const uint8_t *ram = nc_ds_ram(&size);
    /* the JNI's buffer takes a writable pointer; the app only reads it */
    return ram ? (*env)->NewDirectByteBuffer(env, (void *)ram, size) : NULL;
}

/* The guest's page table as a direct buffer (a u32 a 4 KiB page of the 4 GiB
 * space: physical address | 1, or 0 when unmapped), so the app translates an
 * address without a call into the core; null before boot. Read only too. */
EXPORT JNIEXPORT jobject JNICALL Java_com_rfandango_haku_1x_ds_DsNative_nativePageTable(JNIEnv *env, jclass cls)
{
    const uint32_t *pages = nc_ds_pages();
    return pages ? (*env)->NewDirectByteBuffer(env, (void *)pages, (jlong)NC_DS_PAGES * 4) : NULL;
}

/* The physical address behind a guest virtual address, or -1. */
EXPORT JNIEXPORT jint JNICALL Java_com_rfandango_haku_1x_ds_DsNative_nativePhys(JNIEnv *env, jclass cls, jint va)
{
    const uint32_t pa = nc_ds_phys((uint32_t)va);
    return pa == UINT32_MAX ? -1 : (jint)pa;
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

/* The play-call split (hw/xbox/hle/ds_split.h): on or off, and its layout
 * (null: unchanged): 20 ints, x y w h each of the panel, the 3D window, its
 * place on the top screen and the two kept rectangles, display pixels. */
EXPORT JNIEXPORT void JNICALL Java_com_rfandango_haku_1x_ds_DsNative_nativeSplit(JNIEnv *env, jclass cls,
                                                                              jboolean on, jintArray layout)
{
    if (!layout || (*env)->GetArrayLength(env, layout) < 20) {
        hle_ds_split(on, NULL);
        return;
    }
    jint v[20];
    (*env)->GetIntArrayRegion(env, layout, 0, 20, v);
    HleDsRect r[5];
    for (int i = 0; i < 5; i++) {
        r[i] = (HleDsRect){ v[4 * i] > 0 ? (uint32_t)v[4 * i] : 0, v[4 * i + 1] > 0 ? (uint32_t)v[4 * i + 1] : 0,
                            v[4 * i + 2] > 0 ? (uint32_t)v[4 * i + 2] : 0,
                            v[4 * i + 3] > 0 ? (uint32_t)v[4 * i + 3] : 0 };
    }
    const HleDsLayout l = { .panel = r[0], .window = r[1], .to = r[2], .keep = { r[3], r[4] } };
    hle_ds_split(on, &l);
}

/* The newest panel into bitmap (ARGB_8888), if newer than the last one
 * given: its number (> 0); 0: nothing newer; -(w << 16 | h): it needs a
 * bitmap of w x h (null, or another size). One reader: the page's thread. */
EXPORT JNIEXPORT jlong JNICALL Java_com_rfandango_haku_1x_ds_DsNative_nativePanel(JNIEnv *env, jclass cls,
                                                                               jobject bitmap)
{
    static uint64_t s_serial;
    AndroidBitmapInfo info = { 0 };
    void *px = NULL;
    if (bitmap && (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS ||
                   info.format != ANDROID_BITMAP_FORMAT_RGBA_8888)) {
        bitmap = NULL;
    }
    if (bitmap && AndroidBitmap_lockPixels(env, bitmap, &px) != ANDROID_BITMAP_RESULT_SUCCESS) {
        bitmap = NULL;
    }
    uint32_t w = 0, h = 0;
    uint64_t serial = s_serial;
    const bool got = hle_ds_panel(px, bitmap ? info.stride : 0, bitmap ? info.width : 0,
                                  bitmap ? info.height : 0, &w, &h, &serial);
    if (bitmap) {
        AndroidBitmap_unlockPixels(env, bitmap);
    }
    if (got && w == info.width && h == info.height) {
        s_serial = serial;
        return (jlong)serial;
    }
    if (w && h && (w != info.width || h != info.height)) {
        return -(jlong)((uint64_t)w << 16 | h);
    }
    return 0;
}

/* The overlay's clip rectangles in the last split frame (ds_split.h
 * hle_ds_cells): x y w h each, frame pixels, in the order drawn. */
EXPORT JNIEXPORT jintArray JNICALL Java_com_rfandango_haku_1x_ds_DsNative_nativeCells(JNIEnv *env, jclass cls)
{
    HleDsRect r[HLE_DS_CELLS];
    const unsigned n = hle_ds_cells(r, HLE_DS_CELLS);
    const unsigned k = n < HLE_DS_CELLS ? n : HLE_DS_CELLS;
    jint v[4 * HLE_DS_CELLS];
    for (unsigned i = 0; i < k; i++) {
        v[4 * i] = (jint)r[i].x;
        v[4 * i + 1] = (jint)r[i].y;
        v[4 * i + 2] = (jint)r[i].w;
        v[4 * i + 3] = (jint)r[i].h;
    }
    jintArray a = (*env)->NewIntArray(env, (jsize)(4 * k));
    if (a && k) {
        (*env)->SetIntArrayRegion(env, a, 0, (jsize)(4 * k), v);
    }
    return a;
}

/* The button markers the split left out of the last frame's panel
 * (ds_split.h hle_ds_marks): button (0 A, 1 B, 2 X, 3 Y, 4 L), x y w h each,
 * frame pixels, in the order drawn. */
EXPORT JNIEXPORT jintArray JNICALL Java_com_rfandango_haku_1x_ds_DsNative_nativeMarks(JNIEnv *env, jclass cls)
{
    HleDsMark m[HLE_DS_MARKS];
    const unsigned n = hle_ds_marks(m, HLE_DS_MARKS);
    const unsigned k = n < HLE_DS_MARKS ? n : HLE_DS_MARKS;
    jint v[5 * HLE_DS_MARKS];
    for (unsigned i = 0; i < k; i++) {
        v[5 * i] = (jint)m[i].button;
        v[5 * i + 1] = (jint)m[i].at.x;
        v[5 * i + 2] = (jint)m[i].at.y;
        v[5 * i + 3] = (jint)m[i].at.w;
        v[5 * i + 4] = (jint)m[i].at.h;
    }
    jintArray a = (*env)->NewIntArray(env, (jsize)(5 * k));
    if (a && k) {
        (*env)->SetIntArrayRegion(env, a, 0, (jsize)(5 * k), v);
    }
    return a;
}

/* A play card's field before its art (ds_split.h hle_ds_field) into bitmap,
 * as nativePanel; at[4] its clip, frame pixels. */
EXPORT JNIEXPORT jlong JNICALL Java_com_rfandango_haku_1x_ds_DsNative_nativeField(JNIEnv *env, jclass cls,
                                                                               jobject bitmap, jintArray at)
{
    static uint64_t s_serial;
    AndroidBitmapInfo info = { 0 };
    void *px = NULL;
    if (bitmap && (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS ||
                   info.format != ANDROID_BITMAP_FORMAT_RGBA_8888)) {
        bitmap = NULL;
    }
    if (bitmap && AndroidBitmap_lockPixels(env, bitmap, &px) != ANDROID_BITMAP_RESULT_SUCCESS) {
        bitmap = NULL;
    }
    uint32_t w = 0, h = 0;
    uint64_t serial = s_serial;
    HleDsRect r = { 0 };
    const bool got = hle_ds_field(px, bitmap ? info.stride : 0, bitmap ? info.width : 0,
                                  bitmap ? info.height : 0, &w, &h, &serial, &r);
    if (bitmap) {
        AndroidBitmap_unlockPixels(env, bitmap);
    }
    if (at && (*env)->GetArrayLength(env, at) >= 4) {
        const jint v[4] = { (jint)r.x, (jint)r.y, (jint)r.w, (jint)r.h };
        (*env)->SetIntArrayRegion(env, at, 0, 4, v);
    }
    if (got && w == info.width && h == info.height) {
        s_serial = serial;
        return (jlong)serial;
    }
    if (w && h && (w != info.width || h != info.height)) {
        return -(jlong)((uint64_t)w << 16 | h);
    }
    return 0;
}
