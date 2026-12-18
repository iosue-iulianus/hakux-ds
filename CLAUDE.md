# RetroDX: notes for Claude sessions

RetroDX (hakuX DS until #77, Dec 2026; its repository hakux-ds until #95,
the old name redirecting) is a fork of the hakuX Xbox emulator for Android
that gives original Xbox games a second screen on dual-screen handhelds. It
is built for the **Retroid Pocket Duo** (Android 16): top screen 1920x1080
(16:9), bottom screen 1280x960 (4:3, touch), both at 120 Hz. The first game is
**NFL 2K5 (USA)**: the game stays on the top screen and its play calling
moves to the bottom one.

The owner decides what gets built and tests on the device. Nothing counts
as working until it has run on the Duo.

Read first: this file, then `ds/docs/nfl2k5.md` (the game's rules, its
measured addresses and the approaches already tried and retired). The
root `HANDOFF.md` is upstream hakuX's archived handoff, not this fork's.
How another app (RetroDS) sets RetroDX up, starts a game in it and opens
its Settings, the handoff's format and version: `ds/docs/handoff.md` (`ds/handoff/`).
RetroDX's own pieces beside upstream's: the per-device table
(`ds/devices/RecommendedSettings.kt`, #84: each known device by its
`Build.MODEL`, its recommended driver and render scale, the scale an install
has until the player chooses one, #82), the recommended graphics driver
(`ds/drivers/RecommendedDriver.kt`: one release per device, pinned to its
size and SHA-256, downloaded from its own page, never bundled), the first
start's driver step (`ds/ui/DriverSetupScreen.kt`), RetroDX's own Settings
in RetroDS's look (`ds/settings/`, #89: `ds/docs/settings.md`; the same
screen from the gear and from RetroDS), upstream's strings
that name the app with RetroDX's name (`android/app/src/ds/res`, over
upstream's untouched `strings.xml`), and the launcher icon
(`ds/tools/retrodx_icon.py`, from the owner's RetroDX logo).

**Open work is the fork's GitHub issues** (`gh issue list -R
iosue-iulianus/retrodx`); the `next` label marks the owner's current
pick. A machine may also hold local-only notes beside the repository (a
parent `CLAUDE.md` with the owner's decisions, `FINDINGS.md` with the
evidence): where present their rules hold too. Nothing keeps the state
by hand: read it from git, the issues and the releases.

## Architecture (four layers)

1. **`hw/xbox/hle/`: the GPU split.** `ds_split.h` is the interface;
   `pb/pbdraw.c` (the push buffer decoder) finds each frame's 2D overlay,
   keeps the frame before it for the top screen and records the play
   cards' window clips (`hle_ds_cells`) and button markers
   (`hle_ds_marks`); `vk/back.c` (its DS section) copies the panel's
   rectangle for the bottom screen (`hle_ds_panel`, `hle_ds_field`).
2. **`native/ds/`: the bridge.** `ds.c` binds the booted VM, reads guest
   RAM read only and plays queued presses into player 1's pad (host
   tested, `tests/hle/test_ds.c`);
   `ds_frame.c` tells the overlay's start from the push buffer's jumps
   (pure, host tested); `ds_jni.c` is the JNI surface.
3. **`android/app/src/main/java/com/rfandango/haku_x/ds/`: the Android
   side.** `DsNative` (JNI), `DualScreen` (the Presentation on the second
   display), `PagePresentation` (the page's window, its polling loops and
   the split's panel), `nfl2k5/PageFlow` (what the page shows from one
   moment to the next: the side followed at the line, the hold between
   screens; pure, played through by the sequence tests), `Pad` (presses), `GameMemory` (typed reads by guest
   virtual address over the core's page table, or over a snapshot),
   `RamDump` and `SnapTape` (debug dumps and snapshot tapes).
4. **`.../ds/nfl2k5/`: the game.** `PlayCall` reads the play-call screens
   and the line from memory; `PlayCallPage` draws the page; `PlayArt`,
   `Framing`, `PageLayout`, `EndZones`, `PreSnap`, `Split` the parts;
   `GameData` and `GameArt` read the game's packed files and art from the
   player's own disc at run time.

## Build and test (host)

JDK 21 and the Android SDK (platform 36, build tools 36.1.0) are needed;
`android/local.properties` (gitignored) points at the SDK.

```sh
# Kotlin unit tests (synthetic data; also run by CI), about 2 min
cd android
./gradlew --no-daemon -Dorg.gradle.java.home="$JAVA_HOME" testDebugUnitTest

# Native C host tests (tests/hle: test_ds (the press queue, the RAM hook),
# test_ds_frame, test_vm_settle (the heap fix, on vm.c itself), test_pusher,
# ...), seconds;
# NC_DEPS from ds/ci/deps.sh (or an existing native deps folder); CI runs
# them before the core's build
cmake -S tests/hle -B build/hle -G Ninja -DNC_DEPS="$PWD/../deps"
ninja -C build/hle && ctest --test-dir build/hle --output-on-failure

# The regression suite on real snapshots (fixtures outside the repository,
# default ../ds-test-data/nfl2k5); --disc compares goldens; exit 1 on a
# failure, with the report's path
ds/tools/check-nfl2k5.sh --disc /path/to/disc.iso [--only ID,GLOB] [--update ID]
```

Snapshot tapes (a folder of `NNN.snap` each) play through `PageFlow` in
`SequencePlaybackTest` (synthetic tapes always; real ones with
`-Dds.sequences=DIR`, a folder of tape folders):

```sh
cd android && ./gradlew --no-daemon testDebugUnitTest --tests '*SequencePlaybackTest*' \
  -Dds.sequences=$PWD/../../ds-test-data/nfl2k5-sequences
```

Reverse engineering on snapshots (`ds/tools/snapdiff.py`, Python 3,
standard library only; reads HXSNAP1, HXSNAP2 and raw `.bin` dumps):

```sh
python3 ds/tools/snapdiff.py inspect FILE.snap     # the known structs, decoded beside raw bytes
python3 ds/tools/snapdiff.py diff --on A.snap --off B.snap C.snap [--unchanged] [--range S:E]
python3 ds/tools/snapdiff.py bits S1.snap S2.snap S3.snap
python3 ds/tools/snapdiff.py find --utf16 "I Pro" FILE.snap   # or --u8/--u16/--u32/--f32/--ascii
python3 ds/tools/snapdiff.py test                  # its self-test
```

The widescreen mod (`mods/53450030.1/widescreen`) is generated by
`ds/mods/nfl2k5_widescreen.py` from the player's own `default.xbe` and
cruuz's mod tools; `python3 ds/mods/nfl2k5_widescreen.py test` is its
self-test (a synthetic XBE, run by CI).

Before a pull request, `ds/tools/pr-check.sh [--disc ISO]` runs all of
the above that applies (the unit tests, the C host tests, every
self-test, no game data in the branch, the regression suite when the
fixtures and the disc are here) and prints the template's "Host:" line
with the counts.

The unit tests run Robolectric offline: its Android libraries (a jar for
SDK 35 and one for 36, 400 MB) are resolved by Gradle into
`android/app/build/robolectric` (`robolectricJars`), never downloaded at
test time, so their versions in `android/app/build.gradle.kts` follow
Robolectric's (a missing one fails at once: "Unable to locate
dependency"). Gradle reads Maven Central through Google's mirror first
(`android/settings.gradle.kts`): Maven Central rate-limits GitHub's
runners.

The unit tests run without game data (CI); the regression suite needs the
fixtures and is run by hand before an APK that changes reading, framing or
layout goes to the Duo. Its cases, fields and goldens:
`ds/docs/nfl2k5.md`, "The regression suite".

## The device loop

CI (`.github/workflows/ds-android.yml`) runs the C host tests,
`snapdiff.py test` and the widescreen generator's self-test, builds the core and the APKs (debug, RetroDX Debug, for checks; non-debug, RetroDX, for the pre-releases) on every push to
`ds` and every pull request into it (skipped in seconds for a change that can't affect the APK, `ds/ci/build-needed.sh`: documentation, templates, the checking workflows; the native core reused from a cache when nothing it is built from changed, `ds/ci/core-key.sh`, an exact match only), runs the unit tests and attaches the APKs as artifacts, both signed with the fork's debug key (its certificate's SHA-256 is
printed in the run's Signer step). `ds` is protected: changes reach it by
pull request only, merged with a merge commit once the checks `apk` and
`game-data` pass (`.github/workflows/checks.yml`, `ds/ci/no-game-data.sh`:
no game data in the pull request). A pull request's run is found with `gh
pr checks N`.

```sh
gh run list -R iosue-iulianus/retrodx -b ds --json databaseId,headSha
gh run watch ID --exit-status -R iosue-iulianus/retrodx
gh run download ID -R iosue-iulianus/retrodx -D apk/<sha>
adb connect <duo-ip>:5555           # wireless adb
adb install -r apk/<sha>/*.apk      # io.github.iosue_iulianus.retrodx.debug
```

Never uninstall, clear or install over the player's own hakuX
(`com.rfandango.haku_x`); check its `lastUpdateTime` is unchanged after an
install.

Debug switches (`adb shell setprop ...`; their names kept from hakuX DS):

- `debug.hakux.ds.off 1`: no second screen at all (the game as hakuX runs
  it), read when the game starts.
- `debug.hakux.ds.page off`: the page hidden, to measure the game without it.
- `debug.hakux.ds.split off`: the GPU split never turns on.
- `debug.hakux.ds.dump <name>` (a new value each time): all of guest RAM
  (physical, 64 MiB) to `files/ramdumps/<name>.bin` in the app's external
  files folder. Raw physical RAM: no page table, so not readable by
  `GameMemory`.
- `debug.hakux.ds.press STEPS[#tag]` (a new value each time; the tag
  only makes it new): presses player 1's buttons through the page's own
  queue, e.g. `DOWN,DOWN,A`, `RS_UP+B`, `START/30` (held 30 frames); at
  most 91 characters (a property's limit). Android's injected key events
  never reach the game. For checks without a hand on the controller.
- `debug.hakux.ds.dumpseq NAME[:COUNT[:FRAMES]]` (a new value each time):
  a snapshot tape, COUNT snapshots (default 10, at most 120) at least
  FRAMES game frames apart (default 30), to `files/ramdumps/NAME/NNN.snap`
  with `index.txt`. HXSNAP2: physical RAM with the page table, readable by
  guest address on the host (`GameMemory.snapshot`, `snapdiff.py`).
  `NAME:1` takes a single snapshot. About 64 MiB each.

Logs: `adb logcat -s hakuX-ds`. The Duo drops every line below error
level, so the fork logs at error. Screens: `adb exec-out screencap -d
<display-id> -p` (`dumpsys SurfaceFlinger --display-id` lists them).

## Releases and the updater

The fork's builds look for a newer release of the fork's own
(`ds/DsUpdates.kt`, hooked into hakuX's `data/Updates.kt`) each time the
app starts and from Settings, Updates. They never look at hakuX's
releases, which would install over the player's hakuX. Releases are
tagged `dev-<N>`, and each build carries its own N (`DS_RELEASE` in
`android/app/build.gradle.kts`). A release is offered when its N is
higher than the build's and it has an `.apk` asset. Pre-releases count;
drafts don't. The downloaded APK must have the installed app's package
and certificate, or it is refused.

To cut a release (only when the owner asks):

1. Raise `DS_RELEASE` to the new N in a pull request of its own (`ds:
   release dev-N`), merged: `val dsRelease = N` in
   `android/app/build.gradle.kts`, the one place that sets both
   `DS_RELEASE` and the version code, 100 + N (#94: RetroDS reads it,
   `ds/docs/handoff.md` HO-12). Builds at or after its merge commit carry N,
   so the release isn't offered to them.
2. Optionally a dry run: Actions, Release, Run workflow (the tag `dev-N`,
   the commit `ds`): the checks and the notes, nothing published.
3. Tag the merge commit `dev-N` and push the tag (`git tag dev-N SHA &&
   git push origin dev-N`). `.github/workflows/release.yml`
   (`ds/ci/release.sh`) checks that `DS_RELEASE` there is N, the commit is
   on `ds`, N is above every earlier release and `dev-N` isn't published;
   waits for CI's build of that commit and checks its non-debug APK is
   signed with the fork's key and is the fork's package
   (`io.github.iosue_iulianus.retrodx`, #59: the pre-releases carry the
   non-debug build, not RetroDX Debug); then publishes it as the
   pre-release `dev-N` (`retrodx-dev-N.apk`), its notes the pull
   requests merged since the last release (and, after hakuX DS's last,
   `dev-4`, the note to install RetroDX by hand once: a new package).
4. Keep earlier releases: the README's images are their assets.

RetroDX is a new package (`io.github.iosue_iulianus.retrodx`, #77), so
hakuX DS's builds (dev-4 and earlier) can't update to it: their players
install RetroDX's first release by hand, once, and its notes say so.

To try the update path on a device: put an older number in the debug
build's `files/debug_update_version` (`echo 0 > ...` with `run-as`), then
check from Settings. Remove the file after.

## Session rules

- **Rule first, then code, then tests.** A change to what a game's page
  shows starts in `ds/docs/<game>.md`, in the player's terms, with a rule
  id (`NFL-n`); then the code; then its tests.
- **Synthetic tests prove logic only.** Unit tests on `GuestRam` (memory
  built in the test) prove the code does what it says. They never prove
  that NFL 2K5's memory is laid out that way. A change to memory reading,
  framing or visual layout is checked against real snapshots and looked
  at, rendered, before an APK goes to the Duo.
- **Write down what was learned.** When a bug is fixed, record the
  verified offset or invariant in `ds/docs/nfl2k5.md`'s measured table;
  when an approach is tried and dropped, record it and why under its
  retired approaches. Unverified assumptions are marked `unverified`.
- **The game screen stays the game.** Everything new is on the second
  screen. Touch never writes to the game's memory: a tap becomes the
  game's own button presses. Reading memory is free.
- **The game's own look,** read from the player's disc at run time, never
  shipped: no game, league or team names or logos in anything shipped.
- **Never commit game data:** disc images, XBEs, RAM dumps (`.bin`),
  snapshots (`.snap`), savestates, decoded textures or fonts, screenshots
  of the game, goldens rendered with the game's art. Fixtures live outside
  the repository (see the regression suite). CI refuses a pull request that
  adds them (`ds/ci/no-game-data.sh`: the game's files by name or by their
  first bytes, images outside `ds/ci/game-data-allow.txt`, files over 2 MB);
  the project's own images go in the allowlist in the pull request adding
  them.
- **Pull requests:** work on an issue goes on its own branch
  (`<a few words>-issue-<N>`, topic first, e.g. `press-queue-issue-18`;
  branches made before Dec 8, 2026 keep `issue-<N>-<a few words>`) and
  reaches `ds` by a pull request, filled in from
  `.github/pull_request_template.md`: `Fixes #N` in the pull request,
  never in a commit message (it would close the issue the moment
  the commit reaches `ds`), how it was tested on the host and on the Duo.
  Merged with a merge commit, not a squash: branches may build on each
  other's commits. `ds` is protected: pull requests only, the checks `apk`
  and `game-data` passing, merge commits only, for everyone (the owner can
  lift it for a moment).
- **Style:** readable over clever; small commits, one idea each; no em
  dashes in docs, comments or commit messages; numbers tagged **host** or
  **device** (where they were measured).
