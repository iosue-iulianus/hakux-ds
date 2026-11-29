/* hakuX DS: the second screen's queued presses and its read-only view of
 * guest RAM (native/ds/ds.h), on a VM and pads built here. The game's frame
 * count (hle_back_swap_count) is the test's own. */
#include "hle_test.h"
#include "native/core/vm.h"
#include "native/dev/usb.h"
#include "native/ds/ds.h"

#include <stdlib.h>

static uint64_t g_frame;

uint64_t hle_back_swap_count(void)
{
    return g_frame;
}

/* The player's own controller: buttons and sticks the presses must hold back. */
static NcPadState own(void)
{
    NcPadState p = { 0 };
    p.buttons = NC_PAD_DPAD_LEFT | NC_PAD_BACK;
    p.analog[3] = 0x80;
    p.lx = 1234;
    p.ry = -321;
    return p;
}

static bool same(const NcPadState *a, const NcPadState *b)
{
    return a->buttons == b->buttons && !memcmp(a->analog, b->analog, sizeof(a->analog)) && a->lx == b->lx &&
           a->ly == b->ly && a->rx == b->rx && a->ry == b->ry;
}

static bool idle(const NcPadState *p)
{
    const NcPadState zero = { 0 };
    return same(p, &zero);
}

/* Player 1's pad as the game reads it at frame f. */
static NcPadState read_at(uint64_t f)
{
    g_frame = f;
    NcPadState p = own();
    nc_ds_pad(0, &p);
    return p;
}

/* Plays out whatever is queued, so each test starts from an empty queue. */
static void drain(void)
{
    for (unsigned i = 0; nc_ds_pending() && i < 100000; i++) {
        read_at(g_frame + 1);
    }
    read_at(g_frame + 1);
}

static void test_nothing_queued_passes_the_player_through(void)
{
    drain();
    const NcPadState want = own();
    NcPadState p = read_at(g_frame + 1);
    HT_CHECK(same(&p, &want));
    HT_EQ_INT(nc_ds_pending(), 0);
}

static void test_a_press_held_down_then_let_go_in_the_games_frames(void)
{
    drain();
    const NcDsStep st = { .buttons = NC_PAD_START, .down = 3, .up = 2 };
    HT_CHECK(nc_ds_press(&st, 1));
    HT_EQ_INT(nc_ds_pending(), 1);
    const uint64_t f0 = g_frame + 10;
    for (uint64_t f = f0; f < f0 + 3; f++) {
        NcPadState p = read_at(f);
        HT_EQ_U32(p.buttons, NC_PAD_START);       /* only the press: the player's own held back */
        HT_EQ_INT(p.lx, 0);
        HT_EQ_INT(p.analog[3], 0);
    }
    for (uint64_t f = f0 + 3; f < f0 + 5; f++) {
        NcPadState p = read_at(f);
        HT_CHECK(idle(&p));                       /* let go, the player still held back */
        HT_EQ_INT(nc_ds_pending(), 1);
    }
    NcPadState p = read_at(f0 + 5);               /* over: the player's own again */
    const NcPadState want = own();
    HT_CHECK(same(&p, &want));
    HT_EQ_INT(nc_ds_pending(), 0);
}

static void test_a_frame_read_twice_is_one_frame(void)
{
    drain();
    const NcDsStep st = { .buttons = NC_PAD_DPAD_UP, .down = 2, .up = 1 };
    HT_CHECK(nc_ds_press(&st, 1));
    const uint64_t f0 = g_frame + 1;
    for (unsigned k = 0; k < 5; k++) {            /* the game reads its pad often in one frame */
        HT_EQ_U32(read_at(f0).buttons, NC_PAD_DPAD_UP);
    }
    HT_EQ_U32(read_at(f0 + 1).buttons, NC_PAD_DPAD_UP);
    HT_CHECK(idle((NcPadState[]){ read_at(f0 + 2) }));
    HT_EQ_INT(nc_ds_pending(), 1);
    read_at(f0 + 3);
    HT_EQ_INT(nc_ds_pending(), 0);
}

static void test_steps_follow_each_other_in_order(void)
{
    drain();
    const NcDsStep st[3] = {
        { .buttons = NC_PAD_DPAD_DOWN, .down = 1, .up = 1 },
        { .buttons = NC_PAD_DPAD_RIGHT, .down = 2, .up = 0 },
        { .buttons = NC_PAD_START, .down = 1, .up = 1 },
    };
    HT_CHECK(nc_ds_press(st, 3));
    HT_EQ_INT(nc_ds_pending(), 3);
    const uint64_t f0 = g_frame + 1;
    const uint16_t want[] = { NC_PAD_DPAD_DOWN, 0, NC_PAD_DPAD_RIGHT, NC_PAD_DPAD_RIGHT, NC_PAD_START, 0 };
    for (unsigned i = 0; i < 6; i++) {
        HT_EQ_U32(read_at(f0 + i).buttons, want[i]);
    }
    HT_EQ_INT(nc_ds_pending(), 1);
    HT_EQ_U32(read_at(f0 + 6).buttons, own().buttons);
    HT_EQ_INT(nc_ds_pending(), 0);
}

static void test_a_queue_added_to_while_it_plays(void)
{
    drain();
    const NcDsStep a = { .buttons = NC_PAD_DPAD_UP, .down = 2, .up = 0 };
    const NcDsStep b = { .buttons = NC_PAD_DPAD_DOWN, .down = 1, .up = 0 };
    HT_CHECK(nc_ds_press(&a, 1));
    const uint64_t f0 = g_frame + 1;
    HT_EQ_U32(read_at(f0).buttons, NC_PAD_DPAD_UP);
    HT_CHECK(nc_ds_press(&b, 1));                 /* after the one playing */
    HT_EQ_INT(nc_ds_pending(), 2);
    HT_EQ_U32(read_at(f0 + 1).buttons, NC_PAD_DPAD_UP);
    HT_EQ_U32(read_at(f0 + 2).buttons, NC_PAD_DPAD_DOWN);
    HT_EQ_U32(read_at(f0 + 3).buttons, own().buttons);
}

static void test_a_step_waits_while_the_game_draws_nothing(void)
{
    drain();
    const NcDsStep st[2] = {
        { .buttons = NC_PAD_DPAD_LEFT, .down = 2, .up = 0 },
        { .buttons = NC_PAD_DPAD_RIGHT, .down = 2, .up = 0 },
    };
    HT_CHECK(nc_ds_press(st, 2));
    const uint64_t f0 = g_frame + 1;
    for (unsigned k = 0; k < 50; k++) {           /* a load: no frame drawn, the press stays down */
        HT_EQ_U32(read_at(f0).buttons, NC_PAD_DPAD_LEFT);
    }
    /* the game jumps ahead: the next step starts now, from its first frame,
     * none skipped */
    HT_EQ_U32(read_at(f0 + 100).buttons, NC_PAD_DPAD_RIGHT);
    HT_EQ_U32(read_at(f0 + 101).buttons, NC_PAD_DPAD_RIGHT);
    HT_EQ_INT(nc_ds_pending(), 1);
    HT_EQ_U32(read_at(f0 + 102).buttons, own().buttons);
}

static void test_analog_buttons_fully_pressed(void)
{
    drain();
    /* A (bit 0) and the right trigger (bit 7) */
    const NcDsStep st = { .analog = 0x81, .down = 1, .up = 0 };
    HT_CHECK(nc_ds_press(&st, 1));
    NcPadState p = read_at(g_frame + 1);
    HT_EQ_U32(p.buttons, 0);
    for (unsigned b = 0; b < 8; b++) {
        HT_EQ_INT(p.analog[b], b == 0 || b == 7 ? 0xff : 0);
    }
    drain();
}

static void test_the_sticks_held_fully_while_the_buttons_are(void)
{
    drain();
    /* two bits each from bit 0: right x, right y, left x, left y; 1
     * positive, 2 negative, 0 centred */
    const NcDsStep st = { .buttons = NC_PAD_LTHUMB, .sticks = 1 | 2 << 2 | 0 << 4 | 1 << 6, .down = 1, .up = 1 };
    HT_CHECK(nc_ds_press(&st, 1));
    const uint64_t f0 = g_frame + 1;
    NcPadState p = read_at(f0);
    HT_EQ_INT(p.rx, 32767);
    HT_EQ_INT(p.ry, -32767);
    HT_EQ_INT(p.lx, 0);
    HT_EQ_INT(p.ly, 32767);
    p = read_at(f0 + 1);                          /* let go: centred, not the player's */
    HT_EQ_INT(p.rx, 0);
    HT_EQ_INT(p.ry, 0);
    HT_EQ_INT(p.lx, 0);
    HT_EQ_INT(p.ly, 0);
    const NcDsStep left = { .sticks = 2 << 4 | 2 << 6, .down = 1, .up = 0 };
    HT_CHECK(nc_ds_press(&left, 1));
    p = read_at(f0 + 2);                          /* the first step over: the next from now */
    HT_EQ_INT(p.lx, -32767);
    HT_EQ_INT(p.ly, -32767);
    HT_EQ_INT(p.rx, 0);
    drain();
}

static void test_other_players_untouched(void)
{
    drain();
    const NcDsStep st = { .buttons = NC_PAD_START, .down = 5, .up = 5 };
    HT_CHECK(nc_ds_press(&st, 1));
    g_frame++;
    for (unsigned player = 1; player < 4; player++) {
        NcPadState p = own();
        nc_ds_pad(player, &p);
        const NcPadState want = own();
        HT_CHECK(same(&p, &want));
    }
    HT_EQ_U32(read_at(g_frame).buttons, NC_PAD_START);
    drain();
}

static void test_a_full_queue_refuses_presses_whole(void)
{
    drain();
    NcDsStep st[NC_DS_QUEUE + 1];
    for (unsigned i = 0; i <= NC_DS_QUEUE; i++) {
        st[i] = (NcDsStep){ .buttons = (uint16_t)(i & 1 ? NC_PAD_DPAD_UP : NC_PAD_DPAD_DOWN), .down = 1, .up = 0 };
    }
    HT_CHECK(!nc_ds_press(st, NC_DS_QUEUE + 1));  /* more than it holds: nothing queued */
    HT_EQ_INT(nc_ds_pending(), 0);
    HT_CHECK(nc_ds_press(st, NC_DS_QUEUE - 2));
    HT_CHECK(!nc_ds_press(st, 3));                /* doesn't fit: none of the three */
    HT_EQ_INT(nc_ds_pending(), NC_DS_QUEUE - 2);
    HT_CHECK(nc_ds_press(st, 2));                 /* exactly full */
    HT_EQ_INT(nc_ds_pending(), NC_DS_QUEUE);
    HT_CHECK(!nc_ds_press(st, 1));
    /* played in order across the ring's end */
    const uint64_t f0 = g_frame + 1;
    for (unsigned i = 0; i < NC_DS_QUEUE; i++) {
        const unsigned k = i < NC_DS_QUEUE - 2 ? i : i - (NC_DS_QUEUE - 2);
        HT_EQ_U32(read_at(f0 + i).buttons, st[k].buttons);
    }
    read_at(f0 + NC_DS_QUEUE);
    HT_EQ_INT(nc_ds_pending(), 0);
    HT_CHECK(nc_ds_press(st, NC_DS_QUEUE));       /* room again, from wherever the ring stands */
    drain();
}

/* A VM's page table and RAM, built here: 16 pages of physical RAM. */
enum { PAGES = 16 };

static NcVm *fake_vm(uint8_t *ram)
{
    static NcVm vm;
    memset(&vm, 0, sizeof(vm));
    vm.ram_size = PAGES * NC_PAGE;
    vm.phys = ram;
    vm.pte = calloc(NC_DS_PAGES, sizeof(uint32_t));
    for (uint32_t i = 0; i < PAGES * NC_PAGE; i++) {
        ram[i] = (uint8_t)(i * 7 + i / NC_PAGE);
    }
    vm.pte[0x00010] = 3 * NC_PAGE | NC_PTE_VALID;     /* guest 0x10000: physical page 3 */
    vm.pte[0x00011] = 9 * NC_PAGE | NC_PTE_VALID;     /* the next guest page elsewhere */
    vm.pte[0x00A8B] = 15 * NC_PAGE | NC_PTE_VALID;    /* a game's data page, RAM's last */
    vm.pte[0xD0000] = 2 * NC_PAGE;                    /* not valid */
    vm.pte[0xD0001] = PAGES * NC_PAGE | NC_PTE_VALID; /* past the end of RAM */
    vm.pte[0x80000] = 0 | NC_PTE_VALID;               /* the contiguous window's first */
    vm.pte[0xFFFFF] = 1 * NC_PAGE | NC_PTE_VALID;     /* the space's last page */
    return &vm;
}

static void test_ram_before_the_game_boots(void)
{
    /* runs first: nothing bound */
    uint32_t size = 99;
    HT_CHECK(nc_ds_vm() == NULL);
    HT_CHECK(nc_ds_ram(&size) == NULL);
    HT_EQ_INT(size, 0);
    HT_CHECK(nc_ds_pages() == NULL);
    HT_EQ_INT(NC_DS_PAGES, (1ull << 32) / NC_PAGE); /* the table covers the 4 GiB space */
    HT_EQ_U32(nc_ds_phys(0x10000), UINT32_MAX);
}

static void test_ram_is_the_vms_unprotected_view_read_only(void)
{
    static uint8_t ram[PAGES * NC_PAGE], before[PAGES * NC_PAGE];
    NcVm *vm = fake_vm(ram);
    vm->ram = ram + 1;                    /* the guest's view: never the one handed out */
    memcpy(before, ram, sizeof(ram));
    nc_ds_bind(vm);
    uint32_t size = 0;
    const uint8_t *r = nc_ds_ram(&size);  /* const: the second screen cannot write through it */
    HT_CHECK(r == vm->phys);
    HT_EQ_INT(size, PAGES * NC_PAGE);
    HT_CHECK(nc_ds_pages() == vm->pte);
    unsigned sum = 0;
    for (uint32_t va = 0x10000; va < 0x12000; va++) {
        sum += r[nc_ds_phys(va)];
    }
    HT_CHECK(sum != 0);
    HT_CHECK(!memcmp(before, ram, sizeof(ram)));  /* reading changed nothing */
    free(vm->pte);
}

static void test_a_guest_address_through_the_page_table(void)
{
    static uint8_t ram[PAGES * NC_PAGE];
    NcVm *vm = fake_vm(ram);
    nc_ds_bind(vm);
    HT_EQ_U32(nc_ds_phys(0x10000), 3 * NC_PAGE);
    HT_EQ_U32(nc_ds_phys(0x10ABC), 3 * NC_PAGE + 0xABC);     /* the offset kept */
    HT_EQ_U32(nc_ds_phys(0x10FFF), 3 * NC_PAGE + 0xFFF);
    HT_EQ_U32(nc_ds_phys(0x11000), 9 * NC_PAGE);              /* contiguous in the guest, not in RAM */
    HT_EQ_U32(nc_ds_phys(0xA8BE00), 15 * NC_PAGE + 0xE00);
    HT_EQ_U32(nc_ds_phys(0x80000004), 4);
    HT_EQ_U32(nc_ds_phys(0xFFFFFFFF), 1 * NC_PAGE + 0xFFF);
    uint32_t size;
    HT_EQ_INT(nc_ds_ram(&size)[nc_ds_phys(0x10ABC)], ram[3 * NC_PAGE + 0xABC]);
    free(vm->pte);
}

static void test_an_unmapped_page(void)
{
    static uint8_t ram[PAGES * NC_PAGE];
    NcVm *vm = fake_vm(ram);
    nc_ds_bind(vm);
    HT_EQ_U32(nc_ds_phys(0), UINT32_MAX);               /* never mapped */
    HT_EQ_U32(nc_ds_phys(0x12000), UINT32_MAX);         /* past a mapped run */
    HT_EQ_U32(nc_ds_phys(0xD0000010), UINT32_MAX);      /* an entry without its valid bit */
    HT_EQ_U32(nc_ds_phys(0xD0001010), UINT32_MAX);      /* valid, but past the end of RAM */
    HT_EQ_U32(nc_ds_phys(0x0FFFF), UINT32_MAX);         /* the byte before a mapped page */
    free(vm->pte);
}

int main(void)
{
    HT_RUN(test_ram_before_the_game_boots);
    HT_RUN(test_ram_is_the_vms_unprotected_view_read_only);
    HT_RUN(test_a_guest_address_through_the_page_table);
    HT_RUN(test_an_unmapped_page);
    HT_RUN(test_nothing_queued_passes_the_player_through);
    HT_RUN(test_a_press_held_down_then_let_go_in_the_games_frames);
    HT_RUN(test_a_frame_read_twice_is_one_frame);
    HT_RUN(test_steps_follow_each_other_in_order);
    HT_RUN(test_a_queue_added_to_while_it_plays);
    HT_RUN(test_a_step_waits_while_the_game_draws_nothing);
    HT_RUN(test_analog_buttons_fully_pressed);
    HT_RUN(test_the_sticks_held_fully_while_the_buttons_are);
    HT_RUN(test_other_players_untouched);
    HT_RUN(test_a_full_queue_refuses_presses_whole);
    HT_DONE();
}
