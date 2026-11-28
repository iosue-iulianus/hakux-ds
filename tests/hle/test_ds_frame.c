/* hakuX DS: a frame's 2D overlay found by its jumps (native/ds/ds_frame.h),
 * on frames of the shape NFL 2K5's are (FINDINGS.md, session 9), their
 * offsets made up here. */
#include "hle_test.h"
#include "native/ds/ds_frame.h"

enum { RING = 0x3F70000, MAIN = 0x2400000, SIDE = 0x2300000, STATE = 0x2200000 };

typedef struct Seg {
    uint32_t start, len;                /* the segment's words, its last a jump */
} Seg;

/* Runs the frame's segments in order (each jumps to the next), from the
 * ring's jump at `ring`; returns the 1-based number of the jump marked, 0
 * for none, and how many were marked in *n. */
static unsigned run(NcDsFrame *f, uint32_t ring, const Seg *s, unsigned ns, unsigned *n)
{
    unsigned at = 0;
    *n = 0;
    uint32_t from = ring;
    for (unsigned i = 0; i < ns; i++) {
        if (nc_ds_frame_jump(f, from, s[i].start)) {
            at = i + 1;
            (*n)++;
        }
        from = s[i].start + s[i].len - 4;
    }
    if (nc_ds_frame_jump(f, from, ring + 4)) {  /* back to the ring */
        at = ns + 1;
        (*n)++;
    }
    return at;
}

/* main, side, state, three times, each buffer taken up where it was left */
static unsigned nine(Seg *s, uint32_t main, uint32_t side, uint32_t state)
{
    const uint32_t len[3][3] = { { 0x3000, 0x400, 0x40 }, { 0x8000, 0x200, 0x40 }, { 0x900, 0x40, 0x40 } };
    uint32_t at[3] = { main, side, state };
    unsigned n = 0;
    for (unsigned k = 0; k < 3; k++) {
        for (unsigned b = 0; b < 3; b++) {
            s[n++] = (Seg){ at[b], len[k][b] };
            at[b] += len[k][b];
        }
    }
    return n;
}

static void test_overlay_after_the_main_buffers_second_resume(void)
{
    NcDsFrame f;
    nc_ds_frame_reset(&f);
    Seg s[9];
    unsigned ns = nine(s, MAIN, SIDE, STATE), n;
    /* jumps: 1 into main, 4 main again, 5 side, 6 state, 7 main again: the overlay */
    HT_EQ_INT(run(&f, RING, s, ns, &n), 7);
    HT_EQ_INT(n, 1);
}

static void test_each_frame_once(void)
{
    NcDsFrame f;
    Seg s[9];
    unsigned ns, n;
    for (unsigned k = 0; k < 3; k++) {
        nc_ds_frame_reset(&f);              /* the swap */
        /* the frames alternate between two sets of buffers */
        ns = k & 1 ? nine(s, MAIN + 0x300000, SIDE + 0x2B000, STATE + 0x1B000) : nine(s, MAIN, SIDE, STATE);
        HT_EQ_INT(run(&f, RING + 0xCC * k, s, ns, &n), 7);
        HT_EQ_INT(n, 1);
    }
}

static void test_a_ring_wrap_before_the_frame(void)
{
    NcDsFrame f;
    nc_ds_frame_reset(&f);
    /* the ring's end jumps to its start after the swap, then on into the frame */
    HT_CHECK(!nc_ds_frame_jump(&f, RING + 0xBFFC, RING));
    Seg s[9];
    unsigned ns = nine(s, MAIN, SIDE, STATE), n;
    HT_EQ_INT(run(&f, RING + 0x40, s, ns, &n), 7);
    HT_EQ_INT(n, 1);
}

static void test_a_jump_to_the_next_word_changes_nothing(void)
{
    NcDsFrame f;
    nc_ds_frame_reset(&f);
    Seg s[9];
    unsigned ns = nine(s, MAIN, SIDE, STATE), n = 0, at = 0;
    uint32_t from = RING;
    for (unsigned i = 0; i < ns; i++) {
        if (nc_ds_frame_jump(&f, from, s[i].start)) {
            at = i + 1;
            n++;
        }
        /* a jump to its own next word inside each segment */
        HT_CHECK(!nc_ds_frame_jump(&f, s[i].start + 8, s[i].start + 12));
        from = s[i].start + s[i].len - 4;
    }
    HT_EQ_INT(at, 7);
    HT_EQ_INT(n, 1);
}

static void test_one_resume_marks_nothing(void)
{
    NcDsFrame f;
    nc_ds_frame_reset(&f);
    /* main, side, main again, then back to the ring: no second resume */
    const Seg s[3] = { { MAIN, 0x1000 }, { SIDE, 0x100 }, { MAIN + 0x1000, 0x800 } };
    unsigned n;
    HT_EQ_INT(run(&f, RING, s, 3, &n), 0);
    HT_EQ_INT(n, 0);
}

static void test_never_reset_still_marks_once(void)
{
    NcDsFrame f = { 0 };                    /* zeroed, as a static is before the first swap */
    Seg s[9];
    unsigned ns = nine(s, MAIN, SIDE, STATE), n;
    HT_EQ_INT(run(&f, RING, s, ns, &n), 7);
    HT_EQ_INT(n, 1);
}

int main(void)
{
    HT_RUN(test_overlay_after_the_main_buffers_second_resume);
    HT_RUN(test_each_frame_once);
    HT_RUN(test_a_ring_wrap_before_the_frame);
    HT_RUN(test_a_jump_to_the_next_word_changes_nothing);
    HT_RUN(test_one_resume_marks_nothing);
    HT_RUN(test_never_reset_still_marks_once);
    HT_DONE();
}
