# Set up and started by another app: the handoff (version 1)

How another app (RetroDS, iosue-iulianus/retro-ds#128) gives RetroDX
its setup, starts a game in it (#75) and opens its Settings (#88). The other app never edits
RetroDX's files: it asks, RetroDX applies and answers. A change to the
format starts here (the rules HO-n), then the code (`ds/handoff/`), then
its tests (`android/app/src/test/.../ds/handoff/`).

## Why intents, not a shared file

- RetroDX reads storage only through Android's Storage Access Framework
  (folders the player allowed in the system's folder picker), as upstream
  hakuX does; it has no All files access. A file the other app writes in
  shared storage is unreadable to it until the player allows its folder.
- The other app can't write RetroDX's own folders: `Android/data` is
  closed to other apps since Android 11, even with All files access.
- An intent carries a read grant for the driver package (a `content://`
  URI), can show the one system prompt the games folder needs, and
  returns a result: what was applied, or what's missing.

## The package and its version

- **HO-1** The app's package: `io.github.iosue_iulianus.retrodx` (its
  debug builds `io.github.iosue_iulianus.retrodx.debug`, the one the
  owner's Duo runs for checks). The other app declares it in its manifest
  (`<queries><package android:name="..."/></queries>`) so Android lets it
  see RetroDX (Android 11 and later), and finds RetroDX by its package
  name only, never by the app's name. The app was hakuX DS
  (`io.github.iosue_iulianus.hakux.ds`) until #77 (the owner, Dec 13,
  2026), which changed the prefix once, before 1.0 and before RetroDS
  called it: the package, the actions and the meta-data took the
  `io.github.iosue_iulianus.retrodx` prefix; the extras and the handoff's
  version (1) stayed. hakuX DS is another app to the other app: it never
  answers RetroDX's names. The names' prefix is the same in the debug
  build: only its package adds `.debug`.
- **HO-2** The handoff's version, an integer, readable without starting
  RetroDX: the application's meta-data
  `io.github.iosue_iulianus.retrodx.HANDOFF_VERSION`
  (`getApplicationInfo(pkg, GET_META_DATA).metaData.getInt(...)`).
  Absent: not RetroDX's, or not installed (every RetroDX build has the
  handoff; hakuX DS, the app before it, is another package): the other
  app offers to install RetroDX. Lower than the version it needs: the same.
  Every result (HO-6) carries it too. This document is version **1**.
  A version adds extras or answers; one that changes what an existing
  extra means is a new version, and RetroDX keeps answering the old ones.
- **HO-12** Which RetroDX release is installed, readable without starting
  it (#94): the package's version code is 100 + N for the release
  `dev-N` (`dev-7`: 107; `PackageInfo.longVersionCode`), so the other app
  compares it with the newest release on RetroDX's releases page (its tag's
  N, its asset `retrodx-dev-N.apk`) and offers the update when that N is
  higher. Every release is higher than the last and than every build
  before the rule (version code 9, dev-6 and earlier), so Android installs
  it over them with the player's data kept. The debug build (`.debug`)
  carries the same code. A move from `dev-N` tags to version tags
  (`vX.Y.Z`) gets its own rule here first, so the other app follows it.

## The setup

- **HO-3** The request: an activity intent, action
  `io.github.iosue_iulianus.retrodx.action.SETUP`, its package set to
  RetroDX's (`setPackage`), started for a result
  (`startActivityForResult` or `registerForActivityResult`). Extras, every
  one but the version optional (absent: that setting stays as it is):

  | Extra | Type | Meaning |
  |---|---|---|
  | `handoff_version` | int | the version the request is written for (1; absent, read as 1) |
  | `games_folder` | String | the Xbox games folder, an absolute path (`/storage/emulated/0/ROMs/xbox`, an SD card's `/storage/ABCD-1234/...`) |
  | `games_folder_uri` | Uri (Parcelable) | instead of the path: a folder tree URI (`content://com.android.externalstorage.documents/tree/...`) the other app holds a persistable grant for, passed with `FLAG_GRANT_READ_URI_PERMISSION`, `FLAG_GRANT_PERSISTABLE_URI_PERMISSION` and `FLAG_GRANT_PREFIX_URI_PERMISSION`. For an app that uses the folder picker itself; RetroDS reads paths, so it sends `games_folder` |
  | `driver` | String | `system`: the phone's own Vulkan driver; `package`: the driver package in the intent's data (HO-5) |
  | `render_scale` | int | the HLE GPU's render scale, 1 to 4 (HO-10) |
  | `show_fps` | boolean | Show FPS, the frame counter over the game (HO-13) |

  A request with neither the folder nor the driver changes nothing and
  answers with RetroDX's state as it is: the other app's way to ask
  whether RetroDX is set up.
- **HO-4** The games folder: RetroDX reads it through a folder grant.
  When it already holds one for that folder (or a folder above it), it is
  applied at once. Otherwise RetroDX opens Android's folder picker on
  that folder, with a line saying what to tap: the player taps "Use this
  folder", then "Allow" (two taps, Android's own, once). A different
  folder the player picks there is the one used. The folder joins
  RetroDX's games folders (Settings, Games folders) if it isn't one
  already; folders it had stay. Declined, or a path on no storage the
  picker can open (not under `/storage/`): reported missing (HO-6).
- **HO-5** The graphics driver: with `driver` `package`, the intent's data
  is an adrenotools driver package (a ZIP with `meta.json` and the
  library it names, as Turnip's releases are), a `content://` URI the
  other app serves (its `FileProvider`), with
  `FLAG_GRANT_READ_URI_PERMISSION`. It goes through RetroDX's own driver
  path, as a package added in Settings, GPU driver
  (`GpuDriverHelper.addDriver`): checked (the `meta.json`, its library,
  the Android version it needs), stored under the provider's display name
  (the same name again replaces it: an update), and put in use; the
  game loads it at its next start. With `system`: the phone's driver in
  use (packages stored stay). A phone whose GPU can't load a custom
  driver (not Qualcomm's or Mali) refuses the package (`unsupported_gpu`)
  and keeps its driver.
- **HO-6** The answer: `RESULT_OK` with these extras (`RESULT_CANCELED`
  only when the activity couldn't answer at all):

  | Extra | Type | Meaning |
  |---|---|---|
  | `handoff_version` | int | RetroDX's version (HO-2) |
  | `status` | String | `applied` (all asked for is in place), `incomplete` (see `missing`), `unsupported_version` (the request's version is newer than RetroDX's: nothing applied, offer the update) |
  | `missing` | String[] | what isn't in place: `games_folder` (no folder RetroDX can read), `driver` (the package wasn't applied: `driver_error` says why), `render_scale` (refused: `render_scale_error` says why), `show_fps` (refused: `show_fps_error` says why) |
  | `driver_error` | String | `unreadable`, `not_a_driver`, `no_library`, `api` (needs a newer Android), `unpack`, `unsupported_gpu`, `no_package` (`package` without data), `unknown_choice` (`driver` neither `system` nor `package`) |
  | `render_scale_error` | String | `not_an_int` (`render_scale` given as another type: a String, a long), `out_of_range` (an int outside 1 to 4) |
  | `show_fps_error` | String | `not_a_boolean` (`show_fps` given as another type: a String `"true"`, an int) |
  | `games_folder` | String | the folder asked for (or the one the player picked instead), now readable, as a path (absent when none) |
  | `driver` | String | the driver in use now: `system`, or the package's name (its `meta.json` name) |
  | `render_scale` | int | the render scale in use now, 1 to 4 (absent with `unsupported_version`) |
  | `show_fps` | boolean | Show FPS as it is now (absent with `unsupported_version`) |

  `missing` lists `games_folder` whenever RetroDX has no readable games
  folder at all, asked for or not: a game can't start without one.

  What a setup applied counts as done on RetroDX's own first start (#80):
  a folder RetroDX can read, a driver chosen (`system` or a package
  applied). A first start already open (the player opened RetroDX before
  the other app sent its setup) moves past those steps as soon as the
  setup applies, or when it next comes to the front; one opened after
  starts past them. The answer comes back to the other app either way:
  the setup's window is in the other app's task, never RetroDX's (checked
  with `ds/tools/handoff-caller`, #80).

- **HO-10** The render scale (#84, added in version 1: optional, so the
  version stays 1; a RetroDX from before it ignores the extra and its
  answer has no `render_scale`): `render_scale`, an **int** from 1 to 4,
  the HLE GPU's resolution scale (Settings, Graphics, Resolution scale:
  1x the game's own resolution, up to 4x). Put in use at once; the game
  reads it at its next start; the player can change it in Settings after,
  as ever. Anything else is refused, never guessed at: another type (a
  String `"3"`, a long: `putExtra("render_scale", 3)` with an int, `--ei`
  from a shell) is `not_an_int`, an int outside 1 to 4 `out_of_range`;
  the scale stays as it was, `missing` lists `render_scale` and
  `render_scale_error` says why. The rest of the request (the folder, the
  driver) is applied all the same. Without the extra, a player who never
  chose a scale has the device's recommended one (3x on the Retroid
  Pocket Duo and the AYN Thor, `ds/devices/RecommendedSettings.kt`, with
  the recommended driver; #82: a fresh install or one from before alike);
  other devices keep 1x.

- **HO-13** Show FPS (#96, added in version 1: optional, so the version
  stays 1; a RetroDX from before it ignores the extra and its answer has
  no `show_fps`, which the other app shows as unknown): `show_fps`, a
  **boolean**, RetroDX's Show FPS (Settings, the frame counter at the top
  left of the game). Put in use at once; the game reads it at its next
  start; the player can change it in Settings after, as ever. Anything
  else is refused, never guessed at: another type (a String `"true"`, an
  int `1`: `--es` or `--ei` from a shell, where `--ez` is the boolean) is
  `not_a_boolean`; the setting stays as it was, `missing` lists
  `show_fps` and `show_fps_error` says why. The rest of the request (the
  folder, the driver, the render scale) is applied all the same. Every
  answer but `unsupported_version` says the setting in use (`show_fps`),
  asked for or not. Without the extra it stays as it is (off on a fresh
  install, #87); with it, the player's own choice, on or off, whatever
  that default.

## Starting a game

- **HO-7** The launch: action
  `io.github.iosue_iulianus.retrodx.action.LAUNCH`, package RetroDX's,
  the disc image's path in the extra `rom` (`rom_path`, hakuX's own name,
  works too), or the image as the intent's data, a `content://` URI with
  `FLAG_GRANT_READ_URI_PERMISSION`. (`android.intent.action.VIEW` with a
  `content://` URI, the frontends' way, starts it as well. A `file://`
  URI in the data is refused by Android itself when it leaves an app:
  use the extra.) A path is read through the games folder that holds it
  (HO-4), as RetroDX can't read paths itself: an image outside every
  games folder RetroDX can read doesn't start (a message says so, and
  RetroDX's library, or its first setup, opens). A `content://` image
  the other app granted needs no games folder. The other app starts it on the main display
  (`ActivityOptions.setLaunchDisplayId(Display.DEFAULT_DISPLAY)`): the
  game draws there, and its second screen goes on the other display.
- **HO-8** The game starts at once, no library in between, its second
  screen up for the games that have one (NFL 2K5: the play-call page on
  the bottom screen). Closing it (the in-game menu's Exit) returns to the
  app that started it: the game runs in RetroDX's own task, over the
  other app's, and that task goes with the game.
- **HO-9** Launches don't answer (the game takes the screen); the other
  app checks RetroDX's state with a SETUP request (HO-3) before its
  first launch.

## Opening RetroDX's Settings

- **HO-11** RetroDX's own Settings (#88, added in version 1: optional,
  so the version stays 1): action
  `io.github.iosue_iulianus.retrodx.action.SETTINGS`, package RetroDX's
  (`setPackage`), no extras. It opens straight on Settings, never on the
  library and never on the first start's setup, even when that is still
  to do (it waits for RetroDX's own next start). Settings opens where the
  request was started (#97): on the display the other app started it on
  (RetroDS: the main display, `setLaunchDisplayId(Display.DEFAULT_DISPLAY)`),
  never moved to the second screen as RetroDX's own gear does
  (`ds/docs/settings.md`, #89): there it would sit under the other app's
  own second screen (a Presentation, above every app's windows), out of
  sight and without the pad (the Duo, Dec 14, 2026). Started from the
  other app's activity without `FLAG_ACTIVITY_NEW_TASK` (RetroDS's way),
  Settings opens inside that app's task, over it, as a game started there
  does (#87): it takes the pad, and Back on Settings' first page is a
  close inside that task, back to the app that asked with nothing of
  RetroDX's in between and no slide (a switch between two apps' tasks,
  Android slides whatever RetroDX asks). Started in a task of its own
  (`FLAG_ACTIVITY_NEW_TASK`: adb, other frontends), Settings opens in its
  own task, on that display, and Back brings the task it was asked from to
  the front again. No slide either way: the other app adds
  `FLAG_ACTIVITY_NO_ANIMATION`; the request's own activity has no window
  and goes without one either.
  Nothing is answered (a plain `startActivity`): what the player changes
  there is RetroDX's own, as ever, and the other app sees it in the next
  SETUP answer (HO-6). A RetroDX from before it has no such action: the
  other app checks that it resolves
  (`PackageManager.resolveActivity(intent, 0) != null`) before it offers
  the row, and opens RetroDX's library (`getLaunchIntentForPackage`)
  otherwise.

## For the other app (RetroDS's side)

```java
// the package (a debug build's adds ".debug"); the names' prefix stays the same for both
static final String RETRODX = "io.github.iosue_iulianus.retrodx";
static final String PREFIX = "io.github.iosue_iulianus.retrodx";

int handoffVersion(PackageManager pm) {   // 0: not installed or too old
    try {
        Bundle m = pm.getApplicationInfo(RETRODX, PackageManager.GET_META_DATA).metaData;
        return m == null ? 0 : m.getInt(PREFIX + ".HANDOFF_VERSION", 0);
    } catch (PackageManager.NameNotFoundException e) { return 0; }
}

// set up: the games folder, the driver package (RetroDS's FileProvider URI)
Intent setup = new Intent(PREFIX + ".action.SETUP").setPackage(RETRODX)
        .putExtra("handoff_version", 1)
        .putExtra("games_folder", "/storage/emulated/0/ROMs/xbox")
        .putExtra("driver", "package")
        .putExtra("render_scale", 3)          // optional (HO-10): an int, 1 to 4
        .putExtra("show_fps", true)           // optional (HO-13): a boolean
        .setDataAndType(driverUri, "application/zip")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
startActivityForResult(setup, REQUEST_RETRODX_SETUP);
// onActivityResult: data.getStringExtra("status"), getStringArrayExtra("missing"),
// getIntExtra("render_scale", 0) (the scale in use), getStringExtra("render_scale_error"),
// hasExtra("show_fps") ? getBooleanExtra("show_fps", false) : unknown, getStringExtra("show_fps_error")

// start a game
Intent play = new Intent(PREFIX + ".action.LAUNCH").setPackage(RETRODX)
        .putExtra("handoff_version", 1)
        .putExtra("rom", "/storage/emulated/0/ROMs/xbox/ESPN NFL 2K5 (USA).xiso.iso");
startActivity(play, ActivityOptions.makeBasic()
        .setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle());

// open RetroDX's own Settings (HO-11), where this RetroDX has it; else its library
Intent settings = new Intent(PREFIX + ".action.SETTINGS").setPackage(RETRODX);
Intent open = pm.resolveActivity(settings, 0) != null ? settings : pm.getLaunchIntentForPackage(RETRODX);
open.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);   // no NEW_TASK: Settings opens in this task, on this display
startActivity(open, ActivityOptions.makeCustomAnimation(this, 0, 0).toBundle());
```

## Tried on the Duo with adb

The same intents from a shell (`adb shell am start`): the setup with a
folder and the system driver, the setup with a driver package, a render
scale, Show FPS, a launch by path, and Settings. The shell can't grant another provider's URI (Dec 13,
2026, device: `--grant-read-uri-permission` on a Download's document was
refused), so the package is handed over from a folder RetroDX already
reads, its own games folder's document (the same driver path; copy the
ZIP there first, remove it after). The shell's `am start` adds `FLAG_ACTIVITY_NEW_TASK`, and its
results go nowhere: RetroDX logs every answer (`adb logcat -s hakuX-ds`,
the line `handoff:`).

```
PKG=io.github.iosue_iulianus.retrodx.debug
adb shell am start -a io.github.iosue_iulianus.retrodx.action.SETUP -p $PKG \
  --ei handoff_version 1 --es games_folder /storage/emulated/0/ROMs/xbox --es driver system
adb shell am start -a io.github.iosue_iulianus.retrodx.action.SETUP -p $PKG \
  --ei handoff_version 1 --ei render_scale 3
adb shell am start -a io.github.iosue_iulianus.retrodx.action.SETUP -p $PKG \
  --ei handoff_version 1 --ez show_fps true
adb shell am start -a io.github.iosue_iulianus.retrodx.action.SETUP -p $PKG \
  --ei handoff_version 1 --es driver package -t application/zip \
  -d "content://com.android.externalstorage.documents/tree/primary%3AROMs%2Fxbox/document/primary%3AROMs%2Fxbox%2FTurnip-Duo-v5.1.zip"
adb shell am start -a io.github.iosue_iulianus.retrodx.action.LAUNCH -p $PKG \
  --es rom "/storage/emulated/0/ROMs/xbox/ESPN NFL 2K5 (USA).xiso.iso"
adb shell am start -a io.github.iosue_iulianus.retrodx.action.SETTINGS -p $PKG
```
