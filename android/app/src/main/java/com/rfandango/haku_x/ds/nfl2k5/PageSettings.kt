package com.rfandango.haku_x.ds.nfl2k5

/**
 * The page's own settings (rule NFL-24), opened from the pause page: each a
 * row of choices. Pure (no Android storage here): the page loads and saves
 * them as strings through [load] and [save], into the app's own
 * preferences. A setting added later is one more [Setting] in [all].
 */
class PageSettings {
  /** A setting: its key in the preferences, its name on the page, its choices (the first the default). */
  data class Setting(val key: String, val label: String, val choices: List<String>)

  /** The colour scheme of the page's own pages: the pause page, the breaks, the settings and the strip. */
  enum class Scheme(val label: String) { BLACK("Black"), NAVY("Navy") }

  /** The play clock's last five seconds (NFL-26): the border and the motor, the border alone, or nothing. */
  enum class ClockWarning(val label: String, val border: Boolean, val vibrate: Boolean) {
    FLASH_VIBRATE("Both", true, true), FLASH("Flash", true, false), OFF("Off", false, false)
  }

  companion object {
    val SCHEME = Setting("scheme", "Colour scheme", Scheme.entries.map { it.label })
    val CLOCK_WARNING = Setting("clock_warning", "Play clock warning", ClockWarning.entries.map { it.label })

    /** Every setting, in the order the page lists them. */
    val all = listOf(SCHEME, CLOCK_WARNING)
  }

  private val chosen = HashMap<String, Int>()

  /** The choice in effect for [s], as an index into its choices. */
  fun choice(s: Setting): Int = chosen[s.key] ?: 0

  /** Chooses [index] for [s]; false when nothing changed. */
  fun choose(s: Setting, index: Int): Boolean {
    require(index in s.choices.indices) { "${s.key}: no choice $index" }
    if (choice(s) == index) return false
    chosen[s.key] = index
    return true
  }

  val scheme: Scheme get() = Scheme.entries[choice(SCHEME)]
  val clockWarning: ClockWarning get() = ClockWarning.entries[choice(CLOCK_WARNING)]

  /** Each setting's saved choice (by its name, so a new choice's place in the list never changes an old one); unknown values keep the default. */
  fun load(get: (String) -> String?) {
    for (s in all) {
      val i = get(s.key)?.let { v -> s.choices.indexOf(v) } ?: -1
      if (i >= 0) chosen[s.key] = i
    }
  }

  fun save(put: (String, String) -> Unit) {
    for (s in all) put(s.key, s.choices[choice(s)])
  }
}
