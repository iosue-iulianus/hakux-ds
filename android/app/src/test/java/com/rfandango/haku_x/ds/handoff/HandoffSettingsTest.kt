package com.rfandango.haku_x.ds.handoff

import org.junit.Assert.assertEquals
import org.junit.Test

/** RetroDX's own Settings opened by another app (ds/docs/handoff.md HO-11). */
class HandoffSettingsTest {
  /** The name RetroDS starts (its RetrodxBridge): the prefix of the other names, the same in the debug build. */
  @Test fun theActionsName() {
    assertEquals("io.github.iosue_iulianus.retrodx.action.SETTINGS", Handoff.ACTION_SETTINGS)
    assertEquals(Handoff.ACTION_SETUP.substringBeforeLast('.'), Handoff.ACTION_SETTINGS.substringBeforeLast('.'))
  }
}
