package com.rfandango.haku_x.ds.nfl2k5

import com.rfandango.haku_x.ds.GameMemory

/**
 * NFL 2K5's play-call screens, read from the game's memory (never written).
 *
 * The addresses are the USA release's (title 53450030, certificate version
 * 1): its .bss, at fixed guest addresses. Found by comparing the game's
 * memory as it was played on a PC (FINDINGS.md, question 5). The game has
 * two play-callers, one per team, [TEAM] bytes apart; each shows its
 * screens to its own controller.
 *
 * The screens stack: the game's screen number (+0 of [SCREEN]) is how deep
 * the player is, which depends on the way in (Practice opens on the
 * formations; a game's offense on its personnel packages first). What a
 * screen holds tells it apart:
 *
 * - packages: three a page (X, A, B), at the top of the offense's stack
 * - a formation: one at a time; up and down change the page, left and right
 *   the formation within it (a page can hold several), A picks it
 * - plays: three a page, on X, A and B (one press each); up and down change
 *   the page, Y goes back a level. The defense calls in two steps: a line
 *   call, then its coverage; both are plays here
 */
object PlayCall {
  const val TITLE_ID = 0x53450030
  const val VERSION = 1

  private const val TEAM = 0xD14
  private const val SHOWN = 0xB70B2C /* u32: 1 while this team's play-call screen is up */
  private const val SCREEN = 0xB70090 /* u32: 0 formations, 1 plays, 2 the defense's coverage */
  private const val COUNT = 0xB700A8 /* u32: items shown, 1 (formations) or 3 (plays) */
  private const val ITEMS = 0xB700B0 /* u32: the items, ITEM apart (X, A, B): records named by their first u32 */
  private const val ITEM = 0x2C
  private const val CALLER = 0xB70B4C /* the caller: +0 its playbook, +0x10 page ... */
  private const val PLAYBOOK_TAG = 0x59414C50 /* "PLAY", at the playbook object's +0xC */
  /* u32: the game's pause count (Start's menu), above 0 while paused; the
   * play-call screen stays "up" under the pause menu, whose buttons a tap
   * would then press */
  private const val PAUSED = 0xA8BE00

  /* the playbook's formations: FORMATION-byte records from the playbook object + FORMATIONS */
  private const val FORMATIONS = 0x134
  private const val FORMATION = 0xB4
  private const val MAX_FORMATIONS = 64

  enum class Screen { PACKAGES, FORMATIONS, PLAYS }

  /**
   * A player's place in the formation, in the game's centimetres: x across
   * (drawn as the game's play art does: its sign turned), y from the line
   * (negative behind it). [slot] is the record's high nibble: the place of
   * this player's mirror partner on a flipped play, 0xB none (the game's
   * 0x163C00, [PlayArt.keyPlace]). The line's partners are the line, so it
   * also tells the quarterback (0) and the offensive line (1 to 5).
   */
  data class Spot(val slot: Int, val x: Int, val y: Int, val button: Button? = null)

  /** The buttons a quarterback throws with, in the order a formation record names their receivers. */
  enum class Button { A, B, X, Y, L }

  /**
   * Which receiver each button throws to, by the player's place in the
   * record (0 to 10, the order of its eleven players). A formation record's
   * +8..+0xC name the receivers for A, B, X, Y and L, in that order, as those
   * places (not slot ids: the two differ in most formations, which is why
   * reading them as slots looked like a different order). Checked against
   * the game's own play art on the PC for all 25 offensive formations of a
   * playbook, Hail Mary, Clock, Punt and Field Goal (Nov 28; including Gun:
   * Pair Slot Left, whose B is the left slot). Empty on defense (0xFF).
   */
  fun receiverButtons(record: ByteArray): Map<Int, Button> {
    val places = (0 until 5).map { record[8 + it].toInt() and 0xFF }
    if (places.any { it !in 0 until 11 } || places.toSet().size != 5) return emptyMap()
    return places.withIndex().associate { (i, place) -> place to Button.entries[i] }
  }

  data class State(
    val team: Int,
    val screen: Screen,
    /** 0-based, of [pages] */
    val page: Int,
    val pages: Int,
    /** how deep in the game's stack of screens (0 the first) */
    val depth: Int,
    /** the formation within the page (formations screen), 0-based, of [subs] */
    val sub: Int,
    val subs: Int,
    /** the formation the plays belong to (plays screens; null on the favorites, whose plays have each their own) */
    val formation: String?,
    /** what each button picks: one formation, or the plays on X, A, B */
    val items: List<String>,
    /** the formation on show or the plays' formation, its eleven players (null if unread) */
    val spots: List<Spot>?,
    /** packages: each one's personnel, the counts of tight ends, running backs and wide receivers */
    val personnel: List<IntArray>? = null,
    /** plays: which are runs (the game's maroon bars; passes navy) */
    val runs: List<Boolean>? = null,
    /** plays: each card's play with its instructions, for its art ([PlayArt]) */
    val plays: List<PlayArt.Play?>? = null,
    /** the players on the field for the side shown, by place (jersey numbers, the key player's strip); null if unread */
    val players: List<Player?>? = null,
    /** the play flipped (the game's FLIP, Black): its art drawn mirrored */
    val flipped: Boolean = false,
    /** each card's own formation, where they differ (the audibles); else [spots] for all */
    val cardSpots: List<List<Spot>?>? = null,
    /** each card's own formation's name, where they differ (the audibles) */
    val cardFormations: List<String?>? = null,
    /** the audible page: its cards call the audibles (Y, then X, A or B) */
    val audible: Boolean = false,
    /** the ball's spot along the field, cm from midfield, and the way the offense goes (-1 or 1): the turf's lines and numbers */
    val ballZ: Float? = null,
    val direction: Int = -1,
    /** the ball's spot across the field, cm from its middle (a hash: about 282 either way): where the turf's middle is */
    val ballX: Float? = null,
    /** on defense: the package the offense chose (the game's OFFENSE CHOSE box): its name, then TE, RB, WR */
    val opponent: Pair<String, IntArray>? = null,
    /** the stadium and the teams' packs the game loaded: its end zones' art ([EndZones]) */
    val field: EndZones.Field? = null,
  ) {
    override fun equals(other: Any?): Boolean =
      other is State && team == other.team && screen == other.screen && depth == other.depth && page == other.page &&
        pages == other.pages && sub == other.sub && subs == other.subs && formation == other.formation &&
        items == other.items && spots == other.spots &&
        personnel?.map { it.toList() } == other.personnel?.map { it.toList() } && runs == other.runs &&
        plays == other.plays && players == other.players && flipped == other.flipped &&
        opponent?.first == other.opponent?.first && opponent?.second?.toList() == other.opponent?.second?.toList() &&
        cardSpots == other.cardSpots && cardFormations == other.cardFormations && audible == other.audible && ballZ == other.ballZ && direction == other.direction && ballX == other.ballX &&
        field == other.field

    override fun hashCode(): Int = items.hashCode() * 31 + page

    /** Card [card]'s key player, as the game's strip names him (NFL-15): his place by [PlayArt.keyPlace], his name from [players]. */
    fun keyPlayer(card: Int): Player? {
      val play = plays?.getOrNull(card) ?: return null
      val place = PlayArt.keyPlace(play, cardSpots?.getOrNull(card) ?: spots, flipped) ?: return null
      return players?.getOrNull(place)
    }

    /**
     * The player's favorites: the formation screen's last page holds a card
     * with no item (the game's FAVORITES; A opens it), and behind it a plays
     * screen with no formation (three favorite plays a page; the game draws
     * no formation for them either).
     */
    val favorites: Boolean
      get() = (screen == Screen.PLAYS && formation == null) || (screen == Screen.FORMATIONS && items == listOf(PlayCall.FAVORITES))
  }

  /** A player on the field: his last name and jersey number, from his roster record. */
  data class Player(val name: String, val number: Int)

  /** The favorites card's name (the game's own lettering of it is on the card's field). */
  const val FAVORITES = "Favorites"

  /**
   * The game is paused: Start's menu and every screen under it (Gamecast,
   * Replay, Options: the count stays 1 in each, device, Nov 29, 2026).
   */
  fun paused(m: GameMemory): Boolean = m.phys(PAUSED) >= 0 && m.u32(PAUSED) != 0

  /* the play clock: a pointer to it, f32 seconds left at +0x10 (PC, Dec 1, 2026; 2K5Remade's notes) */
  private const val PLAY_CLOCK = 0xE60294

  /** The play clock's seconds left (NFL-26), or null. */
  fun playClock(m: GameMemory): Float? = try {
    if (m.phys(PLAY_CLOCK) < 0) null else {
      val at = m.u32(PLAY_CLOCK)
      if (at == 0 || m.phys(at + 0x10) < 0) null else m.f32(at + 0x10).takeIf { it >= 0f && it < 100f }
    }
  } catch (e: IllegalArgumentException) {
    null
  }

  /** The play's phase (1 play calling, 2 at the line, 3 the snap, 4 the play, 5 the whistle, 6 the after-play scenes), or null. */
  fun phase(m: GameMemory): Int? = try {
    if (m.phys(PHASE) < 0) null else m.u32(PHASE)
  } catch (e: IllegalArgumentException) {
    null
  }

  /** The play-call screen shown now, or null (none up, the game paused, or the memory isn't NFL 2K5's). */
  fun read(m: GameMemory): State? = try {
    if (m.u32(PAUSED) != 0) null
    else (0..1).firstOrNull { m.u32(SHOWN + TEAM * it) == 1 }?.let { readTeam(m, it) }
  } catch (e: IllegalArgumentException) { /* not mapped: not in a game yet */
    null
  }

  private fun readTeam(m: GameMemory, team: Int): State? {
    val o = TEAM * team
    val caller = CALLER + o
    val book = m.u32(caller)
    if (book == 0 || m.phys(book + 0xC) < 0 || m.u32(book + 0xC) != PLAYBOOK_TAG) return null
    val depth = m.u32(SCREEN + o)
    if (depth !in 0..3) return null
    val count = m.u32(COUNT + o)
    if (count != 1 && count != 3) return null
    val screen = when {
      count == 1 -> Screen.FORMATIONS
      depth == 0 -> Screen.PACKAGES
      else -> Screen.PLAYS
    }
    val items = if (count == 1 && m.u32(ITEMS + o) == 0) listOf(FAVORITES)
    else (0 until count).map { name(m, m.u32(ITEMS + o + ITEM * it)) ?: return null }
    val record = when (screen) {
      Screen.FORMATIONS -> if (items[0] == FAVORITES) 0 else formationRecord(m, book, m.u32(ITEMS + o), items[0])
      Screen.PLAYS -> m.u32(caller + 0x30)
      Screen.PACKAGES -> 0
    }
    /* a play record's +5: the top bit set on a run (every run seen 0x80..0x86, every pass, play action too, 0x20..0x64) */
    val runs = if (screen == Screen.PLAYS) (0 until 3).map { k ->
      val rec = m.u32(ITEMS + o + ITEM * k)
      rec != 0 && m.phys(rec + 5) >= 0 && m.u8(rec + 5) and 0x80 != 0
    } else null
    val plays = if (screen == Screen.PLAYS) (0 until count).map { k -> play(m, m.u32(ITEMS + o + ITEM * k)) } else null
    val personnel = if (screen == Screen.PACKAGES) (0 until 3).map { personnel(m, m.u32(ITEMS + o + ITEM * it)) } else null
    return State(
      team = team,
      screen = screen,
      depth = depth,
      page = m.u8(caller + 0x10),
      pages = m.u8(caller + 0x11) + 1,
      sub = if (screen == Screen.FORMATIONS) m.u8(caller + 0x12) else 0,
      subs = if (screen == Screen.FORMATIONS) m.u8(caller + 0x13) + 1 else 1,
      formation = if (screen == Screen.PLAYS) name(m, m.u32(caller + 0x30)) else null,
      items = items,
      spots = spots(m, record),
      personnel = personnel,
      runs = runs,
      plays = plays,
      players = if (screen == Screen.PLAYS && record != 0) lineup(m, caller, m.u32(caller + PACKAGE)) ?: players(m, record) else players(m, record),
      flipped = m.u8(caller + FLIPPED) != 0,
      ballZ = ball(m),
      ballX = ballAcross(m),
      direction = direction(m),
      opponent = if (team == 1) offenseChose(m) else null,
      field = field(m),
    )
  }

  /*
   * The spot the play art builds from: a vec4 (x, y, z, 1), z the ball's
   * spot along the field in cm from midfield (Practice's Scrimmage Line:
   * 1828.8 at Home 30, 914.4 at Home 40, 0 at midfield, -3657.6 at Away
   * 10), and the field direction byte, the way the offense goes in z.
   */
  private const val BALL = 0xBDFBF0
  private const val DIRECTION = 0xBDFBE0

  private fun ball(m: GameMemory): Float? =
    if (m.phys(BALL + 8) < 0) null else m.f32(BALL + 8).takeIf { !it.isNaN() && kotlin.math.abs(it) <= 6000f }

  /* the same vec4's x: across the field (on the Duo, Nov 28, 2026: 281.94 with the ball on the hash the game's card shows on its right, the offense going -z) */
  private fun ballAcross(m: GameMemory): Float? =
    if (m.phys(BALL) < 0) null else m.f32(BALL).takeIf { !it.isNaN() && kotlin.math.abs(it) <= 2500f }

  /*
   * The files the game loaded for this game's field, built from its
   * default.xbe at 0x62D86 ("%sa%c%c.iff", "%sh%c%c.iff"): UTF-16 names, the
   * stadium's at STADIUM_FILE, the home team's pack at HOME_FILE, the
   * visitor's at AWAY_FILE (Practice: s32ad.iff, 13hdn.iff, 28adn.iff).
   */
  private const val STADIUM_FILE = 0xB306D0
  private const val HOME_FILE = 0xB30750
  private const val AWAY_FILE = 0xB30770

  fun field(m: GameMemory): EndZones.Field? =
    EndZones.Field.of(m.utf16(STADIUM_FILE, 16), m.utf16(HOME_FILE, 16), m.utf16(AWAY_FILE, 16))

  private fun direction(m: GameMemory): Int =
    if (m.phys(DIRECTION) < 0) -1 else if (m.u8(DIRECTION).toByte() > 0) 1 else -1

  /* the caller's +0x18: 1 while its play is flipped (found on the PC, Nov 28, 2026: Black on a plays page) */
  private const val FLIPPED = 0x18
  /* the game's phase: 1 play calling, 2 at the line before the snap */
  private const val PHASE = 0xB65C20
  /*
   * The calls in effect, per team (CALLS_TEAM apart): +0x18 the formation,
   * +0x1C the play (the defense's line call), +0x20 the defense's coverage,
   * from +0x84 the audibles X, A, B (12 bytes each: the play first).
   */
  private const val CALLS = 0xAABCD0
  private const val CALLS_TEAM = 0xD0

  /** At the line before the snap: a team's call, for the pre-snap page. */
  data class Line(
    val team: Int,
    val defense: Boolean,
    val formation: String?,
    /** the play called (the defense's coverage) */
    val call: String?,
    /** its art's instructions: the offense's play, the defense's coverage with its line call's rushes */
    val play: PlayArt.Play?,
    val spots: List<Spot>?,
    /** the audibles on X, A, B */
    val audibles: List<String>,
    /** the audibles' plays and their formations' spots, on X, A, B */
    val audiblePlays: List<PlayArt.Play?> = emptyList(),
    val audibleSpots: List<List<Spot>?> = emptyList(),
    /** the audibles' formations' names */
    val audibleFormations: List<String?> = emptyList(),
    val players: List<Player?>?,
    val flipped: Boolean,
    /** the ball's spot (cm from midfield) and the offense's way, as [State]'s */
    val ballZ: Float? = null,
    val direction: Int = -1,
    val ballX: Float? = null,
    val field: EndZones.Field? = null,
    /** the hot routes and pass blocks the game holds for the offense's receivers, by place (NFL-16) */
    val hot: Map<Int, Hot> = emptyMap(),
    /** the kicker on the field, if one is (a kick's unit: the last play names him, NFL-25) */
    val kicker: Player? = null,
  )

  /**
   * A hot route or pass block the game holds for a receiver at the line:
   * [kind] its entry in the game's table (0x50A150 + 8 kind), [legs] its
   * route's legs (op 0x12) as the game will run them.
   */
  data class Hot(val kind: Int, val legs: List<PlayArt.Node>) {
    /** the route it is (the stick's eight), or null for a pass block */
    val route: PreSnap.Route? get() = HOT_ROUTES.getOrNull(kind)
    val block: Boolean get() = kind == PASS_BLOCK
  }

  /*
   * The game's hot routes (found on the PC, Nov 29, 2026): a table of
   * (code, chain) entries in the play records' own format at HOT_TABLE,
   * one each for Speed Under, Speed Out, In, Out, Slant, Quick Corner, Stop
   * and Go, then the pass block (its stick map at 0xAABC94: up Go, up-in
   * Slant, in In, down-in Speed Under, down Stop, down-out Speed Out, out
   * Out, up-out Quick Corner). Go on the PC (`hot-pass-after`); the rest
   * from the table: unverified until the Duo. A player runs the entry his
   * player struct's +0x41C points at; the struct's pointer is the word 0x1C
   * below his place in the on-field array.
   */
  private const val HOT_TABLE = 0x50A150
  private const val PASS_BLOCK = 8
  private val HOT_ROUTES = listOf(
    PreSnap.Route.SPEED_UNDER, PreSnap.Route.SPEED_OUT, PreSnap.Route.IN, PreSnap.Route.OUT,
    PreSnap.Route.SLANT, PreSnap.Route.CORNER, PreSnap.Route.STOP, PreSnap.Route.GO,
  )
  private const val PLAYER_STRUCT = 0x1C
  private const val ASSIGNMENT = 0x41C

  /** The offense's hot routes and pass blocks the game holds now, by place. */
  private fun hotRoutes(m: GameMemory): Map<Int, Hot> {
    val base = onField(m, defense = false) ?: return emptyMap()
    val out = LinkedHashMap<Int, Hot>()
    for (k in 0 until 11) {
      val at = base - ONFIELD_STEP * k - PLAYER_STRUCT
      if (m.phys(at) < 0) continue
      val struct = m.u32(at)
      if (struct == 0 || m.phys(struct + ASSIGNMENT) < 0) continue
      val entry = m.u32(struct + ASSIGNMENT) - HOT_TABLE
      if (entry < 0 || entry % 8 != 0 || entry / 8 > PASS_BLOCK) continue
      if (m.phys(HOT_TABLE + entry + 4) < 0) continue
      out[k] = Hot(entry / 8, chain(m, m.u32(HOT_TABLE + entry + 4)).filter { it.op == 0x12 })
    }
    return out
  }

  /** Team [team]'s call at the line, or null (not at the line, paused, or not NFL 2K5's memory). */
  fun readLine(m: GameMemory, team: Int): Line? = try {
    if (m.phys(PHASE) < 0 || m.u32(PAUSED) != 0 || m.u32(PHASE) != 2) null else line(m, team)
  } catch (e: IllegalArgumentException) {
    null
  }

  private fun line(m: GameMemory, team: Int): Line? {
    val b = CALLS + CALLS_TEAM * team
    val form = m.u32(b + 0x18)
    if (form == 0 || m.phys(form) < 0) return null
    val rec = ByteArray(FORMATION)
    if (!m.read(form, rec)) return null
    val spots = formationSpots(rec) ?: return null
    val defense = spots.all { it.y >= 0 }
    val first = play(m, m.u32(b + 0x1C))
    val play = if (!defense) first else {
      /* the coverage's instructions, the line call's rushes where the coverage has none */
      val cover = play(m, m.u32(b + 0x20))
      if (cover == null || first == null) cover ?: first
      else cover.copy(chains = cover.chains.mapIndexed { i, c ->
        if (c.any { it.op == 0x0B || it.op == 0x0D || it.op == 0x0E }) c else first.chains[i]
      })
    }
    return Line(
      team = team,
      defense = defense,
      formation = name(m, form),
      call = name(m, m.u32(b + if (defense) 0x20 else 0x1C)),
      play = play,
      spots = spots,
      audibles = (0 until 3).map { name(m, m.u32(b + 0x84 + 12 * it)) ?: "" },
      audiblePlays = (0 until 3).map { play(m, m.u32(b + 0x84 + 12 * it)) },
      audibleFormations = (0 until 3).map { k -> m.u32(b + 0x84 + 12 * k + 8).let { f -> if (f != 0 && m.phys(f) >= 0) name(m, f) else null } },
      audibleSpots = (0 until 3).map { k ->
        val f = m.u32(b + 0x84 + 12 * k + 8)
        val r = ByteArray(FORMATION)
        if (f != 0 && m.phys(f) >= 0 && m.read(f, r)) formationSpots(r) else null
      },
      players = players(m, form),
      flipped = (CALLER + TEAM * team + FLIPPED).let { m.phys(it) >= 0 && m.u8(it) != 0 },
      ballZ = ball(m),
      ballX = ballAcross(m),
      direction = direction(m),
      field = field(m),
      kicker = kicker(m),
      hot = if (defense) emptyMap() else hotRoutes(m),
    )
  }

  /*
   * The players on the field: two arrays of eleven player objects, 0x50
   * bytes apart, place 0 at ONFIELD and each next place 0x50 lower; each
   * object's first word points at the player's roster record (0x54 bytes:
   * +0x14 the last name, UTF-16; +0x20 the jersey number, 7 bits from bit
   * 3; +0x35 the position, 0 a quarterback). Found on the PC (Nov 28, 2026):
   * the offense's at the first, the defense's at the second; which is whose
   * is told by place 0's position (the offense's is its quarterback).
   */
  private val ONFIELD = intArrayOf(0xB3F62C, 0xB3F2BC)
  private const val ONFIELD_STEP = 0x50

  private fun players(m: GameMemory, record: Int): List<Player?>? {
    if (record == 0) return null
    val b = ByteArray(FORMATION)
    if (!m.read(record, b)) return null
    val defense = formationSpots(b)?.all { it.y >= 0 } ?: return null
    val base = onField(m, defense) ?: return null
    return (0 until 11).map { player(m, m.u32(base - ONFIELD_STEP * it)) }
  }

  /**
   * The kicker on the field: the player in either on-field array whose roster
   * position is K (+0x35 = 1). On a kick he stands at place 0 of the kicking
   * unit, the quarterback holding (device, Nov 30, 2026: the PAT's line in
   * `td4`, Cundiff K at place 0; a kickoff's in `stats1`). Null when none is.
   */
  fun kicker(m: GameMemory): Player? = try {
    ONFIELD.asSequence().flatMap { base -> (0 until 11).asSequence().map { base - ONFIELD_STEP * it } }
      .filter { m.phys(it) >= 0 }
      .map { m.u32(it) }
      .firstOrNull { rec -> rec != 0 && m.phys(rec + 0x35) >= 0 && m.u8(rec + 0x35) == KICKER }
      ?.let { player(m, it) }
  } catch (e: IllegalArgumentException) {
    null
  }

  /** A roster record's position byte for a kicker (0 QB, 1 K, 2 P, ...). */
  private const val KICKER = 1

  /** The on-field array of the offense (its place 0 a quarterback) or the defense, or null. */
  private fun onField(m: GameMemory, defense: Boolean): Int? = ONFIELD.firstOrNull { base ->
    if (m.phys(base) < 0 || m.phys(base - ONFIELD_STEP * 10) < 0) return@firstOrNull false
    val qb = m.u32(base)
    qb != 0 && m.phys(qb + 0x35) >= 0 && (m.u8(qb + 0x35) == 0) == !defense
  }

  /*
   * The lineup the game builds for a personnel package (found on the PC,
   * Nov 29, 2026, from its code at 0xE8410 and 0xE7530): the package record's
   * +5 + i is place i's player as a code, low 5 bits the position, high 3 the
   * depth k. Each position has one or two depth charts (the game's table at
   * 0x4F5930); with one, the player is its k-th; with two, chart A's k / 2
   * for an even k and chart B's k / 2 for an odd. A team struct holds its
   * roster list at +0 and its charts from +0x9C (chart c's first byte; it
   * ends where c + 1 starts), each byte an index into the roster list. The
   * caller's -4 is its team's roster list, which names its struct.
   */
  private val TEAMS = intArrayOf(0xB336F4, 0xB33A28)
  private const val PACKAGE = 0x2C
  private const val CHARTS = 0x9C
  private const val CHART_COUNT = 28
  private val POSITION_CHARTS = arrayOf(
    0 to 0, 23 to 23, 24 to 24, 25 to 25, 26 to 27, 6 to 7, 10 to 10, 8 to 9, 3 to 3, 4 to 5,
    1 to 1, 2 to 2, 11 to 12, 13 to 14, 17 to 18, 15 to 16, 19 to 19, 20 to 20, 21 to 22,
  )

  /** Which chart and which entry of it a package code's player is: null for a position the table hasn't. */
  internal fun chartOf(code: Int): Pair<Int, Int>? {
    val (a, b) = POSITION_CHARTS.getOrNull(code and 0x1F) ?: return null
    val k = code ushr 5
    return if (a == b) a to k else (if (k and 1 == 0) a else b) to (k ushr 1)
  }

  private fun lineup(m: GameMemory, caller: Int, pkg: Int): List<Player?>? {
    if (pkg == 0 || m.phys(pkg + 0xF) < 0 || m.phys(caller - 4) < 0) return null
    val roster = m.u32(caller - 4)
    if (roster == 0) return null
    val team = TEAMS.firstOrNull { m.phys(it + CHARTS + 4 * CHART_COUNT) >= 0 && m.u32(it) == roster } ?: return null
    val players = (0 until 11).map { i ->
      val (chart, j) = chartOf(m.u8(pkg + 5 + i)) ?: return null
      val start = m.u32(team + CHARTS + 4 * chart)
      val end = m.u32(team + CHARTS + 4 * (chart + 1))
      if (j >= end - start || m.phys(start + j) < 0) null
      else m.u8(start + j).takeIf { it != 0xFF }?.let { idx -> roster + 4 * idx }?.takeIf { m.phys(it) >= 0 }?.let { player(m, m.u32(it)) }
    }
    return players.takeIf { p -> p.count { it != null } >= 9 }
  }

  private fun player(m: GameMemory, rec: Int): Player? {
    if (rec == 0 || m.phys(rec) < 0 || m.phys(rec + 0x54) < 0) return null
    val name = m.u32(rec + 0x14).takeIf { it != 0 }?.let { m.utf16(it, 24) } ?: return null
    return Player(name, (m.u16(rec + 0x20) ushr 3) and 0x7F)
  }

  /**
   * A play record: its name, its flags (+4), and from +8 eleven (code,
   * pointer) pairs by place, each pointer a chain of 8-byte instructions
   * ending at the one with bit 1 of its flags set ([PlayArt]).
   */
  private fun play(m: GameMemory, rec: Int): PlayArt.Play? {
    if (rec == 0 || m.phys(rec) < 0) return null
    val chains = (0 until 11).map { k -> chain(m, m.u32(rec + 12 + 8 * k)) }
    return PlayArt.Play(name(m, rec) ?: "", m.u32(rec + 4), chains, (0 until 11).map { m.u32(rec + 8 + 8 * it) })
  }

  /** A chain of 8-byte instructions from [p], to the one with bit 1 of its flags set (at most [MAX_NODES]). */
  private fun chain(m: GameMemory, p: Int): List<PlayArt.Node> {
    val nodes = ArrayList<PlayArt.Node>()
    if (p == 0 || m.phys(p) < 0) return nodes
    for (i in 0 until MAX_NODES) {
      val a = p + 8 * i
      if (m.phys(a) < 0) break
      val flags = m.u8(a + 1)
      nodes += PlayArt.Node(m.u8(a), flags, m.u32(a + 4))
      if (flags and 2 != 0) break
    }
    return nodes
  }

  private const val MAX_NODES = 40

  /**
   * The personnel package caller [team] chose (its calls' +0x14, as at the
   * line: on defense the offense's, shown by the game in its OFFENSE CHOSE
   * box), its name and counts; null before it chose. `unverified` during
   * play calling (seen at the line on the PC): logged on the Duo.
   */
  /**
   * The offense's package while the defense calls: of the two callers'
   * +0x14, the one with offensive players in it (on the Duo the first
   * caller's held the defense's own 4-3, no TE, RB or WR).
   */
  private fun offenseChose(m: GameMemory): Pair<String, IntArray>? =
    (0..1).mapNotNull { chosen(m, it) }.firstOrNull { it.second.sum() > 0 }

  /** Both callers' +0x14 packages, for the log (checking which is the offense's on the Duo). */
  fun chosenBoth(m: GameMemory): String = try {
    (0..1).joinToString { t -> chosen(m, t)?.let { "${it.first} ${it.second.toList()}" } ?: "none" }
  } catch (e: IllegalArgumentException) {
    "unreadable"
  }

  private fun chosen(m: GameMemory, team: Int): Pair<String, IntArray>? {
    val at = CALLS + CALLS_TEAM * team + 0x14
    if (m.phys(at) < 0) return null
    val rec = m.u32(at)
    if (rec == 0 || m.phys(rec) < 0) return null
    val name = name(m, rec) ?: return null
    return name to personnel(m, rec)
  }

  /**
   * A personnel package's counts (tight ends, running backs, wide receivers)
   * from its record: the name's pointer, an id byte, then a position code a
   * player (low 5 bits the position: 0x08 a tight end, 0x09 a wide receiver,
   * 0x0A a halfback, 0x0B a fullback; the high bits number a second or third).
   */
  private fun personnel(m: GameMemory, record: Int): IntArray {
    val n = IntArray(3)
    if (record == 0 || m.phys(record) < 0) return n
    for (i in 5 until 16) when (m.u8(record + i) and 0x1F) {
      0x08 -> n[0]++
      0x0A, 0x0B -> n[1]++
      0x09 -> n[2]++
    }
    return n
  }

  /**
   * The formations screen's item is the formation's record on offense, its
   * personnel group's on defense (one formation a page there): then the
   * playbook's formation of the same name.
   */
  private fun formationRecord(m: GameMemory, book: Int, item: Int, name: String): Int {
    val first = book + FORMATIONS
    if (item >= first && item < first + FORMATION * MAX_FORMATIONS && (item - first) % FORMATION == 0) return item
    for (i in 0 until MAX_FORMATIONS) {
      val rec = first + FORMATION * i
      val n = name(m, rec) ?: return 0
      if (n == name) return rec
    }
    return 0
  }

  /** A formation record's eleven players, from the game's memory ([formationSpots]). */
  private fun spots(m: GameMemory, rec: Int): List<Spot>? {
    if (rec == 0 || m.phys(rec) < 0) return null
    val b = ByteArray(FORMATION)
    if (!m.read(rec, b)) return null
    return formationSpots(b)
  }

  /**
   * A formation record's eleven players: from +0x1A, 14 bytes each (a 0,
   * the slot id in the high nibble, 3 x, 3 y; the first variant is the one
   * drawn); its receivers' buttons from [receiverButtons]. Null if it isn't
   * one (a player's first byte not 0).
   */
  internal fun formationSpots(b: ByteArray): List<Spot>? {
    if (b.size < FORMATION) return null
    fun s16(o: Int) = ((b[o].toInt() and 0xFF) or (b[o + 1].toInt() shl 8)).toShort().toInt()
    val buttons = receiverButtons(b)
    return (0 until 11).map { i ->
      val o = 0x1A + 14 * i
      if (b[o].toInt() != 0) return null
      Spot((b[o + 1].toInt() and 0xFF) shr 4, -s16(o + 2), s16(o + 8), buttons[i])
    }
  }

  /** A record's name: its first u32 points to it (UTF-16). */
  private fun name(m: GameMemory, record: Int): String? {
    if (record == 0 || m.phys(record) < 0) return null
    val s = m.u32(record)
    if (s == 0 || m.phys(s) < 0) return null
    return m.utf16(s, 48)
  }
}
