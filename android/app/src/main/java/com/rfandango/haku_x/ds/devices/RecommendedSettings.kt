package com.rfandango.haku_x.ds.devices

import android.os.Build
import com.rfandango.haku_x.NativeCoreActivity
import com.rfandango.haku_x.ds.drivers.RecommendedDriver

/**
 * What RetroDX recommends for each device it knows (#77, #84): one table for the graphics driver and
 * the HLE GPU's render scale, so one place says what each device gets. A device not in it gets no
 * recommendation: the first start offers a driver file or the system driver, and the render scale
 * keeps upstream's default (NativeCoreActivity.DEFAULT_SCALE). A known device's scale is the default
 * until the player chooses one (defaultRenderScale, #82).
 *
 * Devices are found by their model as Android reports it (Build.MODEL), compared without case,
 * spaces or punctuation, and where a model name alone is too common, with the maker
 * (Build.MANUFACTURER). Only the exact name: a later model may have another GPU.
 */
object RecommendedSettings {
  data class Device(
    /** As the player reads it. */
    val name: String,
    /** Build.MODEL as the device reports it (any case, spacing or punctuation). */
    val model: String,
    /** Build.MANUFACTURER, when the model alone is too common a name; null: any maker. */
    val manufacturer: String? = null,
    /** Build.SOC_MODEL, found when the model name says something else (another firmware); null: none. */
    val soc: String? = null,
    /** The graphics driver to download at the first start; null: none (a file or the system driver). */
    val driver: RecommendedDriver.Driver? = null,
    /** The render scale (1 to 4) until the player chooses one; null: upstream's default. */
    val renderScale: Int? = null,
  )

  /**
   * The Retroid Pocket Duo (the owner's, the one this app is built for): its Turnip build and 3x
   * (the owner, Dec 14, 2026, #84). Build.MODEL "Retroid Pocket Duo"; its chip CQ7790S
   * (Build.SOC_MODEL, ro.soc.model, device, Dec 14, 2026).
   */
  val DUO = Device(
    name = "Retroid Pocket Duo",
    model = "Retroid Pocket Duo",
    soc = "CQ7790S",
    driver = RecommendedDriver.TURNIP_DUO,
    renderScale = 3,
  )

  /**
   * The AYN Thor: 3x (the owner, Dec 14, 2026, #84), no driver of its own yet (its Adreno 740 runs
   * the system driver). Not checked on a device (there is none here): Build.MODEL "Thor" and
   * Build.MANUFACTURER "AYN" as LineageOS's device tree for it sets them to match the stock
   * firmware (github.com/LineageOS/android_device_ayn_odin2thor, lineage_odin2thor.mk:
   * PRODUCT_MODEL := Thor, PRODUCT_MANUFACTURER := AYN), and as DeviceAtlas lists its model
   * ("Thor", deviceatlas.com/device-data/devices/ayn/thor). "Thor" alone is too common a name, so
   * the maker too. Its chip (Snapdragon 8 Gen 2) is in other devices: never found by it.
   */
  val THOR = Device(
    name = "AYN Thor",
    model = "Thor",
    manufacturer = "AYN",
    renderScale = 3,
  )

  val DEVICES = listOf(DUO, THOR)

  private fun key(s: String) = s.lowercase().replace(Regex("[^a-z0-9]+"), "")

  /** The table's entry for a device, or null: not one RetroDX knows. By name first, then by chip. */
  fun forDevice(manufacturer: String, model: String, soc: String): Device? {
    val m = key(model)
    val maker = key(manufacturer)
    DEVICES.firstOrNull { d ->
      key(d.model) == m && (d.manufacturer == null || key(d.manufacturer) == maker)
    }?.let { return it }
    val chip = soc.trim()
    if (chip.isEmpty()) return null
    return DEVICES.firstOrNull { d -> d.soc != null && d.soc.equals(chip, ignoreCase = true) }
  }

  /** This device's entry, or null. */
  fun forThisDevice(): Device? {
    val soc = if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL ?: "" else ""
    return forDevice(Build.MANUFACTURER ?: "", Build.MODEL ?: "", soc)
  }

  /** This device's recommended render scale, or null (Settings' "Recommended for this device"). */
  fun renderScaleForThisDevice(): Int? = forThisDevice()?.renderScale

  /**
   * The render scale of an install whose player never chose one (#82): this device's recommended
   * one, else upstream's default. Read, never written (AppPrefs.renderScale's default): an install
   * from before the table, set up already, gets it too, and a scale the player chose in Settings
   * (or a handoff set, HO-10) is stored, so it is kept.
   */
  fun defaultRenderScale(recommended: Int? = renderScaleForThisDevice()): Int =
    recommended ?: NativeCoreActivity.DEFAULT_SCALE
}
