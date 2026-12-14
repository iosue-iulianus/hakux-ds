# RetroDX's Settings

RetroDX's own Settings (#89), in the look of RetroDS, the app it belongs
with: RetroDS's glass panel and keys, Barlow, and RetroDX's green (the one
RetroDS shows RetroDX in, its RetroDS issue 128: the paint's (94, 146, 20),
deep, no pastel). The owner picked the layout from lettered mockups (Dec
14, 2026). The code: `android/app/src/main/java/.../ds/settings/`
(`SettingRows.kt` the rows, `PageCursor.kt` where the selection goes,
`RdxLook.kt` the look, `RetroDxSettings.kt` the screen); hakuX's
`ui/settings/SettingsScreen.kt` opens it.

## One screen, two ways in

The same screen whether opened from the library's gear or from another app
(RetroDS's Integrations page, the handoff's SETTINGS action, #88): the
route `Routes.SETTINGS`, `SettingsScreen(onBack, ...)`. Its pages are
inside it: Back on Advanced or Controls is the first page again, Back on
the first page is the `onBack` it was given (the library, or the app that
asked). It opens on the display its activity runs on: the top screen as
RetroDX starts. The Duo's bottom screen can hold an activity too (started
there with Android's launch display, the library and Settings drew there
and the pad reached them, device, Dec 14, 2026), though its display
reports `canHostTasks false`.

## The pages

**The first page** ("RetroDX Settings"): rows, as RetroDS's setup pages.
The owner's six and updates, in this order:

| Row | What it does |
|---|---|
| Resolution | the render scale, 1x to 4x, stepped; this device's recommended one marked (#84) |
| Graphics driver | opens the driver screen; greyed out where other drivers can't load (not Adreno or Mali) |
| Show FPS | on or off, stepped |
| Controls | opens the Controls page: Physical controllers, On-screen controls |
| Games folder | the first games folder, changed in Android's folder picker |
| Hard disk backup | opens the Xbox hard disk screen (backup, restore, saves) |
| Check for updates | looks for a newer release now; RetroDX's version beside it |

Back is a key at the bottom left, **Advanced** a key at the bottom right
(RetroDS's #107: Back at the bottom left of every page).

**Advanced**: everything else hakuX's menu had, nothing removed, in two
panes as RetroDS's Look and Feel: the groups down the left (Back under
them), the shown group's rows on the right, then the chosen row's note.

| Group | Rows |
|---|---|
| Graphics | FXAA anti-aliasing, Upscaling filter, Asynchronous shader compilation, Build cached shaders before starting |
| Display | App theme, Uncapped frame rate, Aspect ratio, Show stutter monitor (debug builds) |
| Console video | Screen format, 480p, 720p, 1080i, PAL 60 Hz, Video cable |
| Console | Language, Clock, Console drive timing (debug builds), Bring over the previous version's data (when it's there) |
| Games folders | each folder (choose it to change it; X or Remove takes one of several out), Add a games folder |
| Network | Xbox Live setup, Connection, and the address the connection uses (Insignia's DNS server, other consoles, or the XLink Kai engine) |
| Logs | Export logs |
| About | RetroDX's version and the handoff's, Based on hakuX |

The screens rows open (the driver, the hard disk, controllers, the
on-screen controls, Insignia's setup) keep hakuX's look for now (the
owner: "leave those for another day").

## How it works

As RetroDS's pages, with the pad or touch:

- A page of rows: Up and Down move through the rows, passing over a
  greyed-out one (its note says why), and down to the keys; Left and Right
  step a setting (round from the last choice to the first) or move along
  the keys; A steps a setting forward or opens what a row names; B goes
  back. A tap on a row steps it forward or opens it, a tap on its ‹ steps
  it back.
- Advanced: Up and Down move in the groups, Right or A goes into the shown
  group's rows; there Up and Down move, Left and Right step, A chooses, B
  (or Left on a row that isn't stepped) comes back to the groups; B in the
  groups is the first page again. A tap on a group shows its rows, a tap
  on a row chooses it.
- Under the rows: the chosen row's note, then what the last action did
  (the update check, the logs exported).
- Values change in their row: no lists of choices (the clock's "set by
  hand" and the network's addresses still open Android's pickers and a
  text box).
- The system's Back is B.

Each row writes the same setting hakuX's menu did, to the file the core
reads at a game's start; only where it is changed. The tests:
`SettingRowsTest` (every row on its page, each stepped row writes its own
setting and no other's), `PageCursorTest`.

The font is Barlow (SIL Open Font License, `ds/fonts/Barlow-OFL.txt`), the
same files as RetroDS's.
