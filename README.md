# RetroDX

**Original Xbox games with a second screen, on dual-screen Android handhelds.** Part of the [RetroDS](https://github.com/iosue-iulianus/retro-ds) family: RetroDS can install it, set it up and start its games from its own game list.

**Based on [hakuX](https://github.com/rfandango/hakuX)**, the original Xbox emulator for Android by rfandango: RetroDX is an unofficial fork that adds the second screen.

The game runs on the top screen as hakuX runs it. The bottom touch screen shows what the game would have put on a second screen if it had one, drawn live from your disc and the running game.

Currently, **ESPN NFL 2K5 (USA)** is the only game with second-screen support. Other Xbox games run normally on one screen just as in standard hakuX.

Built for and tested on the **Retroid Pocket Duo**. Other dual-screen Android handhelds should work but haven't been tried yet (see [Devices](#devices)).

<p align="center">
  <img src="https://github.com/iosue-iulianus/hakux-ds/releases/download/dev-1/defense-formation.jpg" width="32%" alt="Defense: the 4-3 formation drawn on the stadium's own turf, the offense's package under the title">
  <img src="https://github.com/iosue-iulianus/hakux-ds/releases/download/dev-1/defense-plays.jpg" width="32%" alt="Defense: the game's play art for three coverages, the offense's package under the title">
  <img src="https://github.com/iosue-iulianus/hakux-ds/releases/download/dev-1/defense-adjustments.jpg" width="32%" alt="Defense at the line: the called play and the line, linebacker and secondary shifts">
  <br><sub>Defense: formation, plays, adjustments at the line</sub>
</p>
<p align="center">
  <img src="https://github.com/iosue-iulianus/hakux-ds/releases/download/dev-1/offense-formation.jpg" width="32%" alt="Offense: the Triple formation on the stadium's turf, on the ball's hash">
  <img src="https://github.com/iosue-iulianus/hakux-ds/releases/download/dev-1/offense-plays.jpg" width="32%" alt="Offense: the game's play art for three plays, each with its key player">
  <img src="https://github.com/iosue-iulianus/hakux-ds/releases/download/dev-1/offense-hot-routes.jpg" width="32%" alt="Offense at the line: a hot route drawn in yellow on the called play's art">
  <br><sub>Offense: formation, plays, a hot route at the line</sub>
</p>

## NFL 2K5

**The top screen stays clean.** While you call a play, the play-call panel is stripped off the top screen completely: the 3D field view fills the screen and the score bar stays put.

**The bottom screen is your live playbook and pre-snap sheet,** built from the game's own art and memory as you play:

- **Formations and packages** drawn large on the current stadium's turf (yard numbers, midfield logo, and end zones), aligned to the ball's hash, with every player on the field shown in place with their jersey number.
- **Play cards** using the game's own play art cut straight from its frame, with routes, blocks, zones, blitzes, and each play's key player.
- **Offensive personnel on defense:** shows the offense's package name and TE / RB / WR counts under the title so you never call a defense blind.
- **Pre-snap at the line:** your called play stays on the bottom screen. On offense, tap a receiver and pick a route (or drag from the receiver in the direction you want) to draw a hot route in yellow, flip the play or its routes, or tap **Audible** to see your three audibles as cards. On defense, tap to shift the D-line, linebackers, or secondary.
- **Controller-only inputs:** every tap is translated into normal Xbox button presses. RetroDX reads guest memory but never writes to it, and your physical controls keep working as usual.

No game assets are included in the app: all play art, fonts, button sprites, and stadium field textures are read from your own disc image at runtime.

## Devices

| Device | Screens | Status |
|---|---|---|
| Retroid Pocket Duo | top 1920x1080, bottom 1280x960 | Tested |
| AYN Thor | top 1920x1080, bottom 1240x1080 | Not tested on hardware (layout verified at this size on PC) |
| Other dual-screen Android handhelds | | Not tested |

The game runs on the main display and the second screen opens automatically on the secondary display. On single-screen devices, RetroDX behaves like standard hakuX.

On a device other than the Duo? Please share how it goes, good or bad, in an [issue](https://github.com/iosue-iulianus/hakux-ds/issues); AYN Thor reports go in [#11](https://github.com/iosue-iulianus/hakux-ds/issues/11).

## Getting it

Download the APK from the [latest dev release](https://github.com/iosue-iulianus/hakux-ds/releases). Dev releases are test builds: expect rough edges. Found a bug, or have an idea? Please [open an issue](https://github.com/iosue-iulianus/hakux-ds/issues) (screenshots of both screens help).

Newer builds between releases come from GitHub Actions on every push to the `ds` branch: open the [latest successful run](https://github.com/iosue-iulianus/hakux-ds/actions/workflows/ds-android.yml?query=branch%3Ads+is%3Asuccess) and download the APK under **Artifacts** (GitHub requires a login to download Actions artifacts, and each run's APK is kept for 14 days). The `-release-apk` artifact is the same app as the dev releases; the `-debug-apk` one is "RetroDX Debug", a separate app for testing.

It installs **beside** the release version of hakuX as a separate app ("RetroDX"), with its own settings and saves, so your existing hakuX install is untouched. Its first start asks for your games folder, then the graphics driver: on the Retroid Pocket Duo it offers to download the Turnip driver made for it (from [its own release page](https://github.com/sherft2607/turnip-adreno722-duo/releases/tag/5.1), checked against the release's SHA-256; RetroDX doesn't include it), or you can choose a driver file or keep the system driver. Settings, GPU driver changes it later.

**Coming from hakuX DS?** RetroDX is a new app beside it, with nothing carried over: install RetroDX, set it up, then remove hakuX DS.

You need:

- An arm64 Android device with Vulkan (same requirements as hakuX).
- Your own image (ISO or XISO) of **ESPN NFL 2K5 (USA)**, dumped from a disc you own.

No BIOS, MCPX ROM, or hard disk image is needed. RetroDX does not include any copyrighted Xbox software or game data.

## How it works

- **Split straight from the GPU:** NFL 2K5 builds each frame in GPU command buffers with its 2D play-call panel drawn last. RetroDX detects where that overlay starts, keeps the clean 3D frame from just before it for the top screen, and copies the panel, play cards, and player markers for the bottom screen.
- **Read-only memory:** the active screen, formations, plays, ball position, and on-field players are read from guest RAM every frame and never written.
- **Live disc art:** fonts, button sprites, and stadium textures (turf, yard numbers, midfield logo, end zones) are decoded directly from your disc image.

The second screen's rules, measured memory layout, and retired approaches are documented in [ds/docs/nfl2k5.md](ds/docs/nfl2k5.md).

### Upstream fix along the way

NFL 2K5 requests one contiguous block of all free Xbox memory at boot. hakuX could leave a pinned page in the middle of that region, causing the game to hang for ~10 seconds at boot and crash when loading a match on devices like the Duo. RetroDX moves the page out of the way before pinning it; the fix has been submitted upstream as [hakuX#50](https://github.com/rfandango/hakuX/pull/50).

## Thanks

- [rfandango](https://github.com/rfandango) for [hakuX](https://github.com/rfandango/hakuX), which does all the heavy lifting, and the [xemu](https://github.com/xemu-project/xemu) and [FEX](https://github.com/FEX-Emu/FEX) teams whose work it builds on.
- [cruuz](https://github.com/cruuz)'s [2K Football Mod Tools](https://github.com/cruuz/2k-football-mod-tools) (MIT), whose documentation on the game's file and texture formats guided RetroDX's readers, along with its widescreen patch.
- [BAD-AL](https://github.com/BAD-AL)'s [NFL2K5Tool](https://github.com/BAD-AL/NFL2K5Tool), used as reference documentation for the game's data structures.
- [portare-ch](https://github.com/portare-ch)'s [hakuX-lr](https://github.com/portare-ch/hakuX-lr), used to inspect the game's memory on PC.

## hakuX is free, and so is RetroDX

RetroDX is free, and always will be. If you paid for it in any way, you were scammed: ask for a refund wherever you paid.

hakuX itself is free too. Its only official download is [hakuX's GitHub releases](https://github.com/rfandango/hakuX/releases).

## Building

- App and core build: [android/README.md](android/README.md)
- Dual-screen architecture, tests, and device loop: [CLAUDE.md](CLAUDE.md)

## License

RetroDX, like hakuX, is free software under the GNU General Public License, version 3 or later ([COPYING](COPYING)): anyone who distributes it, or a work based on it, must make the complete source available under the same license. Code ported from xemu (the MCPX APU) and third-party components keep their own licenses, listed in [LICENSE](LICENSE) and [licenses/](licenses/).

## Notes

RetroDX is not affiliated with Microsoft, 2K, Visual Concepts, ESPN, the NFL, or rfandango's hakuX. ESPN NFL 2K5 is a trademark of its respective owners and is named here solely to identify compatibility.