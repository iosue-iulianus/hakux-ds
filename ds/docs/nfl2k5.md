# ESPN NFL 2K5 (USA): the second screen's rules

The play-call page on the bottom screen, rule by rule, in the player's
terms: the owner's decisions, each with the tests that hold it
(`android/app/src/test/.../ds/nfl2k5/`). A change to what the page shows
starts here, then the code, then its tests. Game: title 53450030,
version 1 (the USA `default.xbe`); other releases show the test page.

## Play calling

- **NFL-1** While the game's play-call screen is up for a player, the
  page shows what it offers; otherwise the test page. Hidden while the
  game is paused (the pause menu's buttons would get the taps).
- **NFL-2** A tap presses the game's own button for what was tapped (A for
  the formation or package card shown alone; X, A, B for three cards; the
  d-pad for pages and formations; Y for Back). Never a memory write.
- **NFL-3** The screens as the game's: packages (three, with their
  personnel: TE, RB, WR counts), formations (one at a time, with a pip for
  each of the page's formations and arrows), plays (three; the defense's
  line call and coverage too), the favorites card (the formation screen's
  last page) and favorite plays (no formation drawn, as the game).
- **NFL-4** Titles and pages as the game's: FORMATION, PACKAGE, the
  formation's name over its plays, FAVORITES; the page and the count,
  PAGE 1/12 (the owner, Dec 1, 2026).
- **NFL-5** A play's name bar: maroon for a run, navy for a pass.
- **NFL-6** Every formation card the same size, with or without arrows.
- **NFL-13** The page's layout (`PageLayout`, tested in `PageLayoutTest`):
  three cards across filling the height between the title and the keys,
  each the key player strip (the game's slate band; the play's key player
  in it, to come), the field in the game's play cells' shape and a tall
  name bar; the formation card the same height; the keys one row along the
  bottom, in the same place on every screen.

## The field

- **NFL-7** The field as the game's play art frames it (`Framing`, tested
  in `FramingTest`; measured on the PC harness, held by the regression
  suite, `ds/tools/check-nfl2k5.sh`):
  plays about 35 m across, depth at the same scale on offense and 0.9 of
  it on defense, the line of scrimmage 59.5 % down on offense and 68 % on
  defense, the line's boxes and the players on the line centred on it,
  every sprite drawn as its whole 32-texel cell at 16.7 % of the card's
  width; fields in the game's cells' shape (about 1.45 wide to 1 high).
  The formation card (wide): depth at the game's 0.6 proportion, the
  window centred.
- **NFL-8** The turf as the game's under its play art: the stadium's
  field close up (5-yard lines 39.5 % of a card's height apart, the hash
  marks 53 % of its width apart), mowing bands 5 yards deep in the game's
  two greens, the light one centred on the line of scrimmage, grey yard
  lines (one on the line) and hash marks every yard. The turf placed by the
  ball's spot (its lines every 10 yards, the goal lines white), and the
  **end zones in the game's own art** for the game's field (`EndZones`,
  tested in `EndZonesTest`): the stadium's own, or, where the game paints
  each team's (its `s` packs), the home team's at the south end and the
  visitor's at the north; read from the player's disc, 10 yards deep and
  about 23.5 yards across, upright when ahead of the offense, turned half
  round behind it.
- **NFL-9** Players where the game's formation record puts them (its first
  variant, across turned as the game draws it), players on the line
  touching it from their side.
- **NFL-10** Markers as the game's: on formation cards everyone a ring
  (the jersey number inside); on plays the offense's line and quarterback
  as grey boxes, its receivers as the button the quarterback throws to
  them with (the formation record's own list, `FormationButtonsTest`), a
  run's players as white squares, the defense as x's.
- **NFL-15** Jersey numbers in the formation card's rings, and the key
  player ("Dillon 28", the game's gold) in each play card's strip, as the
  game picks them: on the plays screens the lineup the game builds for the
  formation shown, from its personnel package and the team's own depth
  charts (so a browsed formation names its own players, not the lineup on
  the field); elsewhere, and if that can't be read, the players on the
  field from the game's two arrays of eleven (`PlayCall.players`, tested
  in `PlayCallReadTest`). On a flipped play the key player is the one the
  game swaps in: the key place's mirror partner, as the game's own
  mapping gives it (`PlayArt.keyPlace`, tested in `PlayArtTest`).
- **NFL-14** The play's art as the game draws it (`PlayArt`, tested in
  `PlayArtTest`): routes (their last leg at most 18 ft, an arrow at the
  end), the key player's route or run in red (the quarterback's pass
  target; a run's carrier), blocks (T's on a run, the line's pass set),
  the carrier's run to its point; on defense zones (red ovals, a line from
  each defender), rushes and blitzes (arrows through their lanes) and man
  marks.

## The look

- **NFL-11** The game's own flat look by default: its colours (name bars
  #212157 and #572121, slate #39404A, black between cards), its font8 and
  sprites read from the player's disc; its turf's greens and lines.
  Nothing of the game's in the APK. The owner's generated set may become an option.
- **NFL-12** No highlight on a card: the game marks none for the
  controller.

## At the line

- **NFL-16** Before the snap (the game's phase 2) the page shows the
  called play's card and the game's own adjustments as taps (`PreSnap`,
  its manual's controls, tested in `PreSnapTest`): on offense tap a
  receiver on the card to pick him (ringed in gold), or drag from him to
  draw his hot route, read in the game's stick's eight directions (up Go,
  down Stop, out Out, in In and the diagonals): a straight drag by its
  direction, a route drawn up the field and then cut by its cut's (across
  an In or an Out, up and across a Slant or a Corner, as the cards draw
  them; device, Nov 29, 2026: the drag's chord alone read an In or an Out
  as a Slant or a Corner); the route keys and pass block apply to the
  one picked. **What the game applied, read back** (#8): a receiver's hot
  route or pass block is the one the game holds for him (read from its
  memory, `PlayCall.Line.hot`), drawn in gold as the game will run it (its
  own legs) with its name (inside the card, clear of the route's line and
  arrow and the players: `RouteLabel`; a pass block named "Pass Block" at
  him), over the game's own art of the card as kept, its original route
  still drawn under it (leaving it out needs the card's draws: #61); the
  page's own art, without that route, only where no game art was kept. A route sent and not yet read back is drawn
  as asked for at most 1.5 s; if the game hasn't taken it by then it goes
  and the title says HOT ROUTE NOT TAKEN until the next. One hot route a
  play, as the game's: a new one, for any receiver, replaces the one
  before, whose receiver goes back to his own route (device, Nov 29, 2026:
  the owner's check, the default controls);
  flip the play or its routes; on
  defense the line's, linebackers' and backs' shifts, a row each, inward
  before outward in every row (Line Left, Right, Pinch, Spread; LB Left,
  Right, In, Spread; DB Off, Tight, Inside, Outside: the owner, Dec 1,
  2026). **Audible** opens the
  three audible plays as cards (each with its own formation, art and key
  player); a card calls its audible (Y, then X, A or B), Back returns.
- **NFL-17** FLIP (Black) on the play-call pages, at the title band's
  right; a flipped play drawn mirrored.
- **NFL-18** No touch marker: the page draws nothing where a finger
  lands (the red ring was a test aid); a key or card shows itself pressed.
- **NFL-19** On defense the play-call pages show the offense's package
  under the title (the game's OFFENSE CHOSE box, which the split takes
  off the top screen): its name and its TE, RB and WR counts, in gold.
- **NFL-26** The play clock's last five seconds (the owner's idea, Dec 1,
  2026; `PlayClock`, tested in `PlayClockTest`): on offense, while the
  play clock counts down in play calling or at the line, each second from
  :05 to :01 (as the game's play clock shows it) is a heartbeat: a red
  border round the whole bottom screen (a glow fading smoothly inward, no
  bands: the owner, Dec 1, 2026) thumps twice and fades, over
  whatever page is up, and the Duo's motor gives a matching double pulse.
  Never on defense (delay of game is the offense's), never paused, never
  when the clock stands still. The border and the pulses are the page's
  own; nothing is written to the game. DS SETTINGS turns it to the border
  alone or off (NFL-24).

## In a game: the score, the pause and the breaks

Only in a game (Quick Game so far; Practice keeps a last game's score and
clock in memory, so it never shows them).

- **NFL-20** The pause page: while the game is paused (Start's menu and
  the screens under it: Gamecast, Replay, Options) the page shows the
  match instead of black (`MatchPage`, read by `Match`, tested in
  `MatchReadTest` and `MatchPageRenderTest`): both teams' codes (from
  their playbooks' names, read at run time), their scores, their
  timeouts left (a pip each) and the team with the ball marked; the
  quarter and the clock; the down and distance and the ball's spot, as
  the game's scorebug words them ("1st & 10", "OAK 19": yards rounded
  up, "& Goal" when the line to gain is the goal line); and the team
  stats (the game's Gamecast Team Stats: first downs, total, passing and
  rushing yards, third downs made of tried, penalties and their yards).
  Under Gamecast and Replay the same page (the game draws its own there).
  Two keys: **DS SETTINGS** (NFL-24) and **RESUME**.
- **NFL-21** RESUME presses the game's own buttons, never a memory write
  (`Resume`, tested in `ResumeTest`): B (at Start's menu it resumes, in
  Gamecast or Options it backs out), then Start (it closes a replay, or
  resumes from the menu), in turn, about 0.7 s apart, until the game runs
  again, six presses at most (device, Nov 29, 2026: each button's effect
  on each screen).
- **NFL-22** The score strip: on the play-call and line pages, in a game,
  a strip across the top: the teams' codes and scores (the team with the
  ball marked), the quarter and clock, the down and distance and the
  ball's spot. The cards keep their size: the keys give up the room (the
  line page's title band).
- **NFL-23** The breaks, in place of black once the last page's hold has
  run out, never while the ball is live: the **pregame** (period 0: the
  matchup, AWAY @ HOME, no stats) and a **quarter's end** (the clock at 0:
  END OF 1ST QUARTER, HALFTIME, END OF 3RD QUARTER, FINAL, END OF
  REGULATION when tied, END OF OVERTIME), each the pause page's summary
  with no keys. A break page stays until a screen comes up, the game
  pauses or the clock moves: the game sets the next period, its clock
  full, while its break show is still on (device, Nov 29, 2026: END OF 1ST
  QUARTER and HALFTIME came up on the Duo with the game's own shows, the
  halftime page held through the whole show; the pregame's tell, period
  0, is 2K5Remade's, `unverified`). A break page comes before the last
  play (NFL-25).
- **NFL-25** The last play: in a game, from the whistle until the next
  play-call or line screen, the page shows the play just run (`LastPlay`,
  tested in `LastPlayTest`; `PageFlow`, in `PageFlowTest` and the
  sequence tests): the score strip, LAST PLAY, the player's own call's
  card as the line page drew it at the snap (its hot route too; on
  defense the defensive call, never the offense's: the game never shows
  the other side's call), and its result beside it: a score ("38 YARD
  TOUCHDOWN DAL": the offense's, its yards from the spot before the snap
  to the goal line, counted as the scorebug counts the spot; "TOUCHDOWN
  NO" on a return, whose start the page can't see; "37 YARD FIELD
  GOAL JAX", the game's own distance: the spot plus 17, the end zone and the
  hold, PC, Dec 1, 2026: "37 Yard Attempt" from the JAX 20; a kick from the
  Field Goal formation that scores nothing "37 YARD FIELD GOAL NO GOOD";
  "SAFETY", "EXTRA POINT GOOD", "NO GOOD" on a try),
  else the ball changing hands ("NO BALL"; "TURNOVER, NO BALL" when the
  offense's Turnovers count went up, a fumble lost or an interception, so a
  punt or downs stays plain; "TURNOVER, TOUCHDOWN NO" for one returned for a
  score), else the yards from the ball's
  spot before the snap to after the whistle ("6 YARD GAIN", "2 YARD LOSS",
  "NO GAIN"; a penalty's yards count in it), FIRST DOWN when the same
  offense has a new first down, and the next down as the scorebug words
  it ("3rd & 4, DAL 31"). The result is set in its parts, a line each,
  centred: the yards, the play, the team or the outcome ("53 YARD" /
  "FIELD GOAL" / "OAK"; the owner, Dec 1, 2026: not wrapped by width),
  and on a kick (a field goal or a try's kick, made or missed) the kicker
  under it in the strip's gold ("Cundiff 3": the player on the field whose
  roster position is K, at the line). A score's or a turnover's own words
  (TOUCHDOWN, FIELD GOAL, SAFETY, TURNOVER, EXTRA POINT, 2-POINT
  CONVERSION) in the strip's gold, as FIRST DOWN (the owner, Dec 1, 2026);
  a gain, a miss or a punt all white. A touchdown's scorer isn't named
  yet: who had the ball isn't read (#64).
  Only after a snap seen from the line page;
  nothing from the snap to the whistle (the owner, Nov 29, 2026). This is
  where the game's automatic replays run (device, Nov 30, 2026: a
  touchdown's replay inside the after-play phases, `td4`; nothing in
  memory marks a replay itself), so the page needs no replay marker (the
  owner, Nov 30, 2026: after every down, not only replays).

- **NFL-24** Settings: DS SETTINGS on the pause page opens the page's
  own settings (titled DS SETTINGS, the second screen's, not the game's) (`PageSettings`, tested in `PageSettingsTest`), one row a
  setting with its choices as keys, the one in effect in gold, and BACK
  to the pause page; a choice holds at once and is kept for the next game
  (the app's own preferences). The game resuming closes it. The first
  setting: the **colour scheme**: **Black** by default (the owner, Nov
  29, 2026: the navy clashed with the game's halftime and break shows;
  black ground, the game's slate grey and its scorebug gold), or **Navy**
  (the play-call screen's). It colours every page round its cards: the
  pause, break and settings pages, the strip, and the play-call, line and
  audible pages' ground, title band and keys (the owner, Nov 29, 2026:
  one look throughout), and the formation and package cards' name bars.
  The play cards keep the game's own colours (NFL-5, NFL-11): their name
  bars navy for a pass and maroon for a run, which tell the two apart (the
  defense's calls navy, as the game's); the key player's slate strip; the
  game's art. The second: the **play clock warning** (NFL-26): **Both** (the
  border and the motor) by default, **Flash** (the border alone), or **Off**.

## Not yet

What isn't built yet is the fork's open issues (`gh issue list -R
iosue-iulianus/hakux-ds`), each with what is known and where; the
`next` label marks the owner's current pick. A first-down line on the
cards is retired (below): the game's own cards draw none.

## The regression suite

The readers and the page checked against the game's real memory, in one
command (host, about 30 s):

```sh
ds/tools/check-nfl2k5.sh --disc /path/to/the/players/disc.iso   # all cases
ds/tools/check-nfl2k5.sh --only 'line-*'                          # some
ds/tools/check-nfl2k5.sh --disc ISO --update o-ipro-p1           # approve a golden
```

- **Cases:** `ds/tests/nfl2k5-cases.json`. Each has an `id`, its `snap`
  (a file in the fixtures), the `rules` it holds, optionally a `gameShot`
  (the game's own picture of that moment) and a `note` saying where its
  truth comes from. `expect` maps a reader (`read`: `PlayCall.read`;
  `line0`, `line1`: `PlayCall.readLine` for a team; `audible0`,
  `audible1`: the page's `audibleState` of that line; `match`: `Match.read`,
  its fields away, home, score "3-0", timeouts "3-3", possession (a code),
  quarter, clock, down, spot, phase, paused, awayStats and homeStats as
  the pause page lists them) to the fields it must decode, or to `null`
  (it must read nothing). The fields are
  `Regress.fields` (team, screen, depth, page from 0, pages, sub, subs,
  formation, items, runs, flipped, favorites, audible, players, keyPlayers,
  spots, receivers as `A=10 B=7 ...` places, personnel, cardFormations,
  ballZ, ballX, direction, stadium; at the line also defense, call,
  audibles, audibleFormations, keyPlayer, kicker, hot as `B=Go ...` buttons and
  routes); an unknown field fails.
  Fractional numbers match within 0.05.
- **Truth:** every expected value is the game's (read off its picture, or
  the capture's settings), never what the reader happens to say. A field
  the reader is known to get wrong goes under the case's `known`, with
  why: reported, not failed, and the run fails once it decodes right (take
  it out then).
- **Goldens:** `golden: {"render": "page" | "line0" | "line1" |
  "audible0" | "audible1" | "match", "file", "tolerance", "maxPixels"}`
  (`match`: the pause page while paused, else the match's break page), by default
  `golden/<id>.png`, exact. Drawn in the Navy colour scheme (NFL-24;
  `-Dds.scheme=BLACK` to look at the other): they hold the reading and the
  layout, not the colours. Compared only with `--disc` (they are drawn
  with the game's art). `--update ID,GLOB` approves renders as goldens:
  look at them first; never all unless asked with `'*'`. A case whose
  render shows a known wrong field has no golden.
- **Fixtures** (the game's: never committed): snapshots, game pictures and
  `golden/`, in `ds-test-data/nfl2k5/` beside the repository
  (`--fixtures DIR` or `DS_FIXTURES`). `--snapshots DIR` reads cases'
  snapshots from fresh captures first (the PC harness's).
- **Report:** `android/app/build/ds-regress/index.html`, failures first:
  each case's fields (expected, decoded), the game's picture, the render,
  the golden and their difference in red. Exit codes: 0 all hold, 1 a
  case failed, 2 usage or no fixtures, 3 the build or run broke.
- **New fixtures:** on the PC harness (its capture saves `NAME.snap` and
  `NAME-game.png`), or on the Duo: `adb shell setprop debug.hakux.ds.dumpseq
  NAME:1` with the screen up (a tape of one), its top screen's screenshot
  as the game picture; copy them into the fixtures, add a case whose expectations come from the
  game's picture, run, look at the render, approve its golden.

## Transitions (snapshot tapes)

What the page does between moments is `PageFlow`'s (no drawing in it), and
`SequencePlaybackTest` plays tapes through it moment by moment: the test
page never shows in NFL 2K5; at the line the page follows the side last
called for, whichever team index; a gone page is held at most a second,
then black (the huddle, the frames between screens); in a game the pause
page at once while paused and the break pages once the hold has run out
(NFL-20, NFL-23); nothing live while paused; a new call at the line (an audible) clears the line page's
picks. Synthetic tapes run in CI. Real ones: `debug.hakux.ds.dumpseq
NAME:COUNT:FRAMES` on the Duo, pulled into a folder of tape folders
(`ds-test-data/nfl2k5-sequences/NAME/`) and run with `-Dds.sequences`;
PC snapshots put in order by hand serve too (an `index.txt` line a
snapshot: `NNN.snap ms=T`).

## Measured addresses and formats

Everything the fork reads, for the USA release (title 53450030, version
1). Guest virtual addresses; team 1's play-call fields sit 0xD14 above
team 0's. Fixtures are memory snapshots kept outside the repository
(`ds-test-data/nfl2k5/NAME.snap`), all from Practice on the PC harness
(host) unless marked **device** (the Duo). `unverified` marks what no
fixture or device check has confirmed yet.
`ds/tools/snapdiff.py inspect NAME.snap` prints the memory rows below from
a snapshot, each decoded beside its raw bytes.

Finding a new one (host, `ds/tools/snapdiff.py`, standard library only):
`diff --on A.snap --off B.snap C.snap [--unchanged|--changed] [--size 4]
[--range 0xB70000:0xB72000]` gives the addresses that tell the states
apart (from `flip-*` it finds the flip byte `0xB70B64` and the art's flags
`0xBDFC10`; from `ytg5` and `ytg10` the yards to go and the line to gain);
`bits S1 S2 ...` the flags only ever set along a series; `find --utf16
"Weak Iso" | --u32 | --f32 1828.8 FILE` where a value lives; `test` its
self-test. It reads HXSNAP1, HXSNAP2 and the Duo's raw `.bin` dumps.

### The game and its play calling (`PlayCall`)

| Address / struct | Type | Meaning | Verified |
|---|---|---|---|
| `0x10000`, `+0x118`, cert `+8`, cert `+0xAC` | XBE header | "XBEH"; the certificate's address; title id 53450030; version 1 | every fixture; device (the page's RAM check) |
| `0xA8BE00` | u32 | the pause count: above 0 while Start's menu is up (the play-call screen stays "shown" under it) | device (Nov 27: the page left at Start, came back on resume); no paused fixture yet |
| `0xB65C20` | u32 | the play's phase: 1 play calling (0 too at times), 2 at the line before the snap, 3 the snap, 4 the play, 5 after the whistle (the celebration), 6 the after-play scenes and the game's replays | 1 in every play-call fixture, 2 in `line-*`, `hot-*`; 3 to 6 **device** (Nov 30, 2026: tapes `td2`, a stopped down, 5 for about 3 s then 6 for 5 s; `td4`, a touchdown, 5 for 13 s, 6 from the game's wipe through its replay, 14 s, lined up with screenshots) |
| `0xB70B2C` | u32 | 1 while this team's play-call screen is up | every play-call fixture (team 0 offense, team 1 defense) |
| `0xB70090` | u32 | the screen's depth: 0 the first (formations, or a game's packages), 1 plays (the defense's line call), 2 the defense's coverage | `o-form-ipro` 0, `o-ipro-p1` 1, `d-43-line` 1, `d-43-cover` 2 |
| `0xB700A8` | u32 | items shown: 1 a formation, 3 plays or packages | every play-call fixture |
| `0xB700B0 + 0x2C k` | u32 ptr | item k (X, A, B): a record whose first u32 points to its UTF-16 name; 0 on the formation screen's last page (the favorites card) | every play-call fixture against the game's picture |
| `0xB70B4C` caller `+0` | u32 ptr | the playbook object; `"PLAY"` at its `+0xC` | every play-call fixture |
| caller `+0x10`, `+0x11` | u8, u8 | page, last page (pages = last + 1) | `o-form-ipro` 2 of 11, `d-form-43` 1 of 8, `d-43-cover` 1 of 5 |
| caller `+0x12`, `+0x13` | u8, u8 | the formation within the page, the last one | `o-form-ipro` 1 of 3, `field-a10` 1 of 13 |
| caller `+0x18` | u8 | 1 while the play is flipped (Black) | `flip-flipped` 1, `flip-plain` and `flip-back` 0 |
| caller `-4` | u32 ptr | this caller's team's roster list (it names the team struct whose `+0` holds it) | every fixture (caller 0 the first team struct, caller 1 the second) |
| caller `+0x2C` | u32 ptr | the personnel group (package record) the plays' lineup is built from; 0 on the formation screen until one is picked | `o-split-p1` (Jokers), `o-gun-trips-p1` (Kings), `field-a10-plays` (Ace), `d-43-line` ("4-3") | `d-43-line` ("4-3") |
| caller `+0x30` | u32 ptr | the formation the plays belong to (its record) | every plays fixture |
| caller `+0x34`, `+0x38` | u32 ptr | the play called, the defense's line call | `unverified` (not read by the fork) |
| playbook `+0x134 + 0xB4 i` | 0xB4-byte records | the playbook's formations (FINDINGS counts the same `+0x128` from the object's `+0xC`); up to 42 a team | `o-form-ipro` (offense: the item is the record), `d-form-43` (defense: found by name) |

### Records (`PlayCall`, `PlayArt`)

| Struct | Field | Meaning | Verified |
|---|---|---|---|
| formation, 0xB4 bytes | `+0` | name (u32 ptr to UTF-16) | every formation fixture |
| | `+5` | personnel | `unverified` |
| | `+8..+0xC` | the receivers for A, B, X, Y, L, each as a place 0 to 10 among the eleven players; 0xFF on defense | all 25 offensive formations of a playbook, Hail Mary, Clock, Punt, Field Goal (PC pictures); `o-gun-open-p1`, `o-ipro-p1` |
| | `+0xE..+0x17` | ten bytes (`08 06 09 07 0a 01 04 03 05 02` in all but Gun: Pair Slot Left) | `unverified`: meaning unknown |
| | `+0x1A + 14 i` | player i: byte 0 always 0, byte 1's high nibble the place of the player's mirror partner on a flipped play, 0xB none (the game's 0x163C00; on every formation seen the line's partners are the line, so 0 is the quarterback and 1 to 5 the line), three i16 x at `+2`, three i16 y at `+8` (cm; x drawn negated, y negative behind the line); the first variant is the one the cards draw | `d-43-line` (4-3's eleven against the game's card); the second and third variants' meaning `unverified` |
| play, 0x60 bytes | `+0` | name | every plays fixture |
| | `+4` u32, `+5` bit 7 | flags; bit 7 of `+5` set on a run (runs 0x80..0x86, passes 0x20..0x64) | the maroon bars in `o-*-p1`, `cowboys-st-p*`, `field-a10-plays` |
| | `+8 + 8 k`, `+12 + 8 k` | place k's code (u32) and its chain's pointer | every plays fixture |
| | code bits 20-23 | on a flipped play, the place that stands in for place k (0xB: the formation's mirror partner instead; the game's 0x163C00) | `flip-flipped` (all 0xB there: Johnson 19's place 7 to Glenn 83's place 8 by the formation) |
| chain node, 8 bytes | `+0` op, `+1` flags, `+4` u32 operand | a chain ends at the node whose flags have bit 1; at most 40 read | every plays fixture |
| op 0x06 | operand bits 4-7, plus 5 | the pass's key receiver's place (the strip's name, the red route) | the strips in `o-ipro-p1`, `o-bunch-p1`, `o-split-p1`, `o-gun-open-p1`, `o-gun-trips-p1`, `cowboys-st-p1..3`, `field-a10-plays` |
| op 0x13 | operand bits 0-3 | a handoff's carrier's place (a run's key player) | the run strips in the same fixtures |
| op 0x12 | bits 0-3 leg type, bits 24-31 length in feet + 0x40 | a route leg (types in `PlayArt`) | PC pictures; `PlayArtTest` (synthetic) |
| ops 0x11, 0x15, 0x16, 0x1A | see `PlayArt` | block, run target, hole, motion | PC pictures |
| ops 0x0D, 0x0E, 0x0B | see `PlayArt` | zone, man, rush lane (17 lanes) | `d-43-cover`, `d-nickel-cover` against the game's cards |
| op 0x1B | (byte 3 - 0x80), (byte 2 - 0x40) feet | an alignment: `unverified` (the safeties sit shallower in the game's cards) | |
| package record, 0x10 bytes | `+5..+0xF` | place i's player as a code: low 5 bits the position (0x00 QB, 0x05 T, 0x06 C, 0x07 G, 0x08 TE, 0x09 WR, 0x0A HB, 0x0B FB; 0x0C DE, 0x0D DT, 0x0E ILB, 0x0F OLB, 0x10 FS, 0x11 SS, 0x12 CB; 0x01 to 0x04 the kickers' and returners'), high 3 the depth k | the lineup built from it equals both on-field arrays in all 28 fixtures; the counts device (Nov 27 Quick Game) |
| position to charts | table at XBE `0x4F5930`, two u32 a position | the position's two depth charts (A, B): one chart for QB 0, HB 1, FB 2, TE 3, C 10, FS 19, SS 20, K 23, P 24, 0x03 25; two for 0x04 (26, 27), T (6, 7), G (8, 9), WR (4, 5), DE (11, 12), DT (13, 14), OLB (15, 16), ILB (17, 18), CB (21, 22). Depth k is chart A's k on one chart; on two, chart A's k / 2 for an even k, chart B's k / 2 for an odd (the game's 0xE7530) | the disc (host); every fixture |
| team struct | `0xB336F4`, `0xB33A28` | the two teams: `+0` the roster list (u32 record pointers), `+0x9C + 4 c` chart c's first byte (chart c ends where c + 1 starts), each byte an index into the roster list (0xFF none) | every fixture |

### At the line and on the field

| Address / struct | Type | Meaning | Verified |
|---|---|---|---|
| `0xAABCD0 + 0xD0 t` | calls in effect | `+0x14` personnel group, `+0x18` formation, `+0x1C` the play (the defense's line call), `+0x20` the defense's coverage | `line-before`, `hot-pass-before` (I Pro / Weak Iso, 4-3 / Base, 2 Hard) |
| place k's assignment | u32 ptr at (the on-field array's place k, the word `0x1C` below it) `+0x41C` | the (code, chain) entry the player runs: the play's `+8 + 8 k` at the line, or the game's hot-route table `0x50A150 + 8 r` (`.rdata`, the play's format; its chains at `0xAABB50`, 0x18 bytes each) | `line-before`, `hot-pass-before` (all eleven the play's), `hot-pass-after` (place 7, B: r 7 after up + B) |
| hot-route table | `0x50A150 + 8 r` | r 0 Speed Under, 1 Speed Out, 2 In, 3 Out, 4 Slant, 5 Quick Corner, 6 Stop, 7 Go, 8 pass block (9 on the defense's); the stick's directions map to them at `0xAABC94` (up, up-in, in, down-in, down, down-out, out, up-out, then the block) | r 7 Go `hot-pass-after`; the rest from the table's legs (`PlayArt`'s leg types) and the stick map: `unverified` until the Duo |
| same `+0x84 + 12 k` | 3 x 12 bytes | the audibles on X, A, B: (play, play again, formation) | `line-before`, `line-aud1`, `line-aud2` (offense 90 Double Out, Weak Iso, 50 X/Z Verticals; defense Blaze Twist 0, 2 Hard, Double Indian 0) |
| `0xB3F62C`, `0xB3F2BC` | 11 x 0x50-byte objects each, place i at base - 0x50 i | the players on the field, each object's `+0` a roster record; the offense's array is the one whose place 0 is a quarterback | `d-43-line` (all 22 against the 2004 rosters); key players right in `o-ipro-p1`, `o-bunch-p1`, `o-gun-open-p1`, `cowboys-st-p1..3`, `flip-plain`. The lineup on the field, not a browsed formation's (`o-split-p1`, `o-gun-trips-p1`: Base Bunch in effect; `field-a10-plays`, `ytg5-plays`: Pro's Richardson 49 for Ace's Wilson 40): the plays screens build theirs from the package and the depth charts (above) |
| roster record, 0x54 bytes | `+0x10`, `+0x14` | first, last name (u32 ptr to UTF-16) | `d-43-line` |
| | `+0x20` u16 | jersey number: bits 3 to 9 (`>> 3 & 0x7F`) | `d-43-line`; the strips in every offense fixture |
| | `+0x28` u16 | depth: bits 10-12 the player's rank in his position's chart A, bits 13-15 in chart B (the game's 0xE83A0) | every fixture; the fork reads the charts instead |
| | `+0x35` | position: 0 QB, then K, P, WR, CB, FS, SS, RB, FB, TE, OLB, ILB, C, G, T, DT, DE (0x10) | QB = 0 read by the fork; the rest `d-43-line` (22 players) |
| `0xBDFBF0` | vec4 f32 | the spot the play art builds from: x across (cm from the middle), z along (cm from midfield) | z: `field-a10` -3657.6, `field-h40` 914.4, `field-m50` 0, the rest 1828.8 (Home 30); x 281.94 on a hash: device only (every fixture is 0) |
| `0xBDFBE0` | i8 | the way the offense goes in z: -1 or +1 | -1 in every fixture; +1 `unverified` (the hash shift's sign comes from -1 alone) |
| `0xB34250` | situation | `+4` u32 yards to go, `+0x38` f32 the ball's z, `+0x48` f32 the line to gain's z | `ytg5`, `ytg10`; not read by the fork yet |
| `0xB306D0`, `0xB30750`, `0xB30770` | UTF-16 | the stadium's, home team's and visitor's field files (`sNN` + `a`/`d`/`n` + `d`/`r`; `NNh..`, `NNa..`) | `s32dd.iff` / `s32ad.iff` in the fixtures |

### The match (`Match`)

All **device** (Nov 29, 2026: the owner's slots 7 and 8, a Quick Game, NE at
OAK, checked against the game's scorebug and its Gamecast Team Stats;
fixtures `game-paused-oak19`, `game-gamecast-ne36`, `game-paused-oak1`).
First named by 2K5Remade's notes (documentation only), except the stats.

| Address / struct | Type | Meaning | Verified |
|---|---|---|---|
| `0xA9288C` | u32 | the mode: 3 in a game, 5 in Practice and in Situation (0 the front end, 1 loading: 2K5Remade's notes, `unverified`); Franchise and Season `unverified`; kept at the main menu | 3 in every game capture, 5 in all 37 Practice fixtures; Situation 5 on the Duo and the PC (Nov 30, 2026) |
| `0xA8BE00` | u32 | the pause count (above): 1 under Start's menu and under Gamecast, Replay and Options | `game-*`; 0 in every Practice fixture |
| `0xE60294` | ptr | the play clock: f32 seconds left at `+0x10`; the game shows whole seconds plus one (21.21 shows :22, 3.00 shows :04, 0.08 shows :01), 0.0 at the delay-of-game flag | PC (Dec 1, 2026: six paused captures in Situation against the scorebug, `dumps/i56/pc/p2`); first named by 2K5Remade's notes; device `unverified` |
| `0xE6028C` | ptr | the period's clock: f32 seconds left at `+0x10` (the scorebug rounds up: 168.47 shows 2:49) | `game-paused-oak19` 2:49, `game-gamecast-ne36` 4:37 |
| `0xE602C4`, `0xE602B0` | u32, f32 | the period (0 the pregame show per 2K5Remade: `unverified`), its length in seconds | 1 and 300 (5-minute quarters) |
| `0xE602B4` | u32 | the phase: 4 a scrimmage down, 3 the try (0 pregame, 1 safety kick, 2 kickoff: 2K5Remade's, `unverified`) | 4 in every capture; 3 after a touchdown, already at its whistle (device, `td4`) |
| `0xE5FC60`, `0xE5FC20` | team objects | away, home: `+8` a pointer to u32 points, u32 timeouts left, u32 challenges; `+0x18` the team's stats (below); `+0x1C` its roster list | NE 3 and OAK 0, 3 timeouts each, OAK's roster under `0xE5FC20` |
| `0xE60280` | ptr | the team object with the ball | OAK in `game-paused-oak19`, NE in `game-gamecast-ne36` |
| `0xE602EC` | ptr | the down: `+4` u32 down, `+0x10` vec4 the ball (x, y, z: f32 cm), `+0x20` the line to gain's; the spot rounds up (18.29 yards from the goal shows OAK 19, 0.52 shows OAK 1, 27.77 to go shows 28) | the three captures against their scorebugs |
| `0xB30810`, `0xB307D0` | UTF-16 | away's, home's playbook file ("NE-pb.iff"): the team code before `-` | `game-*`; Practice holds its teams' too |
| stats, at team `+0x18` | 0x27C bytes (`0xBF0B5C` away, `0xBF08E0` home here) | `+0xF2` u8 turnovers (the team's giveaways), `+0xF3` u8 its takeaways, `+0x208`, `+0x20C` f32 the passing and rushing yards it allowed (the opponent's Rushing Yards is its `+0x20C`), `+0x128` i16 passing yards (`+0x12A` the longest pass), `+0x214` u32 first downs, `+0x218`, `+0x21C` u32 third downs tried, made, `+0x240` u32 penalties, `+0x244` f32 their yards, `+0x26C`, `+0x270` pass and run plays, `+0x274` u32 seconds of possession before this drive; Total Yards is passing plus rushing | NE 4, 69, 3, 1 of 2, 1 for 10 and OAK's 6 for 18 (slot 8); NE 1, 15, 0, 1 of 1 (slot 7); device, Nov 30, 2026 (NO at DAL, `stats1`, against Gamecast): turnovers NO 2, DAL 4, rushing NO 29 and DAL 40 from the allowed floats (the i16 at `+0x110` held 1 and -1 there) |
| `0xAC7444` | u32 | 2K5Remade's pause flag: 0 under Start's menu, Gamecast and Replay alike: not ours | `game-*` |

### The frame and the panel (`ds_frame.c`, `pbdraw.c`, `Split`)

| Marker | Meaning | Verified |
|---|---|---|
| the main buffer's second resume | the 2D overlay starts: the game builds each frame in main, side and state buffers joined by jumps, nine segments, the main resumed twice; the overlay (the panel) follows the second resume alone | PC dumps of four screens; `test_ds_frame` (synthetic jumps); device (the split on the Duo) |
| buffers told apart by jumps only | frames alternate between two sets of buffers (0x24C5000 / 0x27A0000 ...), so no fixed address marks them | PC dumps |
| window clip (methods 0x2C0 / 0x2E0) at most 600 x 200 after the mark | a card's art: plays 192 x 115 (offense, under the strip) or 192 x 134 (defense), the formation card 584 x 134 | device and PC (`ds: clip` log lines) |
| the draws after a card's clip | its players' markers in place order, one sprite each of the `playcall_icons` 4 x 2 sheet (A B X Y / L, box, defender's X, ring), 30 x 30 frame pixels | PC; device |
| frame 720 x 480, picture (40, 16, 640, 448) | the split's layouts' frame (`Split.PRACTICE`, `GAME`, `GAME_DEFENSE`); the Duo shows the picture at 1440 x 1008 from (240, 36) | device (Nov 28) |

### On the disc (`GameData`, `GameArt`, `EndZones`)

| Format | Meaning | Verified |
|---|---|---|
| archive 0's index at `0x9C`, sixteen archives' sector counts from `+0xC` | every packed file; a file's id is the CRC-32 of its upper-case UTF-16LE name (`global.iff` 0x8EE9EEED); chunks 0x20-byte headers, 0xFEEDBEEF compressed | `GameDataTest` (synthetic); the player's disc (host) |
| FONT chunk | `+0x30` first and last character, `+0x3C` space advance, `+0x40` line height, from `+0x100` 0x60-byte glyphs | the disc (host); rendered pages |
| TXTR, P8 (format 0x0B, BGRA palette) | the play-call sprites, end zones, turf, numbers, logo | the disc (host); `UnswizzleTest` (synthetic) |
| default.xbe `0x62D86` | the field files' format strings (`%sa%c%c.iff`, `%sh%c%c.iff`) | the disc |

## Retired approaches and known gotchas

Tried and dropped, or traps already hit: read before trying them again.

- **Receivers' buttons as slot ids, then by where they stand.** Reading
  the formation record's `+8..+0xC` as slot ids swapped B and L on I Pro
  (`ea7d8b3`); a position rule (A the halfback, L the leftmost, B the
  rightmost) fitted the Duo's three checks (`369e4c9`) but was wrong on
  Gun: Pair Slot Left and the empty backfields. They are places among the
  eleven players (`635c60a`), checked on every offensive formation.
- **Key players from the players on the field alone.** The two on-field
  arrays hold the lineup in effect, so a browsed formation named whoever
  stood at the key's place in another lineup, and a flipped play named the
  unflipped place (the suite's `known` until Nov 29, 2026: `o-split-p1`,
  `o-gun-trips-p1`, `field-a10-plays`, `ytg5-plays`, `flip-flipped`). The
  plays screens build the game's own lineup from the caller's package and
  the depth charts, and map a flipped key as the game does (NFL-15). Not
  yet on the formation screen: its caller has no package until one is
  picked (a game's package screen comes first; Practice has none), and a
  formation record's `+5` is not a package id.
- **A replaced route erased from the kept card art** (#8, Nov 29, 2026).
  At the line the game no longer draws its card, so the page shows the
  art kept in play calling with the old route baked in. Masking the
  route along its computed path and filling it from the turf either side
  looked clean on a PC picture, but on the Duo a Quick Game's cards had
  no markers to place it by: the measured camera was a few pixels off,
  and the fill smeared the receiver's own marker. The owner judged it too
  blurry. Switching the card to the page's own art was rejected too (the
  card must stay the game's). The way is the card's own draws: #61.
- **A signature scan for the play-call block.** It looked like heap at
  `0x83F39860`; it is the XBE's `.bss` at `0xB71860` seen through the
  0x80000000 window onto physical RAM. Every address here is fixed.
- **The line page by the caller's team index.** The index of the last
  play-call screen showed the offense's hot routes on defense
  (`ab25d98`). The side is the one the player last called for, told by
  its formation's spots (a defense's all at or past the line), and the
  line page shows that side's call in effect, either caller's.
- **Marking the overlay by buffer addresses.** Frames alternate between
  two sets of three buffers, so addresses change frame to frame; the
  overlay is found by the jumps' shape alone, and a frame of any other
  shape is never marked (shown whole).
- **The test page between screens.** For a few frames between the play
  call and the line (and the line and the snap) neither screen is up; the
  page flashed its test page (`0d2a758`). In NFL 2K5 the last page is held
  a second, then plain black (`be3cc5e`, the owner); the test page never
  shows while the game runs.
- **The page's own cards first, then the game's art.** The page drew its
  own formation for a second, letterboxed in the wrong shape, before the
  game's art settled (`6465605`). The cards take the game's art's shape at
  once and stay empty until it lands; the page's own art only if none
  settles in 1.5 s.
- **Cutting the cards' art with a margin.** The margin only brought in the
  game's strip and name bar (`edc57bc`); cut at the clips alone. A 4:3
  overlay clip (606 wide) was taken for a card: a play card's clip is at
  most 400 x 200.
- **Showing every panel.** While the game slides a picked play's cards
  away the page showed those frames; a panel is shown once its cards'
  rectangles hold two reads in a row (`Split.Steady`, `6aeb2ff`).
- **The game's formation and package cards.** Cut from the game, they
  were small; the owner prefers the page's own, drawn on the stadium's own
  textures (`460b7ad`). The plays keep the game's art.
- **Depth tied to the width across.** Widening the view across also
  shrank depth and crowded the backfield (`b97c949`): depth keeps its own
  scale.
- **The turf test on the yard numbers.** At midfield the number's pixels
  are not the turf's; the test looks beside the larger logo (`fc4264d`).
  The hash shift's sign is known only for the offense going -z (every
  fixture): check it going +z before trusting it.
- **The game's art kept by formation and play only.** The defense's
  coverage screen names another formation than the line does, so the line
  page missed the coverage's art and drew its own (device, Nov 28, 2026);
  a miss falls back to the last art of that play's name on that side. The
  page's own defense art at the line then also showed only the line
  call's rushes: the coverage's play record didn't read (`unverified`
  why: next to look at).
- **Keeping the game's art at a screen's first frame.** Memory names a
  new screen's cards a frame or two before the game draws them, so the
  coverage screen's names were given the line call's cards (device, Dec 1,
  2026: 4-3's 2 Hard and Weak Blast 1 showed Fan's and Razor Left's
  rushes at the line, no zones, no blitz; right the next time). The art
  is cut from the second frame after a screen comes up and again each
  frame to the tenth, the last kept (`PanelPageTest`). Likely #6's cause
  too (it was put down to a save state).
- **The turf texture as it is.** The game lights its turf (under the
  Coliseum's lights a dark olive; Texas Stadium's near the texture), so
  the page's own field from the raw texture looked far too bright (device,
  Nov 28, 2026). The page scales its turf, numbers, logo and end zones by
  the game's own field (a captured card's turf median against the
  texture's, `Lighting`).
- **The offense's package by caller index.** While the defense calls, the
  calls' first entry (+0x14) held the defense's own 4-3 group and the
  second the offense's Kings (1 TE, 1 RB, 3 WR), though the defense's
  play-call screen is caller 1 (device, Nov 28, 2026): the calls' order is
  not the callers'. The page takes whichever entry has offensive players
  (`e6b0b29`).
- **A first-down line on the cards.** The game's play-call cards draw no
  first-down line and no blue line of scrimmage: those are the 3D view's.
- **The pause menu.** The shown flag stays 1 under Start's menu; without
  the pause count check a tap pressed the pause menu's buttons (`6a05052`).
- **2K5Remade's pause flag `0xAC7444`.** It stayed 0 on Start's menu, in
  Gamecast and in a replay on the Duo (Nov 29, 2026); the pause count
  `0xA8BE00` is the one.
- **A match without the mode.** Practice keeps a match in memory that
  passes every range check (1st, 5:00, 0-0, a down at the ball's spot):
  only the mode `0xA9288C` (5) tells it from a game's kickoff.
- **One press for RESUME.** Start closes a replay but does nothing in
  Gamecast; B backs out of Gamecast and resumes from the menu but does
  nothing in a replay (device, Nov 29, 2026): RESUME presses both in turn
  while the pause count stays up.
- **A replay marker.** The menu replay's differences from the pause
  (`0xA9BEE0`, `0xA9BEF0`, `0xBB6DB0` at 1) stay 0 through the game's
  automatic replay, and a diff of a replay lined up with screenshots
  against the other after-play moments gives only values that switch in
  plays and play calling too (device, Nov 30, 2026, #56). The last play
  (NFL-25) shows through the after-play phases instead, which hold the
  replays.
- **Situation mode as a game.** It reads mode 5, as Practice, and no flag
  told the two apart (PC: Situation against all 37 Practice fixtures,
  bytes and words over the XBE's data; `0xA6A9C4..F8` differ only between
  the PC and the Duo). The owner: Situation stays as Practice, with no
  match pages (Nov 30, 2026).
- **Rushing yards at `+0x110`.** The i16 matched the NE-OAK captures (3,
  0) but held 1 and -1 where Gamecast showed NO 29 and DAL 40 (device,
  Nov 30, 2026); the yards are the opponent's rushing allowed (f32
  `+0x20C`), which match both games.
- **Time of possession from the stats.** `+0x274` holds the seconds before
  the drive under way; the game's page adds the running drive (OAK's 4
  showed 0:00:07), so the page leaves it out.
- **Formations with a slot id of 11** (Ace Trips Open, Hail Mary, Prevent)
  were dropped whole until `635c60a`: slot ids run to 11.
- **PC harness traps.** RetroArch's screenshots are 240 x 135 unless it
  runs on X11 (a `WAYLAND_DISPLAY` naming no socket); a snapshot taken
  right after `LOAD_STATE` can mix old memory (wait about 8 s); store
  watchpoints (`NC_WATCHPA`) never fire under KVM; the Duo's savestate
  converted for the PC stops at a file the game had open (its Duo path).
- **The Duo's RAM dumps** (`debug.hakux.ds.dump`) are physical RAM with no
  page table: `GameMemory` can't read them by guest address. Read them
  through the 0x80000000 window onto physical RAM (`snapdiff.py` does),
  or take snapshots
  (`debug.hakux.ds.dumpseq`: HXSNAP2, physical RAM with the page table).
