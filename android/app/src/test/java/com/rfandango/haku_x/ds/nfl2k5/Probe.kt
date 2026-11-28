package com.rfandango.haku_x.ds.nfl2k5

import com.rfandango.haku_x.ds.GameMemory

/** Extra lines for the harness's state files: what the readers under work see (empty when nothing to add). */
object Probe {
  fun of(m: GameMemory, s: PlayCall.State?): String = ""
}
