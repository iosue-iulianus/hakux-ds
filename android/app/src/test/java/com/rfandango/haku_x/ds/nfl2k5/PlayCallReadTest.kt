package com.rfandango.haku_x.ds.nfl2k5

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The play-call reader (rule NFL-1 to NFL-5) on guest memory built in the
 * test, laid out as the USA release keeps it: the shown flag, the screen,
 * the items and their records, the caller with its playbook.
 */
class PlayCallReadTest {
  private val book = 0x00B75A40
  private val names = 0x00C00000
  private val records = 0x00C10000
  private var nextName = names

  private fun name(ram: GuestRam, s: String): Int {
    val at = nextName
    ram.utf16(at, s)
    nextName += 2 * s.length + 2 + 2
    return at
  }

  /** A guest with team [team]'s play-call screen up: [items] its cards (record addresses), [screen] the depth. */
  private fun guest(team: Int = 0, screen: Int, items: List<Int>, page: Int = 0, pages: Int = 1): GuestRam {
    val o = 0xD14 * team
    val ram = GuestRam()
    ram.u32(0xA8BE00, 0) /* not paused */
    ram.u32(0xB70B2C + o, 1)
    ram.u32(0xB70090 + o, screen)
    ram.u32(0xB700A8 + o, items.size)
    items.forEachIndexed { k, rec -> ram.u32(0xB700B0 + o + 0x2C * k, rec) }
    ram.u32(0xB70B4C + o, book)
    ram.u32(book + 0xC, 0x59414C50) /* "PLAY" */
    ram.u8(0xB70B4C + o + 0x10, page)
    ram.u8(0xB70B4C + o + 0x11, pages - 1)
    return ram
  }

  /** A play record: its name, its +5 (bit 7 a run). */
  private fun play(ram: GuestRam, at: Int, s: String, run: Boolean): Int {
    ram.u32(at, name(ram, s))
    ram.u8(at + 5, if (run) 0x80 else 0x22)
    return at
  }

  /** A formation record: name, the receivers' places for A, B, X, Y, L, eleven players (I Pro's). */
  private fun formation(ram: GuestRam, at: Int, s: String): Int {
    ram.u32(at, name(ram, s))
    listOf(10, 7, 9, 6, 8).forEachIndexed { i, p -> ram.u8(at + 8 + i, p) }
    val players = listOf(0 to (-5 to -185), 1 to (304 to 0), 2 to (-304 to 0), 3 to (0 to 0), 4 to (152 to 0), 5 to (-152 to 0),
      6 to (457 to 0), 8 to (1371 to -219), 7 to (-1371 to 0), 9 to (0 to -502), 10 to (0 to -731))
    players.forEachIndexed { i, (slot, xy) ->
      val o = at + 0x1A + 14 * i
      ram.u8(o + 1, (slot shl 4) or 3)
      ram.u16(o + 2, -xy.first)
      ram.u16(o + 8, xy.second)
    }
    return at
  }

  @Test
  fun offensePlays() {
    val ram = guest(screen = 1, items = listOf(records, records + 0x60, records + 0xC0), page = 1, pages = 4)
    play(ram, records, "90 Z Speed Under", run = false)
    play(ram, records + 0x60, "Strong Iso", run = true)
    play(ram, records + 0xC0, "50 Double Post", run = false)
    ram.u32(0xB70B4C + 0x30, formation(ram, book + 0x134 + 0xB4 * 10, "I Pro"))
    val s = PlayCall.read(ram.memory())!!
    assertEquals(PlayCall.Screen.PLAYS, s.screen)
    assertEquals(listOf("90 Z Speed Under", "Strong Iso", "50 Double Post"), s.items)
    assertEquals(listOf(false, true, false), s.runs)
    assertEquals("I Pro", s.formation)
    assertEquals(1, s.page)
    assertEquals(4, s.pages)
    assertEquals(11, s.spots!!.size)
    assertEquals(PlayCall.Button.A, s.spots!!.single { it.slot == 10 }.button)
  }

  /** A roster record: last name, jersey number, position (0 a quarterback). */
  private fun rosterRecord(ram: GuestRam, at: Int, last: String, number: Int, position: Int): Int {
    ram.u32(at + 0x14, name(ram, last))
    ram.u16(at + 0x20, number shl 3)
    ram.u8(at + 0x35, position)
    return at
  }

  @Test
  fun thePlayersOnTheFieldTheirNumbersAndTheKeyPlayer() {
    val ram = guest(screen = 1, items = listOf(records, records + 0x60, records + 0xC0))
    for (k in 0 until 3) play(ram, records + 0x60 * k, "Play $k", run = false)
    ram.u32(0xB70B4C + 0x30, formation(ram, book + 0x134 + 0xB4 * 10, "I Pro"))
    // the offense's eleven in the second array (which array is whose is told by place 0's position)
    val roster = 0x00B30000
    val names = listOf("Brady" to 12, "Light" to 72, "Ashworth" to 68, "Koppen" to 67, "Hochstein" to 71, "Andruzzi" to 63,
      "Fauria" to 88, "Brown" to 80, "Branch" to 83, "McCrary" to 44, "Dillon" to 28)
    names.forEachIndexed { p, (n, num) ->
      ram.u32(0xB3F2BC - 0x50 * p, rosterRecord(ram, roster + 0x54 * p, n, num, if (p == 0) 0 else 9))
    }
    // a defense in the first: its place 0 a lineman
    ram.u32(0xB3F62C, rosterRecord(ram, roster + 0x54 * 20, "Daniels", 93, 16))
    val s = PlayCall.read(ram.memory())!!
    assertEquals(PlayCall.Player("Brady", 12), s.players!![0])
    assertEquals(PlayCall.Player("Dillon", 28), s.players!![10])
    assertEquals(listOf(72, 68, 67, 71, 63), s.players!!.subList(1, 6).map { it!!.number })
  }

  /**
   * Team struct [team]'s roster list and depth charts (each chart a list of
   * indices into [roster]), and the roster list's address at the caller's -4.
   */
  private fun depthCharts(ram: GuestRam, team: Int, caller: Int, list: Int, roster: List<Int>, charts: Map<Int, List<Int>>) {
    roster.forEachIndexed { i, rec -> ram.u32(list + 4 * i, rec) }
    ram.u32(team, list)
    ram.u32(caller - 4, list)
    var at = team + 0xC
    for (c in 0..28) {
      ram.u32(team + 0x9C + 4 * c, at)
      charts[c]?.forEach { ram.u8(at++, it) }
    }
  }

  @Test
  fun aBrowsedFormationsPlayersFromItsPackageAndTheDepthCharts() {
    // NFL-15: the plays screen of a formation other than the one on the field (o-split-p1: Split Jokers browsed,
    // Base Bunch in effect): its players are the package's, by the depth charts, not the on-field arrays'
    val ram = guest(screen = 1, items = listOf(records, records + 0x60, records + 0xC0))
    for (k in 0 until 3) play(ram, records + 0x60 * k, "Play $k", run = false)
    ram.u32(0xB70B4C + 0x30, formation(ram, book + 0x134 + 0xB4 * 10, "Split Jokers"))
    val roster = 0x00B30000
    val people = listOf("Brady" to 12, "Light" to 72, "Ashworth" to 68, "Koppen" to 67, "Hochstein" to 71, "Andruzzi" to 63,
      "Fauria" to 88, "Graham" to 82, "Branch" to 83, "Brown" to 80, "McCrary" to 44, "Dillon" to 28)
    val recs = people.mapIndexed { i, (n, num) -> rosterRecord(ram, roster + 0x54 * i, n, num, if (i == 0) 0 else 9) }
    // the charts by roster index: QB 0, HB 1, FB 2, TE 3, WR 4 and 5, T 6 and 7, G 8 and 9, C 10
    depthCharts(ram, 0xB336F4, 0xB70B4C, 0x00B30864, recs, mapOf(
      0 to listOf(0), 1 to listOf(11), 2 to listOf(10), 3 to listOf(6, 7), 4 to listOf(8, 9), 5 to listOf(9, 8),
      6 to listOf(1, 2), 7 to listOf(2, 1), 8 to listOf(4, 5), 9 to listOf(5, 4), 10 to listOf(3),
    ))
    // Jokers: QB, T, T, C, G, G, TE 2, WR 1, TE 1, FB, HB
    val jokers = 0x00B7F38C
    ram.u32(jokers, name(ram, "Jokers"))
    listOf(0x00, 0x05, 0x25, 0x06, 0x07, 0x27, 0x28, 0x09, 0x08, 0x0B, 0x0A).forEachIndexed { i, c -> ram.u8(jokers + 5 + i, c) }
    // the lineup on the field: Base Bunch's (Brown at place 7)
    listOf(0, 1, 2, 3, 4, 5, 6, 9, 8, 10, 11).forEachIndexed { p, i -> ram.u32(0xB3F62C - 0x50 * p, recs[i]) }
    ram.u32(0xB3F2BC, rosterRecord(ram, roster + 0x54 * 20, "Daniels", 93, 16))
    assertEquals("the on-field arrays without a package", PlayCall.Player("Brown", 80), PlayCall.read(ram.memory())!!.players!![7])
    ram.u32(0xB70B4C + 0x2C, jokers)
    val s = PlayCall.read(ram.memory())!!
    assertEquals(listOf("Brady", "Light", "Ashworth", "Koppen", "Hochstein", "Andruzzi", "Graham", "Branch", "Fauria", "McCrary", "Dillon"),
      s.players!!.map { it!!.name })
    // a package naming a player no chart holds: the on-field arrays again
    ram.u8(jokers + 5 + 7, 0x89)
    ram.u8(jokers + 5 + 8, 0x48)
    ram.u8(jokers + 5 + 9, 0x2B)
    assertEquals(PlayCall.Player("Brown", 80), PlayCall.read(ram.memory())!!.players!![7])
  }

  @Test
  fun aPackageCodesChartAndEntry() {
    // one chart (the quarterback, 0x00): its k-th; two (the wide receivers, 0x09: charts 4 and 5): A's k / 2 for an even k, B's for an odd
    assertEquals(0 to 2, PlayCall.chartOf(0x40))
    assertEquals(4 to 0, PlayCall.chartOf(0x09))
    assertEquals(5 to 0, PlayCall.chartOf(0x29))
    assertEquals(4 to 1, PlayCall.chartOf(0x49))
    assertEquals(5 to 1, PlayCall.chartOf(0x69))
    assertEquals(19 to 0, PlayCall.chartOf(0x10)) // the free safety
    assertEquals(20 to 0, PlayCall.chartOf(0x11)) // the strong safety
    assertNull(PlayCall.chartOf(0x1F))
  }

  @Test
  fun aFlippedPlay() {
    val ram = guest(screen = 1, items = listOf(records, records + 0x60, records + 0xC0))
    for (k in 0 until 3) play(ram, records + 0x60 * k, "Play $k", run = false)
    ram.u32(0xB70B4C + 0x30, formation(ram, book + 0x134 + 0xB4 * 10, "I Pro"))
    assertEquals(false, PlayCall.read(ram.memory())!!.flipped)
    ram.u8(0xB70B4C + 0x18, 1)
    assertEquals(true, PlayCall.read(ram.memory())!!.flipped)
  }

  @Test
  fun theCallAtTheLine() {
    // the game at the line (phase 2): team 0's formation, play and audibles in its calls block
    val ram = GuestRam()
    ram.u32(0xA8BE00, 0)
    ram.u32(0xB65C20, 2)
    val form = formation(ram, book + 0x134, "I Pro")
    val calls = 0xAABCD0
    ram.u32(calls + 0x18, form)
    ram.u32(calls + 0x1C, play(ram, records, "Weak Iso", run = true))
    listOf("90 Double Out", "Weak Iso", "50 X/Z Verticals").forEachIndexed { k, n -> ram.u32(calls + 0x84 + 12 * k, play(ram, records + 0x60 * (k + 1), n, run = false)) }
    val l = PlayCall.readLine(ram.memory(), 0)!!
    assertEquals("I Pro", l.formation)
    assertEquals("Weak Iso", l.call)
    assertEquals(false, l.defense)
    assertEquals(listOf("90 Double Out", "Weak Iso", "50 X/Z Verticals"), l.audibles)
    assertEquals(listOf("90 Double Out", "Weak Iso", "50 X/Z Verticals"), l.audiblePlays.map { it!!.name })
    assertEquals(true, l.play!!.run)
    ram.u32(0xB65C20, 1)
    assertNull("not at the line", PlayCall.readLine(ram.memory(), 0))
  }

  @Test
  fun theHotRoutesTheGameHoldsAtTheLine() {
    // NFL-16, read back: each player's struct (the word 0x1C below his place in the on-field array) +0x41C points at
    // the (code, chain) entry he runs: the play's own, or the game's hot-route table (0x50A150 + 8 r)
    val ram = GuestRam()
    ram.u32(0xA8BE00, 0)
    ram.u32(0xB65C20, 2)
    val calls = 0xAABCD0
    ram.u32(calls + 0x18, formation(ram, book + 0x134, "I Pro"))
    val call = play(ram, records, "90 Double Out", run = false)
    ram.u32(calls + 0x1C, call)
    val roster = 0x00B30000
    for (k in 0 until 11) {
      ram.u32(0xB3F62C - 0x50 * k, rosterRecord(ram, roster + 0x54 * k, "P$k", k, if (k == 0) 0 else 3))
      val struct = 0x00BF1A60 + 0x590 * k
      ram.u32(0xB3F62C - 0x50 * k - 0x1C, struct)
      ram.u32(struct + 0x41C, call + 8 + 8 * k)
    }
    assertEquals(emptyMap<Int, PlayCall.Hot>(), PlayCall.readLine(ram.memory(), 0)!!.hot)
    // B (place 7) given Go: the table's entry 7, its chain a start and one 75 ft leg up
    val go = 0x00AABBF8
    ram.u32(0x50A150 + 8 * 7, 0x11012).u32(0x50A150 + 8 * 7 + 4, go)
    ram.u8(go, 0x01).u8(go + 1, 0x08).u32(go + 4, 0x80400301.toInt())
    ram.u8(go + 8, 0x12).u8(go + 9, 0x0E).u32(go + 12, 0x8BF00010.toInt())
    ram.u32(0x00BF1A60 + 0x590 * 7 + 0x41C, 0x50A150 + 8 * 7)
    // and Y (place 6) a pass block: entry 8
    ram.u32(0x50A150 + 8 * 8, 0x14012).u32(0x50A150 + 8 * 8 + 4, 0x00AABC08)
    ram.u8(0x00AABC08, 0x11).u8(0x00AABC09, 0x0E)
    ram.u32(0x00BF1A60 + 0x590 * 6 + 0x41C, 0x50A150 + 8 * 8)
    val hot = PlayCall.readLine(ram.memory(), 0)!!.hot
    assertEquals(setOf(6, 7), hot.keys)
    assertEquals(PreSnap.Route.GO, hot.getValue(7).route)
    assertEquals(listOf(PlayArt.Node(0x12, 0x0E, 0x8BF00010.toInt())), hot.getValue(7).legs)
    assertTrue(hot.getValue(6).block)
    // an entry past the table's pass block (the defense's) is no hot route
    ram.u32(0x00BF1A60 + 0x590 * 6 + 0x41C, 0x50A150 + 8 * 9)
    assertEquals(setOf(7), PlayCall.readLine(ram.memory(), 0)!!.hot.keys)
  }

  @Test
  fun aFormationAlone() {
    val rec = book + 0x134
    val ram = guest(screen = 0, items = listOf(rec))
    formation(ram, rec, "I Pro")
    ram.u8(0xB70B4C + 0x12, 2)
    ram.u8(0xB70B4C + 0x13, 5)
    val s = PlayCall.read(ram.memory())!!
    assertEquals(PlayCall.Screen.FORMATIONS, s.screen)
    assertEquals(listOf("I Pro"), s.items)
    assertEquals(2, s.sub)
    assertEquals(6, s.subs)
  }

  @Test
  fun packagesWithTheirPersonnel() {
    val ram = guest(screen = 0, items = listOf(records, records + 0x10, records + 0x20))
    val codes = listOf(
      listOf(0x00, 0x05, 0x06, 0x07, 0x05, 0x07, 0x08, 0x0A, 0x0B, 0x09, 0x29), /* 1 TE, 2 RB, 2 WR */
      listOf(0x00, 0x05, 0x06, 0x07, 0x05, 0x07, 0x08, 0x28, 0x0A, 0x09, 0x29), /* 2 TE, 1 RB, 2 WR */
      listOf(0x00, 0x05, 0x06, 0x07, 0x05, 0x07, 0x09, 0x29, 0x49, 0x0A, 0x69), /* 0 TE, 1 RB, 4 WR */
    )
    codes.forEachIndexed { k, c ->
      val at = records + 0x10 * k
      ram.u32(at, name(ram, "Package $k"))
      c.forEachIndexed { i, v -> ram.u8(at + 5 + i, v) }
    }
    val s = PlayCall.read(ram.memory())!!
    assertEquals(PlayCall.Screen.PACKAGES, s.screen)
    assertEquals(listOf(listOf(1, 2, 2), listOf(2, 1, 2), listOf(0, 1, 4)), s.personnel!!.map { it.toList() })
  }

  @Test
  fun theSecondTeamsScreen() {
    val ram = guest(team = 1, screen = 2, items = listOf(records, records + 0x60, records + 0xC0))
    for (k in 0 until 3) play(ram, records + 0x60 * k, "Cover $k", run = false)
    val s = PlayCall.read(ram.memory())!!
    assertEquals(1, s.team)
    assertEquals(PlayCall.Screen.PLAYS, s.screen)
    assertEquals(null, s.formation)
    assertTrue("no formation: the favorites' look", s.favorites)
  }

  @Test
  fun nothingWhilePausedOrHidden() {
    val ram = guest(screen = 1, items = listOf(records))
    play(ram, records, "One", run = false)
    ram.u32(0xA8BE00, 1)
    assertNull("paused", PlayCall.read(ram.memory()))
    ram.u32(0xA8BE00, 0)
    ram.u32(0xB70B2C, 0)
    assertNull("not shown", PlayCall.read(ram.memory()))
  }

  @Test
  fun notThisGamesMemory() {
    val ram = guest(screen = 1, items = listOf(records, records, records))
    ram.u32(book + 0xC, 0) /* no playbook tag */
    assertNull(PlayCall.read(ram.memory()))
    assertNull(PlayCall.read(GuestRam().memory()))
  }
}
