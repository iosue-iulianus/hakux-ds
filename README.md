# hakuX DS

**Original Xbox games with a second screen, on dual-screen Android handhelds.**

hakuX DS is a fork of [hakuX](https://github.com/rfandango/hakuX), the
original Xbox emulator for Android. The game runs on the top screen as
hakuX runs it; the bottom screen, a touch screen, gets what the game would
have put on a second screen if it had one, in the game's own art.

The first game is **NFL 2K5** (USA): the game on the top screen, its play
calling on the bottom one.

Built for and tested on the **Retroid Pocket Duo**. Other dual-screen
Android handhelds should work but haven't been tried (see
[Devices](#devices)).

## NFL 2K5

**The top screen stays the game.** While you call a play, the play-call
panel is taken off it completely: the 3D view of the field is enlarged to
fill the screen and the score bar is kept.

**The bottom screen is the play calling,** drawn from the game's own art
and memory as you play:

- **Formations and packages** drawn large on the field of the stadium
  you're playing in (its turf, yard numbers, midfield logo and end zones),
  on the hash the ball is on, every player in the game's own spot with
  their jersey number.
- **Plays** in the game's own play art, cut out of the game's frame card
  by card, with the game's routes, blocks, zones and blitzes, and the key
  player of each play.
- **On defense,** the offense's personnel package (its name and its TE,
  RB and WR counts) under the title, so you never call blind.
- **At the line,** the called play stays on the bottom screen. On offense,
  tap a receiver and then a route, or drag from a receiver the way the
  route should go, for a hot route (drawn in yellow, the game's route style);
  flip the play or its routes; tap **Audible** for your three audibles as
  cards. On defense, the line's, linebackers' and backs' adjustments.
- **Tap to call.** A tap is turned into the game's own button presses, the
  same ones you'd press on the pad, so the game behaves exactly as it does
  with a controller. hakuX DS reads the game's memory; it never writes to
  it. The pad keeps working as usual.

Nothing of the game's is in the app: the art, the font and the field
textures are read from your own disc image when the game runs.

## Devices

| Device | Screens | Status |
|---|---|---|
| Retroid Pocket Duo | top 1920x1080, bottom 1280x960 | Tested |
| AYN Thor | top 1920x1080, bottom 1240x1080 | Not tried; the page lays itself out for the screen and has been checked at this size on a PC |
| Other dual-screen Android devices | | Not tried |

The game goes on the screen hakuX opens on; the play calling goes on the
other display Android offers. With one screen, hakuX DS plays like hakuX.

## Getting it

hakuX DS is built by GitHub Actions on every change to the `ds` branch:
open the [latest successful run](https://github.com/iosue-iulianus/hakux-ds/actions/workflows/ds-android.yml?query=branch%3Ads+is%3Asuccess)
and download its APK under **Artifacts** (a GitHub account is needed to
download, and each run's APK is kept for 14 days).

It installs **beside** hakuX, as its own app ("hakuX DS Debug"), with its
own settings and saves: your hakuX install isn't touched. You need:

- An arm64 Android device with Vulkan, as for hakuX.
- Your own image (ISO or XISO) of **NFL 2K5 (USA)**, dumped from a disc you
  own.

No BIOS, MCPX ROM or hard disk image is needed. hakuX DS doesn't include any
copyrighted Xbox software or game data.

## How it works

- **The second screen from the GPU.** The game builds each frame in its own
  buffers of GPU commands, with its 2D overlay (the play-call panel) last.
  hakuX DS finds where the overlay starts, keeps the frame from just before
  it for the top screen, and copies the panel, each play card and each
  player's marker for the bottom one.
- **The game's memory, read only.** Which screen is up, the formations, the
  plays, the ball's spot and the players come from the game's memory, read
  every frame, never written.
- **The game's art from your disc.** The play-call art, the font, the
  button sprites and the stadium's field textures are decoded from the
  game's own files on your disc image when it runs.

The rules for what the second screen shows, the game's measured memory
layout and the approaches tried and dropped are in
[ds/docs/nfl2k5.md](ds/docs/nfl2k5.md).

### A fix along the way

NFL 2K5 asks for one block of all the Xbox's free memory when it boots.
hakuX could leave one page pinned in the middle of it, so on some devices
(the Duo included) the game hung for about 10 seconds at start and crashed
loading a match. hakuX DS moves such a page out of the way before pinning
it; the fix has been offered to hakuX as
[hakuX#50](https://github.com/rfandango/hakuX/pull/50).

## Thanks

- [rfandango](https://github.com/rfandango) for
  [hakuX](https://github.com/rfandango/hakuX), which does all the heavy
  lifting, and the [xemu](https://github.com/xemu-project/xemu) and
  [FEX](https://github.com/FEX-Emu/FEX) teams whose work it builds on.
- [cruuz](https://github.com/cruuz)'s
  [2K Football Mod Tools](https://github.com/cruuz/2k-football-mod-tools)
  (MIT), whose notes on the game's file and texture formats guided hakuX
  DS's own readers, and its widescreen patch.
- [BAD-AL](https://github.com/BAD-AL)'s
  [NFL2K5Tool](https://github.com/BAD-AL/NFL2K5Tool), read as documentation
  of the game's data.
- [portare-ch](https://github.com/portare-ch)'s
  [hakuX-lr](https://github.com/portare-ch/hakuX-lr), on which the game's
  memory was studied on a PC.

## hakuX is free, and so is hakuX DS

hakuX DS is free, and always will be. If you paid for it in any way, you
were scammed: ask for a refund wherever you paid.

hakuX itself is free too. Its only official download is
[hakuX's GitHub releases](https://github.com/rfandango/hakuX/releases).

## Building

The app: [android/README.md](android/README.md). The fork's layers, its
tests and its device loop: [CLAUDE.md](CLAUDE.md).

## License

hakuX DS, like hakuX, is free software under the GNU General Public License,
version 3 or later ([COPYING](COPYING)): anyone who distributes it, or a work
based on it, must make the complete source available under the same license.
The code ported from xemu (the MCPX APU) and the third-party components keep
their own licenses, listed in [LICENSE](LICENSE) and
[licenses/](licenses/).

## Notes

hakuX DS is not affiliated with Microsoft, 2K, Visual Concepts, ESPN, the
NFL or rfandango's hakuX. NFL 2K5 is a trademark of its owners; it is named
here only to say which game hakuX DS supports.
