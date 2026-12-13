# Set up and started by another app: the handoff (version 1)

How another app (RetroDS, iosue-iulianus/retro-ds#128) gives hakuX DS
its setup and starts a game in it (#75). The other app never edits
hakuX DS's files: it asks, hakuX DS applies and answers. A change to the
format starts here (the rules HO-n), then the code (`ds/handoff/`), then
its tests (`android/app/src/test/.../ds/handoff/`).

## Why intents, not a shared file

- hakuX DS reads storage only through Android's Storage Access Framework
  (folders the player allowed in the system's folder picker), as upstream
  hakuX does; it has no All files access. A file the other app writes in
  shared storage is unreadable to it until the player allows its folder.
- The other app can't write hakuX DS's own folders: `Android/data` is
  closed to other apps since Android 11, even with All files access.
- An intent carries a read grant for the driver package (a `content://`
  URI), can show the one system prompt the games folder needs, and
  returns a result: what was applied, or what's missing.

## The package and its version

- **HO-1** The fork's package: `io.github.iosue_iulianus.hakux.ds` (its
  debug builds `io.github.iosue_iulianus.hakux.ds.debug`, the one the
  owner's Duo runs for checks). The other app declares it in its manifest
  (`<queries><package android:name="..."/></queries>`) so Android lets it
  see hakuX DS (Android 11 and later). The other app finds hakuX DS by
  its package name only, never by the app's name. The app becomes RetroDX
  in #77 (the owner, Dec 13, 2026), which changes the prefix once, before
  1.0: the package becomes `io.github.iosue_iulianus.retrodx`, and the
  actions and the meta-data below take the same new prefix
  (`io.github.iosue_iulianus.retrodx.action.SETUP`, ...); the handoff's
  version stays 1. The names here are the ones until #77 merges.
- **HO-2** The handoff's version, an integer, readable without starting
  hakuX DS: the application's meta-data
  `io.github.iosue_iulianus.hakux.ds.HANDOFF_VERSION`
  (`getApplicationInfo(pkg, GET_META_DATA).metaData.getInt(...)`).
  Absent: a hakuX DS from before the handoff (dev-4 and earlier): the
  other app offers the update. Lower than the version it needs: the same.
  Every result (HO-6) carries it too. This document is version **1**.
  A version adds extras or answers; one that changes what an existing
  extra means is a new version, and hakuX DS keeps answering the old ones.

## The setup

- **HO-3** The request: an activity intent, action
  `io.github.iosue_iulianus.hakux.ds.action.SETUP`, its package set to
  hakuX DS's (`setPackage`), started for a result
  (`startActivityForResult` or `registerForActivityResult`). Extras, every
  one but the version optional (absent: that setting stays as it is):

  | Extra | Type | Meaning |
  |---|---|---|
  | `handoff_version` | int | the version the request is written for (1; absent, read as 1) |
  | `games_folder` | String | the Xbox games folder, an absolute path (`/storage/emulated/0/ROMs/xbox`, an SD card's `/storage/ABCD-1234/...`) |
  | `games_folder_uri` | Uri (Parcelable) | instead of the path: a folder tree URI (`content://com.android.externalstorage.documents/tree/...`) the other app holds a persistable grant for, passed with `FLAG_GRANT_READ_URI_PERMISSION`, `FLAG_GRANT_PERSISTABLE_URI_PERMISSION` and `FLAG_GRANT_PREFIX_URI_PERMISSION`. For an app that uses the folder picker itself; RetroDS reads paths, so it sends `games_folder` |
  | `driver` | String | `system`: the phone's own Vulkan driver; `package`: the driver package in the intent's data (HO-5) |

  A request with neither the folder nor the driver changes nothing and
  answers with hakuX DS's state as it is: the other app's way to ask
  whether hakuX DS is set up.
- **HO-4** The games folder: hakuX DS reads it through a folder grant.
  When it already holds one for that folder (or a folder above it), it is
  applied at once. Otherwise hakuX DS opens Android's folder picker on
  that folder, with a line saying what to tap: the player taps "Use this
  folder", then "Allow" (two taps, Android's own, once). A different
  folder the player picks there is the one used. The folder joins
  hakuX DS's games folders (Settings, Games folders) if it isn't one
  already; folders it had stay. Declined, or a path on no storage the
  picker can open (not under `/storage/`): reported missing (HO-6).
- **HO-5** The graphics driver: with `driver` `package`, the intent's data
  is an adrenotools driver package (a ZIP with `meta.json` and the
  library it names, as Turnip's releases are), a `content://` URI the
  other app serves (its `FileProvider`), with
  `FLAG_GRANT_READ_URI_PERMISSION`. It goes through hakuX DS's own driver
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
  | `handoff_version` | int | hakuX DS's version (HO-2) |
  | `status` | String | `applied` (all asked for is in place), `incomplete` (see `missing`), `unsupported_version` (the request's version is newer than hakuX DS's: nothing applied, offer the update) |
  | `missing` | String[] | what isn't in place: `games_folder` (no folder hakuX DS can read), `driver` (the package wasn't applied: `driver_error` says why) |
  | `driver_error` | String | `unreadable`, `not_a_driver`, `no_library`, `api` (needs a newer Android), `unpack`, `unsupported_gpu`, `no_package` (`package` without data), `unknown_choice` (`driver` neither `system` nor `package`) |
  | `games_folder` | String | the folder asked for (or the one the player picked instead), now readable, as a path (absent when none) |
  | `driver` | String | the driver in use now: `system`, or the package's name (its `meta.json` name) |

  `missing` lists `games_folder` whenever hakuX DS has no readable games
  folder at all, asked for or not: a game can't start without one.

## Starting a game

- **HO-7** The launch: action
  `io.github.iosue_iulianus.hakux.ds.action.LAUNCH`, package hakuX DS's,
  the disc image's path in the extra `rom` (`rom_path`, hakuX's own name,
  works too), or the image as the intent's data, a `content://` URI with
  `FLAG_GRANT_READ_URI_PERMISSION`. (`android.intent.action.VIEW` with a
  `content://` URI, the frontends' way, starts it as well. A `file://`
  URI in the data is refused by Android itself when it leaves an app:
  use the extra.) A path is read through the games folder that holds it
  (HO-4), as hakuX DS can't read paths itself: an image outside every
  games folder hakuX DS can read doesn't start (a message says so, and
  hakuX DS's library, or its first setup, opens). A `content://` image
  the other app granted needs no games folder. The other app starts it on the main display
  (`ActivityOptions.setLaunchDisplayId(Display.DEFAULT_DISPLAY)`): the
  game draws there, and its second screen goes on the other display.
- **HO-8** The game starts at once, no library in between, its second
  screen up for the games that have one (NFL 2K5: the play-call page on
  the bottom screen). Closing it (the in-game menu's Exit) returns to the
  app that started it: the game runs in hakuX DS's own task, over the
  other app's, and that task goes with the game.
- **HO-9** Launches don't answer (the game takes the screen); the other
  app checks hakuX DS's state with a SETUP request (HO-3) before its
  first launch.

## For the other app (RetroDS's side)

```java
static final String HAKUX = "io.github.iosue_iulianus.hakux.ds";

int handoffVersion(PackageManager pm) {   // 0: not installed or too old
    try {
        Bundle m = pm.getApplicationInfo(HAKUX, PackageManager.GET_META_DATA).metaData;
        return m == null ? 0 : m.getInt(HAKUX + ".HANDOFF_VERSION", 0);
    } catch (PackageManager.NameNotFoundException e) { return 0; }
}

// set up: the games folder, the driver package (RetroDS's FileProvider URI)
Intent setup = new Intent(HAKUX + ".action.SETUP").setPackage(HAKUX)
        .putExtra("handoff_version", 1)
        .putExtra("games_folder", "/storage/emulated/0/ROMs/xbox")
        .putExtra("driver", "package")
        .setDataAndType(driverUri, "application/zip")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
startActivityForResult(setup, REQUEST_HAKUX_SETUP);
// onActivityResult: data.getStringExtra("status"), getStringArrayExtra("missing")

// start a game
Intent play = new Intent(HAKUX + ".action.LAUNCH").setPackage(HAKUX)
        .putExtra("handoff_version", 1)
        .putExtra("rom", "/storage/emulated/0/ROMs/xbox/ESPN NFL 2K5 (USA).xiso.iso");
startActivity(play, ActivityOptions.makeBasic()
        .setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle());
```

## Tried on the Duo with adb

The same intents from a shell (`adb shell am start`): the setup with a
folder and the system driver, the setup with a driver package (a Download
served by the media provider: the shell can grant its URI), and a launch
by path. The shell's `am start` adds `FLAG_ACTIVITY_NEW_TASK`, and its
results go nowhere: hakuX DS logs every answer (`adb logcat -s hakuX-ds`,
the line `handoff:`).

```
PKG=io.github.iosue_iulianus.hakux.ds.debug
adb shell am start -a io.github.iosue_iulianus.hakux.ds.action.SETUP -p $PKG \
  --ei handoff_version 1 --es games_folder /storage/emulated/0/ROMs/xbox --es driver system
adb shell am start -a io.github.iosue_iulianus.hakux.ds.action.SETUP -p $PKG \
  --ei handoff_version 1 --es driver package --grant-read-uri-permission \
  -d content://media/external/downloads/<id> -t application/zip
adb shell am start -a io.github.iosue_iulianus.hakux.ds.action.LAUNCH -p $PKG \
  --es rom "/storage/emulated/0/ROMs/xbox/ESPN NFL 2K5 (USA).xiso.iso"
```
