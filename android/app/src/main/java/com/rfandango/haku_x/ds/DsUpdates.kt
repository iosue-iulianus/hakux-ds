package com.rfandango.haku_x.ds

import org.json.JSONArray

/**
 * RetroDX's own releases (iosue-iulianus/hakux-ds, the repository's name from when it was hakuX DS), for hakuX's updater (data/Updates.kt): the
 * fork's packages read these, never hakuX's (an APK from there would replace the player's hakuX).
 *
 * Releases are tagged `dev-<N>`, all pre-releases for now (GitHub's releases/latest skips those, so
 * the check reads the list). Each build carries its own N (BuildConfig.DS_RELEASE, set in
 * app/build.gradle.kts): a release is newer when its N is higher. Version names can't be compared
 * with the tags ("1.3.0-ds" against "dev-1").
 */
object DsUpdates {
  const val REPO = "iosue-iulianus/hakux-ds"
  /** The releases read: the newest first, as GitHub lists them; more than the fork will have unshipped. */
  const val LIST_URL = "https://api.github.com/repos/$REPO/releases?per_page=30"
  /** The fork's application id (RetroDX's, #77); the debug build's adds ".debug". */
  const val PACKAGE = "io.github.iosue_iulianus.retrodx"

  private val TAG = Regex("""^dev-(\d{1,6})$""")

  /** A package of the fork's (its release or debug build). */
  fun isFork(packageName: String): Boolean = packageName == PACKAGE || packageName == "$PACKAGE.debug"

  /** dev-<N>'s N, or null for any other tag. */
  fun releaseNumber(tag: String): Int? = TAG.matchEntire(tag.trim())?.groupValues?.get(1)?.toIntOrNull()

  /** How a release number reads to the player ("dev-2", after "RetroDX " in the strings: res-ds). */
  fun versionLabel(n: Int): String = "dev-$n"

  /**
   * The number a debug build reports instead of its own, from its files/debug_update_version (to
   * try the update path from an older number): "1" or "dev-1". Null: not a number.
   */
  fun overrideNumber(text: String): Int? {
    val t = text.trim()
    return t.toIntOrNull()?.takeIf { it >= 0 } ?: releaseNumber(t)
  }

  class Found(
    val number: Int,
    val name: String,
    /** The release notes, Markdown. */
    val notes: String,
    val apkUrl: String,
    val apkSize: Long,
  )

  /**
   * The newest release in GitHub's list (the releases API's JSON array): the highest dev-N that is
   * published (not a draft) and has an APK. Null when there is none.
   */
  fun newest(releases: JSONArray): Found? {
    var best: Found? = null
    for (i in 0 until releases.length()) {
      val r = releases.optJSONObject(i) ?: continue
      if (r.optBoolean("draft")) continue
      val n = releaseNumber(r.optString("tag_name")) ?: continue
      if (best != null && n <= best.number) continue
      val assets = r.optJSONArray("assets") ?: continue
      val apk = (0 until assets.length()).mapNotNull { assets.optJSONObject(it) }
        .firstOrNull { it.optString("name").endsWith(".apk", ignoreCase = true) && it.optString("browser_download_url").isNotEmpty() }
        ?: continue
      best = Found(
        number = n,
        name = r.optString("name").ifBlank { "RetroDX ${versionLabel(n)}" },
        notes = r.optString("body"),
        apkUrl = apk.getString("browser_download_url"),
        apkSize = apk.optLong("size"),
      )
    }
    return best
  }

  /** The newest release when it is newer than this build's number, or null. */
  fun newer(releases: JSONArray, installed: Int): Found? = newest(releases)?.takeIf { it.number > installed }

  /**
   * Why a downloaded APK can't replace this app, or null when it can: it must be this app's own
   * package (never hakuX's) and signed with exactly this app's certificates.
   */
  fun refusal(installedPackage: String, apkPackage: String?, ours: Set<String>, theirs: Set<String>): String? = when {
    apkPackage == null -> "the download isn't an app"
    apkPackage != installedPackage -> "the download is $apkPackage, not $installedPackage"
    ours.isEmpty() || ours != theirs -> "the download isn't signed as this app"
    else -> null
  }
}
