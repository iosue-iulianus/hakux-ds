# The handoff caller

A stand-in for RetroDS on a device, for checking RetroDX's handoff
(`ds/docs/handoff.md`) without RetroDS. It is started the way RetroDS's
game activity is (`singleTask`, a task affinity of its own) and sends the
intents the way RetroDS's `RetrodxBridge` does (#128's branch):

- **SETUP** with `startActivityForResult`, `FLAG_ACTIVITY_NO_ANIMATION`,
  no `FLAG_ACTIVITY_NEW_TASK`; the answer is shown and logged.
- **LAUNCH** with `FLAG_ACTIVITY_NO_ANIMATION`, a 0, 0 custom animation,
  on the main display.

Unlike `adb shell am start`, which adds `FLAG_ACTIVITY_NEW_TASK` and drops
the answer, it gets SETUP's result and shows where RetroDX returns to.

Its package is `io.github.iosue_iulianus.handoffcaller`, its own app on
the device; it targets RetroDX Debug unless told otherwise (`--es pkg`).

```sh
JAVA_HOME=/path/to/jdk-21 ds/tools/handoff-caller/build.sh   # prints the APK's path
adb install -r ds/tools/handoff-caller/build/handoff-caller.apk
adb logcat -s handoff-caller hakuX-ds                         # its lines are at error level
# SETUP with a folder RetroDX can't read yet (the folder picker opens)
adb shell am start -n io.github.iosue_iulianus.handoffcaller/.CallerActivity \
  --es folder /storage/emulated/0/ROMs/xbox --ez send true
# also: --es driver system, --ei scale 3, --es pkg io.github.iosue_iulianus.retrodx
# RetroDS's first start: SETUP, then LAUNCH as soon as the answer is applied
adb shell am start -n io.github.iosue_iulianus.handoffcaller/.CallerActivity \
  --es folder /storage/emulated/0/ROMs/xbox --es driver system --ei scale 3 \
  --es rom "/storage/emulated/0/ROMs/xbox/ESPN NFL 2K5 (USA).xiso.iso" --ez send true --ez then_launch true
# LAUNCH a disc image by path
adb shell am start -n io.github.iosue_iulianus.handoffcaller/.CallerActivity \
  --es rom "/storage/emulated/0/ROMs/xbox/ESPN NFL 2K5 (USA).xiso.iso" --ez launch true
```

It logs `sent:`, `answer:` (status, missing, folder, driver) and
`in front (task N)` each time it comes back to the front, and
`dumpsys activity activities` shows which task each window is in.

Found with it (#80, Dec 14, 2026, device, RetroDX Debug): SETUP with an
unreadable folder, "Use this folder" and Allow came back `applied` with the
caller in front, on an install set up already, with RetroDX's own window
open behind, and on a fresh install; RetroDX's window, the picker and the
caller all in the caller's one task.
