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

- **NFL-7** The field as the game frames it (`Framing`, tested in
  `FramingTest`): across, about 15.5 m either side of the ball, so the
  wideouts (13.7 m out) sit just inside the edge and the slots apart; markers
  in the game's proportions (orbs about a tenth of a card's width, linemen
  apart with gaps).
  The plays: a field in the game's play cells' shape (about 1.45 wide to 1
  high), the window filling it, offense 10 yards ahead of the line and 8
  behind, defense 13 ahead and 2 behind (not half a field); depth then at
  about the game's scale, the quarterback under the center (not a pistol).
  The formation card (wide): depth at the game's 0.6 proportion, the
  offense from just ahead of the line to its backfield, the defense the
  line low, the window centred.
- **NFL-8** The grass's mowing bands change on the 5-yard lines, a band
  edge on the line of scrimmage; yard lines every 5 yards, hash marks
  every yard.
- **NFL-9** Players where the game's formation record puts them (its first
  variant, across turned as the game draws it), players on the line
  touching it from their side.
- **NFL-10** Markers: on formation cards rings (offense and defense; their
  jersey numbers inside, to come), linemen as white squares; on plays the
  offense's receivers as the button the quarterback throws to them with
  (A, B, X, Y, L, the game's own orbs; which receiver gets which: the
  formation record's own list, `FormationButtonsTest`), the defense as x's (their coverage
  drawn from them, to come).

## The look

- **NFL-11** The game's own flat look by default: its colours (name bars
  #212157 and #572121, slate #39404A, black between cards), its font8 and
  sprites read from the player's disc; the owner's grass. Nothing of the
  game's in the APK. The owner's generated set may become an option.
- **NFL-12** No highlight on a card: the game marks none for the
  controller.

## Not yet

Jersey numbers (NFL-10), the key player in the strip over each play card,
routes (offense; defense with its coverage and the line's own calls),
hot routes, audibles and the pre-snap pages.
