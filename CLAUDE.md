# hakuX DS: notes for Claude sessions

hakuX DS is a fork of the hakuX Xbox emulator for Android that gives
original Xbox games a second screen on dual-screen handhelds. It is built
for the **Retroid Pocket Duo** (Android 16): top screen 1920x1080 (16:9),
bottom screen 1280x960 (4:3, touch), both at 120 Hz. The first game is
**NFL 2K5 (USA)**: the game stays on the top screen and its play calling
moves to the bottom one.

The owner decides what gets built and tests on the device. Nothing counts
as working until it has run on the Duo.

Read first: this file, then `ds/docs/nfl2k5.md` (the game's rules, its
measured addresses and the approaches already tried and retired). The
root `HANDOFF.md` is upstream hakuX's archived handoff, not this fork's.

**Open work is the fork's GitHub issues** (`gh issue list -R
iosue-iulianus/hakux-ds`); the `next` label marks the owner's current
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
   RAM read only and plays queued presses into player 1's pad;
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

# Native C host tests (tests/hle: test_ds_frame, test_pusher, ...), seconds;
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

The unit tests run without game data (CI); the regression suite needs the
fixtures and is run by hand before an APK that changes reading, framing or
layout goes to the Duo. Its cases, fields and goldens:
`ds/docs/nfl2k5.md`, "The regression suite".

## The device loop

CI (`.github/workflows/ds-android.yml`) runs the C host tests and
`snapdiff.py test`, builds the core and the debug APK on every push to
`ds`, runs the unit tests and attaches the APK as an artifact, signed with the fork's debug key (its certificate's SHA-256 is
printed in the run's Signer step). Pushes need the owner's OK.

```sh
gh run list -R iosue-iulianus/hakux-ds -b ds --json databaseId,headSha
gh run watch ID --exit-status -R iosue-iulianus/hakux-ds
gh run download ID -R iosue-iulianus/hakux-ds -D apk/<sha>
adb connect <duo-ip>:5555           # wireless adb
adb install -r apk/<sha>/*.apk      # io.github.iosue_iulianus.hakux.ds.debug
```

Never uninstall, clear or install over the player's own hakuX
(`com.rfandango.haku_x`); check its `lastUpdateTime` is unchanged after an
install.

Debug switches (`adb shell setprop ...`):

- `debug.hakux.ds.off 1`: no second screen at all (the game as hakuX runs
  it), read when the game starts.
- `debug.hakux.ds.page off`: the page hidden, to measure the game without it.
- `debug.hakux.ds.split off`: the GPU split never turns on.
- `debug.hakux.ds.dump <name>` (a new value each time): all of guest RAM
  (physical, 64 MiB) to `files/ramdumps/<name>.bin` in the app's external
  files folder. Raw physical RAM: no page table, so not readable by
  `GameMemory`.
- `debug.hakux.ds.dumpseq NAME[:COUNT[:FRAMES]]` (a new value each time):
  a snapshot tape, COUNT snapshots (default 10, at most 120) at least
  FRAMES game frames apart (default 30), to `files/ramdumps/NAME/NNN.snap`
  with `index.txt`. HXSNAP2: physical RAM with the page table, readable by
  guest address on the host (`GameMemory.snapshot`, `snapdiff.py`).
  `NAME:1` takes a single snapshot. About 64 MiB each.

Logs: `adb logcat -s hakuX-ds`. The Duo drops every line below error
level, so the fork logs at error. Screens: `adb exec-out screencap -d
<display-id> -p` (`dumpsys SurfaceFlinger --display-id` lists them).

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
  the repository (see the regression suite).
- **Style:** readable over clever; small commits, one idea each; no em
  dashes in docs, comments or commit messages; numbers tagged **host** or
  **device** (where they were measured).
