package com.rfandango.haku_x.ds

import android.content.Context
import com.rfandango.haku_x.data.ModChoices

/**
 * hakuX DS: the core's extra launch arguments a game needs with one of its
 * mods on (mods/), by game key (title ID and certificate version).
 *
 * NFL 2K5 with its widescreen mod: the game draws its picture 640x448 in a
 * 720x480 frame with a black border, and the mod is made for that picture
 * shown full screen at 16:9 (ds/mods/nfl2k5_widescreen.py): the border is
 * cropped off (native/app/present.c).
 */
object GameTweaks {
  private class Tweak(val gameKey: String, val mod: String, val args: List<String>)

  private val TWEAKS = listOf(
    Tweak("53450030.1", "widescreen", listOf("crop=40x16")),
  )

  /** The arguments for this game, with its mods as chosen. */
  fun args(context: Context, gameKey: String): List<String> {
    val choices = ModChoices(context, gameKey)
    return TWEAKS.filter { it.gameKey.equals(gameKey, ignoreCase = true) && choices.mod(it.mod) }.flatMap { it.args }
  }
}
