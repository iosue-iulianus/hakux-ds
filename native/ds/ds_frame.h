/*
 * hakuX DS: where a frame's 2D overlay starts, from the jumps in its push
 * buffer (pure: no core, no GPU; host tests in tests/hle/test_ds_frame.c).
 *
 * NFL 2K5 builds each frame itself, in three buffers joined by jumps
 * (FINDINGS.md, session 9): D3D's ring flips, then jumps into the frame's
 * main buffer; the main buffer is left for a side buffer (effects), which
 * jumps to a state buffer (a reset), which jumps back into the main buffer
 * on the word after the jump that left it ("a resume"). Every frame seen
 * on the PC resumes twice: after the second resume comes the 2D overlay
 * alone (the play-call panel while one is up), the 3D view and its effects
 * all before it.
 *
 * The buffers are told apart by their jumps alone: each segment ends in a
 * jump, and a jump to the word after an earlier segment's last one resumes
 * that buffer (a chain). The main buffer is the first chain resumed twice
 * (the side and state buffers are resumed too, each once before it is).
 *
 * So, fed the decoder's jumps (HlePbSink.jump) and reset at each swap, the
 * mark says once a frame: the overlay starts now. A frame of another shape
 * is never marked.
 */
#ifndef NC_DS_FRAME_H
#define NC_DS_FRAME_H

#include <stdbool.h>
#include <stdint.h>

#define NC_DS_FRAME_CHAINS 8            /* buffers followed in a frame */
#define NC_DS_FRAME_RESUMES 2           /* the overlay starts at the main buffer's second resume */

typedef struct NcDsFrame {
    struct {
        uint32_t exit;                  /* its last segment's jump (its word's offset) */
        unsigned resumes;
        bool left;                      /* exit is set */
    } chain[NC_DS_FRAME_CHAINS];
    unsigned n;                         /* chains made this frame (the oldest overwritten past the array) */
    unsigned cur;                       /* the chain being read */
    bool marked;
} NcDsFrame;

/* A swap: a new frame begins (in the segment the swap is in). */
void nc_ds_frame_reset(NcDsFrame *f);
/* A jump from the word at `from` to `to` (DMA offsets): true once a frame,
 * at the jump that starts its overlay. */
bool nc_ds_frame_jump(NcDsFrame *f, uint32_t from, uint32_t to);

#endif
