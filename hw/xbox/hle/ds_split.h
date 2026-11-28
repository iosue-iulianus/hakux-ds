/*
 * hakuX DS: NFL 2K5's play-call panel taken out of the frame (FINDINGS.md,
 * session 9). While the second screen asks (hle_ds_split), each frame's 2D
 * overlay is found in the push buffer (native/ds/ds_frame.h, pb/pbdraw.c):
 * the frame as it is just before it (the 3D view) goes to the display, and
 * a rectangle of the finished frame (the panel's) to a buffer the second
 * screen reads (hle_ds_panel). Frames of another shape, and everything
 * while the split is off, are shown as they are.
 */
#ifndef HW_XBOX_HLE_DS_SPLIT_H
#define HW_XBOX_HLE_DS_SPLIT_H

#include <stdbool.h>
#include <stdint.h>

/* Any thread: the split on or off, and the finished frame's rectangle the
 * second screen wants, in the display's pixels before the render scale
 * (w or h 0: none, the display alone changes). */
void hle_ds_split(bool on, uint32_t x, uint32_t y, uint32_t w, uint32_t h);
bool hle_ds_split_on(void);

/* Any thread: the newest panel the GPU has finished, if newer than *serial:
 * its size in pixels (the rectangle at the render scale), copied as RGBA
 * rows into dst, stride bytes apart, when it fits max_w x max_h; *serial
 * becomes its own (opaque: alpha 255). False: nothing newer (or it doesn't fit: *w, *h say how
 * big it is). */
bool hle_ds_panel(uint8_t *dst, uint32_t stride, uint32_t max_w, uint32_t max_h,
                  uint32_t *w, uint32_t *h, uint64_t *serial);

/* Counters for the log: frames split, panels copied, panels read. */
void hle_ds_counts(uint64_t *splits, uint64_t *copies, uint64_t *reads);

#endif
