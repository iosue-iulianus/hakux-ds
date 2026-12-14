package com.rfandango.haku_x.ds

import com.rfandango.haku_x.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The version code is the release's number (#94, ds/docs/handoff.md HO-12): another app reads it. */
class VersionCodeTest {
  @Test fun theVersionCodeIs100PlusTheRelease() {
    assertEquals(100 + BuildConfig.DS_RELEASE, BuildConfig.VERSION_CODE)
  }

  /** Every build before the rule was 9: a release must be higher, or Android won't install it over them. */
  @Test fun aboveEveryBuildBefore() {
    assertTrue("${BuildConfig.VERSION_CODE}", BuildConfig.VERSION_CODE > 9)
  }
}
