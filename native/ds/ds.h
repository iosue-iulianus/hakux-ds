/*
 * hakuX DS: what the second screen needs from the core.
 *
 * - Guest RAM, read only: the second screen reads the game freely, from the
 *   VM's view of physical RAM that is never write protected (NcVm.phys), as
 *   the memory scanner does. Nothing here writes to the game.
 * - The player's button presses, queued: a tap on the second screen becomes
 *   presses of player 1's controller, each held down some of the game's
 *   frames and let go for some, as the player would press them. While a
 *   sequence plays, the player's own input is held back (the controller
 *   reads as idle but for the sequence's buttons).
 *
 * Hooks into hakuX: app/app_main.c binds the VM once the game has booted
 * (nc_ds_bind), dev/xid.c passes player 1's state through nc_ds_pad as the
 * game reads its controller.
 */
#ifndef NC_DS_H
#define NC_DS_H

#include <stdbool.h>
#include <stdint.h>

struct NcVm;
struct NcPadState;

/* One press: buttons (NC_PAD_*) and analog buttons (bit n: NcPadState
 * analog[n] fully pressed: A, B, X, Y, black, white, left and right
 * trigger) held for `down` of the game's frames, then nothing for `up`. */
typedef struct NcDsStep {
    uint16_t buttons;
    uint8_t analog;
    uint8_t down, up;
    /* the sticks, held fully while the step's buttons are: two bits each,
     * 1 positive, 2 negative (XInput's: x right, y up), from bit 0 the
     * right stick's x and y, then the left stick's */
    uint8_t sticks;
} NcDsStep;

#define NC_DS_QUEUE 64

/* The booted game's VM (app_main.c's core thread). */
void nc_ds_bind(struct NcVm *vm);
/* The VM, or NULL before the game has booted. */
const struct NcVm *nc_ds_vm(void);

/* Queue presses after any already queued; false (nothing queued) when they
 * don't fit. */
bool nc_ds_press(const NcDsStep *steps, unsigned n);
/* Presses still queued or playing. */
unsigned nc_ds_pending(void);
/* Player `player`'s controller state as the game is about to read it:
 * player 1's replaced while a sequence plays. */
void nc_ds_pad(unsigned player, struct NcPadState *p);

#endif
