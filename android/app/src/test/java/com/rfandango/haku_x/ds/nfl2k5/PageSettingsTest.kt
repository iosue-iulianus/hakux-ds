package com.rfandango.haku_x.ds.nfl2k5

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The page's own settings (rule NFL-24): their defaults, a choice, and how they are kept. */
class PageSettingsTest {
  @Test
  fun blackByDefault() {
    assertEquals(PageSettings.Scheme.BLACK, PageSettings().scheme)
    assertEquals(listOf("Black", "Navy"), PageSettings.SCHEME.choices)
  }

  @Test
  fun aChoiceHoldsAndSaysWhetherItChanged() {
    val s = PageSettings()
    assertTrue(s.choose(PageSettings.SCHEME, 1))
    assertEquals(PageSettings.Scheme.NAVY, s.scheme)
    assertFalse(s.choose(PageSettings.SCHEME, 1))
  }

  @Test(expected = IllegalArgumentException::class)
  fun noChoiceOutsideTheList() {
    PageSettings().choose(PageSettings.SCHEME, 2)
  }

  @Test
  fun keptByNameForTheNextGame() {
    val saved = HashMap<String, String>()
    val s = PageSettings()
    s.choose(PageSettings.SCHEME, 1)
    s.save { k, v -> saved[k] = v }
    assertEquals(mapOf("scheme" to "Navy", "clock_warning" to "Both"), saved)
    val next = PageSettings()
    next.load { saved[it] }
    assertEquals(PageSettings.Scheme.NAVY, next.scheme)
  }

  @Test
  fun anUnknownSavedValueKeepsTheDefault() {
    val s = PageSettings()
    s.load { if (it == "scheme") "Plaid" else null }
    assertEquals(PageSettings.Scheme.BLACK, s.scheme)
  }

  @Test
  fun everySettingHasAKeyANameAndChoices() {
    assertEquals(PageSettings.all.size, PageSettings.all.map { it.key }.toSet().size)
    for (s in PageSettings.all) assertTrue(s.key.isNotEmpty() && s.label.isNotEmpty() && s.choices.size >= 2 && ':' !in s.key)
  }

  @Test
  fun thePlayClockWarningFlashesAndVibratesByDefault() {
    /* NFL-26 */
    val s = PageSettings()
    assertEquals(PageSettings.ClockWarning.FLASH_VIBRATE, s.clockWarning)
    s.load { k -> if (k == PageSettings.CLOCK_WARNING.key) "Off" else null }
    assertEquals(PageSettings.ClockWarning.OFF, s.clockWarning)
    assertEquals(PageSettings.Scheme.BLACK, s.scheme)
  }
}
