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

/* A rectangle in the display's pixels before the render scale (w or h 0:
 * none). */
typedef struct HleDsRect {
    uint32_t x, y, w, h;
} HleDsRect;

#define HLE_DS_KEEP 2

/* Where things go (all in the display's pixels):
 * - panel: the finished frame's rectangle copied for the second screen;
 * - window, to: the game's 3D view when it draws it in a window (a real
 *   game's play calling): the top screen shows the window scaled into `to`,
 *   black round it; none: the frame before its overlay as it is;
 * - keep: rectangles of the finished frame (overlay included: the score
 *   bar) put back on the top screen where they were. */
typedef struct HleDsLayout {
    HleDsRect panel, window, to;
    HleDsRect keep[HLE_DS_KEEP];
} HleDsLayout;

/* Any thread: the split on or off, and its layout (NULL: unchanged). */
void hle_ds_split(bool on, const HleDsLayout *l);
bool hle_ds_split_on(void);

/* Any thread: the newest panel the GPU has finished, if newer than *serial:
 * its size in pixels (the rectangle at the render scale), copied as RGBA
 * rows into dst, stride bytes apart, when it fits max_w x max_h; *serial
 * becomes its own (opaque: alpha 255). False: nothing newer (or it doesn't fit: *w, *h say how
 * big it is). */
bool hle_ds_panel(uint8_t *dst, uint32_t stride, uint32_t max_w, uint32_t max_h,
                  uint32_t *w, uint32_t *h, uint64_t *serial);

/* The overlay's clip rectangles, as the game drew them (frame pixels, in
 * the order drawn, each once): NFL 2K5 draws each play card's art inside
 * its own window clip, so the cards are among them. Decode thread, at each
 * split frame's swap: hle_ds_cells_set; any thread: hle_ds_cells, the last
 * frame's (how many; at most max copied). */
#define HLE_DS_CELLS 8
void hle_ds_cells_set(const HleDsRect *r, unsigned n);
unsigned hle_ds_cells(HleDsRect *r, unsigned max);

/* The play cards' player markers: NFL 2K5 draws each player's marker
 * after his card's clip, one sprite each from a 4 x 2 sheet (A B X Y along
 * the top, then L, the line's box, the defender's X, the formation's
 * ring), in the order of the players' places; while the split is on the
 * decoder keeps where each lands (frame pixels, the sprite's square; button
 * the sheet's cell, 0 to 7) and leaves the five buttons' out, for the
 * second screen to draw its own. */
#define HLE_DS_MARKS 48
enum { HLE_DS_A, HLE_DS_B, HLE_DS_X, HLE_DS_Y, HLE_DS_L };
typedef struct HleDsMark {
    uint32_t button;
    HleDsRect at;
} HleDsMark;
void hle_ds_marks_set(const HleDsMark *m, unsigned n);
unsigned hle_ds_marks(HleDsMark *m, unsigned max);

/* Any thread: a play card's field as the game drew it before its art (its
 * turf, lines and end zone at the ball's spot: the first card of each split
 * frame, cut at the decoder's first sprite in it), as hle_ds_panel; *at its
 * clip, frame pixels. */
bool hle_ds_field(uint8_t *dst, uint32_t stride, uint32_t max_w, uint32_t max_h,
                  uint32_t *w, uint32_t *h, uint64_t *serial, HleDsRect *at);

/* Counters for the log: frames split, panels copied, panels read. */
void hle_ds_counts(uint64_t *splits, uint64_t *copies, uint64_t *reads);

#endif
