/* The heap fix (native/core/vm.c nc_vm_settle, called by native/kernel/mm.c
 * before MmGetPhysicalAddress and a first MmLockUnlockBufferPages pin a
 * page): a page about to be pinned for good moves up first, so it doesn't
 * split free memory. On a VM of 8 MiB built here (vm.c itself: the 4 GiB
 * reservation and the RAM memfd, as on the device); its layouts are made up,
 * shaped as NFL 2K5's boot was (FINDINGS.md, the heap). */
#include "hle_test.h"
#include "native/core/vm.h"

#include <stdarg.h>
#include <stdlib.h>
#include <sys/mman.h>
#include <unistd.h>

/* The core's glue vm.c links against, stubbed. */
void nc_log(const char *tag, const char *fmt, ...)
{
    va_list ap;
    va_start(ap, fmt);
    fprintf(stderr, "  [%s] ", tag);
    vfprintf(stderr, fmt, ap);
    fprintf(stderr, "\n");
    va_end(ap);
}

int hle_uma_ram_fd(size_t size)
{
    return -1; /* no AHB: the memfd */
}

enum {
    RAM = 8u << 20,
    MiB = 1u << 20,
    BELOW = RAM - NC_TOP_RESERVE, /* where the top reserve starts */
};

static bool vm_up(NcVm *vm)
{
    if (!nc_vm_init(vm, RAM)) {
        fprintf(stderr, "nc_vm_init failed\n");
        return false;
    }
    return true;
}

static void vm_down(NcVm *vm)
{
    munmap(vm->reservation, vm->reservation_len);
    munmap(vm->phys, vm->ram_size);
    close(vm->ram_fd);
    free(vm->page_used);
    free(vm->pte);
    free(vm->rmap);
    free(vm->wp);
    free(vm->pin);
}

/* A virtual page: physical page pa mapped at va, its bytes marked. */
static void vpage(NcVm *vm, uint32_t va, uint32_t pa)
{
    HT_CHECK(nc_vm_claim_phys(vm, pa, NC_PAGE));
    HT_CHECK(nc_vm_map(vm, va, pa, NC_PAGE));
    for (uint32_t i = 0; i < NC_PAGE; i += 4) {
        nc_wr32(vm->phys + pa + i, va + i);
    }
}

static bool marked(const NcVm *vm, uint32_t va)
{
    const uint32_t pa = nc_vm_phys(vm, va);
    if (pa == UINT32_MAX) {
        return false;
    }
    for (uint32_t i = 0; i < NC_PAGE; i += 4) {
        if (nc_rd32(vm->phys + pa + i) != va + i) {
            return false;
        }
    }
    return true;
}

/* Free runs of physical pages in [lo, hi): how many, the largest in pages. */
static unsigned free_runs(const NcVm *vm, uint32_t lo, uint32_t hi, uint32_t *largest)
{
    unsigned runs = 0;
    *largest = 0;
    for (uint32_t p = lo / NC_PAGE; p < hi / NC_PAGE;) {
        if (vm->page_used[p]) {
            p++;
            continue;
        }
        uint32_t q = p;
        while (q < hi / NC_PAGE && !vm->page_used[q]) {
            q++;
        }
        runs++;
        *largest = q - p > *largest ? q - p : *largest;
        p = q;
    }
    return runs;
}

static void test_a_page_moves_to_the_highest_free_page_above_it(void)
{
    NcVm vm;
    if (!vm_up(&vm)) {
        ht_failures++;
        return;
    }
    HT_CHECK(nc_vm_claim_phys(&vm, 5 * MiB, 3 * MiB)); /* what never moves, the reserve too */
    HT_CHECK(nc_vm_claim_phys(&vm, 4 * MiB, MiB / 2));
    /* free: [4.5, 5) MiB above the page and everything below 4 MiB */
    vpage(&vm, 0x11000, 3 * MiB);
    const uint32_t pa = nc_vm_settle(&vm, 3 * MiB + 0x123);
    HT_EQ_U32(pa, 5 * MiB - NC_PAGE + 0x123);                 /* just under what never moves, offset kept */
    HT_EQ_U32(nc_vm_phys(&vm, 0x11123), pa);                  /* its virtual address follows it */
    HT_CHECK(marked(&vm, 0x11000));                           /* its bytes too */
    HT_EQ_INT(vm.page_used[3 * MiB / NC_PAGE], 0);            /* where it was is free */
    HT_EQ_INT(vm.page_used[pa / NC_PAGE], 1);
    HT_EQ_U32(vm.rmap[pa / NC_PAGE], 0x11000);
    HT_EQ_U32(vm.rmap[3 * MiB / NC_PAGE], 0);
    HT_EQ_U32(nc_vm_settle(&vm, pa), pa);                     /* settled: nothing free above it now */
    vm_down(&vm);
}

static void test_below_the_top_reserve_first_then_in_it(void)
{
    NcVm vm;
    if (!vm_up(&vm)) {
        ht_failures++;
        return;
    }
    /* free pages both under the reserve and in it: under it wins */
    vpage(&vm, 0x20000, 2 * MiB);
    HT_EQ_U32(nc_vm_settle(&vm, 2 * MiB), BELOW - NC_PAGE);
    /* nothing free above a page but in the reserve: the reserve's highest */
    HT_CHECK(nc_vm_claim_phys(&vm, 3 * MiB, BELOW - NC_PAGE - 3 * MiB));
    vpage(&vm, 0x21000, 3 * MiB - NC_PAGE);
    HT_EQ_U32(nc_vm_settle(&vm, 3 * MiB - NC_PAGE), RAM - NC_PAGE);
    HT_CHECK(marked(&vm, 0x20000));
    HT_CHECK(marked(&vm, 0x21000));
    vm_down(&vm);
}

static void test_only_upwards(void)
{
    NcVm vm;
    if (!vm_up(&vm)) {
        ht_failures++;
        return;
    }
    /* free below, everything above taken: it stays */
    HT_CHECK(nc_vm_claim_phys(&vm, 6 * MiB + NC_PAGE, 2 * MiB - NC_PAGE));
    vpage(&vm, 0x30000, 6 * MiB);
    HT_EQ_U32(nc_vm_settle(&vm, 6 * MiB + 0x40), 6 * MiB + 0x40);
    HT_EQ_U32(nc_vm_phys(&vm, 0x30040), 6 * MiB + 0x40);
    HT_CHECK(marked(&vm, 0x30000));
    vm_down(&vm);
}

static void test_pages_that_cannot_move_stay(void)
{
    NcVm vm;
    if (!vm_up(&vm)) {
        ht_failures++;
        return;
    }
    vpage(&vm, 0x40000, 1 * MiB);                 /* its address already went out */
    nc_vm_pin(&vm, 1 * MiB, true, 0);
    HT_EQ_U32(nc_vm_settle(&vm, 1 * MiB), 1 * MiB);
    vpage(&vm, 0x41000, 1 * MiB + NC_PAGE);       /* locked for DMA */
    nc_vm_pin(&vm, 1 * MiB + NC_PAGE, false, 1);
    HT_EQ_U32(nc_vm_settle(&vm, 1 * MiB + NC_PAGE), 1 * MiB + NC_PAGE);
    /* mapped, but no longer at the address its reverse map names */
    vpage(&vm, 0x42000, 1 * MiB + 2 * NC_PAGE);
    HT_CHECK(nc_vm_unmap(&vm, 0x42000, NC_PAGE));
    HT_EQ_U32(nc_vm_settle(&vm, 1 * MiB + 2 * NC_PAGE), 1 * MiB + 2 * NC_PAGE);
    /* the kernel's own (no virtual page: reached through the window) */
    HT_CHECK(nc_vm_claim_phys(&vm, 1 * MiB + 3 * NC_PAGE, NC_PAGE));
    HT_EQ_U32(nc_vm_settle(&vm, 1 * MiB + 3 * NC_PAGE), 1 * MiB + 3 * NC_PAGE);
    /* a free page, and an address past RAM */
    HT_EQ_U32(nc_vm_settle(&vm, 1 * MiB + 4 * NC_PAGE), 1 * MiB + 4 * NC_PAGE);
    HT_EQ_U32(nc_vm_settle(&vm, RAM + 0x10), RAM + 0x10);
    HT_CHECK(marked(&vm, 0x40000));
    HT_CHECK(marked(&vm, 0x41000));
    vm_down(&vm);
}

/* The boot as NFL 2K5's went: what never moves at the top, the image's
 * virtual pages under it with a gap, one image page locked and its address
 * asked (pinned for good), then the image's memory freed: is what is free
 * under the top reserve one piece, for a heap of all of it? */
static unsigned boot(bool settle, uint32_t *largest, uint32_t *free_below)
{
    NcVm vm;
    if (!vm_up(&vm)) {
        ht_failures++;
        return 0;
    }
    HT_CHECK(nc_vm_claim_phys(&vm, 6 * MiB, BELOW - 6 * MiB));        /* never moves */
    const uint32_t image = 0x10000, first = 4 * MiB, pages = 256;     /* 1 MiB of image at [4, 5) MiB */
    for (uint32_t i = 0; i < pages; i++) {
        vpage(&vm, image + i * NC_PAGE, first + i * NC_PAGE);
    }
    const uint32_t va = image + 100 * NC_PAGE;                         /* a stream packet's page */
    uint32_t pa = nc_vm_phys(&vm, va);
    if (settle) {
        pa = nc_vm_settle(&vm, pa);
    }
    nc_vm_pin(&vm, pa, false, 1);                                      /* MmLockUnlockBufferPages */
    nc_vm_pin(&vm, pa, true, 0);                                       /* MmGetPhysicalAddress */
    HT_CHECK(marked(&vm, va));
    for (uint32_t i = 0; i < pages; i++) {                             /* the image's other pages go */
        const uint32_t v = image + i * NC_PAGE;
        if (v != va) {
            const uint32_t p = nc_vm_phys(&vm, v);
            HT_CHECK(nc_vm_unmap(&vm, v, NC_PAGE));
            nc_vm_free_phys(&vm, p, NC_PAGE);
        }
    }
    const unsigned runs = free_runs(&vm, 0, BELOW, largest);
    *free_below = 0;
    for (uint32_t p = 0; p < BELOW / NC_PAGE; p++) {
        *free_below += !vm.page_used[p];
    }
    /* the heap: all of it in one piece, as the game asks */
    const uint32_t heap = nc_vm_alloc_phys(&vm, *free_below * NC_PAGE, 0, BELOW);
    HT_CHECK((heap != UINT32_MAX) == (*largest == *free_below));
    vm_down(&vm);
    return runs;
}

static void test_free_memory_stays_in_one_piece_for_the_heap(void)
{
    uint32_t largest, free_below;
    HT_EQ_INT(boot(true, &largest, &free_below), 1);
    HT_EQ_INT(largest, free_below);
    /* without the fix, the same boot splits it (the device's 1.2 MiB short) */
    HT_EQ_INT(boot(false, &largest, &free_below), 2);
    HT_CHECK(largest < free_below);
}

int main(void)
{
    HT_RUN(test_a_page_moves_to_the_highest_free_page_above_it);
    HT_RUN(test_below_the_top_reserve_first_then_in_it);
    HT_RUN(test_only_upwards);
    HT_RUN(test_pages_that_cannot_move_stay);
    HT_RUN(test_free_memory_stays_in_one_piece_for_the_heap);
    HT_DONE();
}
