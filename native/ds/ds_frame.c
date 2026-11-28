/*
 * hakuX DS: a frame's 2D overlay found by its jumps (ds_frame.h).
 */
#include "native/ds/ds_frame.h"

#include <string.h>

void nc_ds_frame_reset(NcDsFrame *f)
{
    memset(f, 0, sizeof(*f));
    f->n = 1;                           /* chain 0: where the swap is */
}

bool nc_ds_frame_jump(NcDsFrame *f, uint32_t from, uint32_t to)
{
    if (!f->n) {
        nc_ds_frame_reset(f);
    }
    if (to == from + 4) {
        return false;                   /* to its next word: the same segment goes on */
    }
    f->chain[f->cur].exit = from;
    f->chain[f->cur].left = true;
    for (unsigned i = 0; i < NC_DS_FRAME_CHAINS && i < f->n; i++) {
        if (i != f->cur && f->chain[i].left && to == f->chain[i].exit + 4) {
            f->cur = i;
            if (++f->chain[i].resumes == NC_DS_FRAME_RESUMES && !f->marked) {
                f->marked = true;
                return true;
            }
            return false;
        }
    }
    /* a buffer not seen yet this frame */
    f->cur = f->n++ % NC_DS_FRAME_CHAINS;
    memset(&f->chain[f->cur], 0, sizeof(f->chain[f->cur]));
    return false;
}
