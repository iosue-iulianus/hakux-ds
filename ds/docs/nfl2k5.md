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
  formation's name over its plays, FAVORITES; PAGE n with a pip a page.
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
  in `FramingTest`; measured on the PC harness, `tools/check-nfl2k5.sh`):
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
  player ("Dillon 28", the game's gold) in each play card's strip: the
  players on the field from the game's own two arrays of eleven
  (`PlayCall.players`, tested in `PlayCallReadTest`).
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
  draw his hot route (the drag's direction read as the game's stick reads
  it: up Go, down Stop, out Out, in In and the diagonals), drawn in gold
  with its name; the route keys and pass block apply to the one picked;
  flip the play or its routes; on
  defense the line's, linebackers' and backs' shifts. **Audible** opens the
  three audible plays as cards (each with its own formation, art and key
  player); a card calls its audible (Y, then X, A or B), Back returns.
- **NFL-17** FLIP (Black) on the play-call pages, at the title band's
  right; a flipped play drawn mirrored.

## Not yet

The turf's yard numbers (the field scene's `numbers` texture), the
first-down line, the ball's hash across, the pause page.
