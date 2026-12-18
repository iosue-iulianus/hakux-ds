package com.rfandango.haku_x.ds

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The fork's updater: its releases picked from lists built here, and the APK's checks. */
@RunWith(RobolectricTestRunner::class)
class DsUpdatesTest {
  private fun release(tag: String, apk: String? = "retrodx-$tag.apk", draft: Boolean = false, name: String = "RetroDX $tag") =
    JSONObject().apply {
      put("tag_name", tag)
      put("name", name)
      put("body", "notes for $tag")
      put("draft", draft)
      put("prerelease", true)
      put("assets", JSONArray().apply {
        put(JSONObject().put("name", "offense-plays.jpg").put("browser_download_url", "https://example.invalid/$tag/offense-plays.jpg").put("size", 10))
        if (apk != null) put(JSONObject().put("name", apk).put("browser_download_url", "https://example.invalid/$tag/$apk").put("size", 1234))
      })
    }

  private fun list(vararg r: JSONObject) = JSONArray().apply { r.forEach { put(it) } }

  @Test fun theForksPackagesOnly() {
    assertTrue(DsUpdates.isFork("io.github.iosue_iulianus.retrodx"))
    assertTrue(DsUpdates.isFork("io.github.iosue_iulianus.retrodx.debug"))
    assertFalse(DsUpdates.isFork("com.rfandango.haku_x"))
    assertFalse(DsUpdates.isFork("com.rfandango.haku_x.debug"))
    assertFalse(DsUpdates.isFork("io.github.iosue_iulianus.retrodx.other"))
    /* hakuX DS, the app before RetroDX (#77): another app now, never replaced by RetroDX's APK */
    assertFalse(DsUpdates.isFork("io.github.iosue_iulianus.hakux.ds"))
    assertFalse(DsUpdates.isFork("io.github.iosue_iulianus.hakux.ds.debug"))
  }

  @Test fun releasesReadFromTheRepositorysNameNow() {
    /* the repository renamed from hakux-ds (#95): GitHub redirects the old name, but builds name the new one */
    assertEquals("iosue-iulianus/retrodx", DsUpdates.REPO)
    assertEquals("https://api.github.com/repos/iosue-iulianus/retrodx/releases?per_page=30", DsUpdates.LIST_URL)
  }

  @Test fun releaseNumbersComeFromDevTags() {
    assertEquals(1, DsUpdates.releaseNumber("dev-1"))
    assertEquals(12, DsUpdates.releaseNumber("dev-12"))
    assertNull(DsUpdates.releaseNumber("v1.3.0"))
    assertNull(DsUpdates.releaseNumber("dev-"))
    assertNull(DsUpdates.releaseNumber("dev-1-rc"))
    assertNull(DsUpdates.releaseNumber("1.3.0-ds"))
    assertEquals("dev-3", DsUpdates.versionLabel(3))
  }

  @Test fun aDebugOverrideReadsEitherForm() {
    assertEquals(1, DsUpdates.overrideNumber("1\n"))
    assertEquals(0, DsUpdates.overrideNumber("0"))
    assertEquals(4, DsUpdates.overrideNumber("dev-4"))
    assertNull(DsUpdates.overrideNumber(""))
    assertNull(DsUpdates.overrideNumber("1.3.0"))
    assertNull(DsUpdates.overrideNumber("-2"))
  }

  @Test fun theHighestNumberWinsWhateverTheListOrder() {
    // numbers compared as numbers: dev-10 after dev-9
    val found = DsUpdates.newest(list(release("dev-9"), release("dev-10"), release("dev-2")))
    assertNotNull(found)
    assertEquals(10, found!!.number)
    assertEquals("RetroDX dev-10", found.name)
    assertEquals("notes for dev-10", found.notes)
    assertEquals("https://example.invalid/dev-10/retrodx-dev-10.apk", found.apkUrl)
    assertEquals(1234L, found.apkSize)
  }

  @Test fun draftsOtherTagsAndReleasesWithoutAnApkAreSkipped() {
    val found = DsUpdates.newest(list(
      release("dev-5", draft = true),
      release("dev-4", apk = null),
      release("v9.9.9"),
      release("dev-3"),
    ))
    assertEquals(3, found?.number)
    assertNull(DsUpdates.newest(list(release("dev-2", apk = null), release("v1.0"))))
    assertNull(DsUpdates.newest(JSONArray()))
  }

  @Test fun anUnnamedReleaseIsNamedByItsNumber() {
    assertEquals("RetroDX dev-2", DsUpdates.newest(list(release("dev-2", name = "")))?.name)
  }

  @Test fun onlyAHigherNumberIsAnUpdate() {
    val l = list(release("dev-1"), release("dev-2"))
    assertEquals(2, DsUpdates.newer(l, installed = 1)?.number)
    assertNull(DsUpdates.newer(l, installed = 2))
    assertNull(DsUpdates.newer(l, installed = 3))   // a local build ahead of the releases
  }

  @Test fun theApkMustBeThisAppsPackageAndKey() {
    val pkg = "io.github.iosue_iulianus.retrodx.debug"
    val key = setOf("38ca1a23")
    assertNull(DsUpdates.refusal(pkg, pkg, key, key))
    // never hakuX, even signed alike
    assertEquals("the download is com.rfandango.haku_x, not $pkg",
      DsUpdates.refusal(pkg, "com.rfandango.haku_x", key, key))
    // the release build's APK is another package for a debug build
    assertNotNull(DsUpdates.refusal(pkg, "io.github.iosue_iulianus.retrodx", key, key))
    assertEquals("the download isn't signed as this app", DsUpdates.refusal(pkg, pkg, key, setOf("other")))
    assertEquals("the download isn't signed as this app", DsUpdates.refusal(pkg, pkg, key, emptySet()))
    assertEquals("the download isn't signed as this app", DsUpdates.refusal(pkg, pkg, emptySet(), emptySet()))
    assertEquals("the download isn't an app", DsUpdates.refusal(pkg, null, key, key))
  }
}
