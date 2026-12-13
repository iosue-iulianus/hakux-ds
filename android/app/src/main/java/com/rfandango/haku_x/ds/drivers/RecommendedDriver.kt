package com.rfandango.haku_x.ds.drivers

import android.content.Context
import android.net.Uri
import android.os.Build
import com.rfandango.haku_x.BuildConfig
import com.rfandango.haku_x.GpuDriverHelper
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * The graphics driver recommended for this device (#77), downloaded from its own release page,
 * never bundled or re-hosted, and pinned: one release, its size and its SHA-256. A download that
 * doesn't match isn't used. Put in use through GpuDriverHelper, as a package added in Settings, GPU
 * driver. Devices without one choose a driver file or keep the system driver; how recommendations
 * are kept for other devices is decided later.
 */
object RecommendedDriver {
  data class Driver(
    /** As the player reads it. */
    val name: String,
    /** The device it is for, as the player reads it. */
    val device: String,
    /** Where it comes from: its release's page. */
    val releasePage: String,
    /** The release's asset. */
    val url: String,
    /** The package's file name: stored under it, so the same release again replaces it. */
    val fileName: String,
    val size: Long,
    /** Lowercase hex. */
    val sha256: String,
  )

  /**
   * The Retroid Pocket Duo's (the owner, Dec 13, 2026: the one used with this app): the Turnip build
   * for its Adreno 722, release 5.1 (Oct 24, 2026). The repository states no licence, so it is only
   * ever downloaded from there. SHA-256 as GitHub lists the asset, and as the copy on the owner's
   * Duo hashes (device, Dec 14, 2026).
   */
  val TURNIP_DUO = Driver(
    name = "Turnip Duo v5.1",
    device = "Retroid Pocket Duo",
    releasePage = "https://github.com/sherft2607/turnip-adreno722-duo/releases/tag/5.1",
    url = "https://github.com/sherft2607/turnip-adreno722-duo/releases/download/5.1/Turnip-Duo-v5.1.zip",
    fileName = "Turnip-Duo-v5.1.zip",
    size = 2_654_653,
    sha256 = "f8d7ff8abb0493d1b4ba99094509548f97d944682fabe504c08192707f9ad11e",
  )

  /** The Duo's chip (Build.SOC_MODEL, Android 12 and later; its ro.soc.model, device, Dec 14, 2026). */
  private const val DUO_SOC = "CQ7790S"

  /**
   * The driver recommended for a device, or null: none (the player then chooses a driver file or
   * keeps the system driver: the owner, Dec 14, 2026). The Duo by its model name (Build.MODEL,
   * "Retroid Pocket Duo", in any case and spacing; not a longer name: a later model may have another
   * GPU), or by its chip when the name says something else (another firmware).
   */
  fun forDevice(model: String, soc: String): Driver? {
    val name = model.lowercase().replace(Regex("[^a-z0-9]+"), "")
    return when {
      name == "retroidpocketduo" -> TURNIP_DUO
      soc.trim().equals(DUO_SOC, ignoreCase = true) -> TURNIP_DUO
      else -> null
    }
  }

  /** This device's, where it can load a custom driver at all. */
  fun forThisDevice(): Driver? {
    val soc = if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL ?: "" else ""
    return forDevice(Build.MODEL ?: "", soc).takeIf { GpuDriverHelper.supportsCustomDriverLoading() }
  }

  /** Why a download wasn't used. */
  enum class Error { NETWORK, SIZE, CHECKSUM, NOT_A_DRIVER }

  class Failed(val error: Error, message: String) : IOException(message)

  /**
   * input copied to out, checked against d as it goes: never more than its size, then exactly its
   * size and its SHA-256. Throws Failed (SIZE, CHECKSUM) on a mismatch; out then holds what came.
   */
  fun copyChecked(input: InputStream, out: OutputStream, d: Driver, progress: (Long) -> Unit = {}) {
    val digest = MessageDigest.getInstance("SHA-256")
    val buf = ByteArray(64 * 1024)
    var total = 0L
    while (true) {
      val n = input.read(buf)
      if (n < 0) break
      total += n
      if (total > d.size) throw Failed(Error.SIZE, "more than ${d.size} bytes")
      digest.update(buf, 0, n)
      out.write(buf, 0, n)
      progress(total)
    }
    if (total != d.size) throw Failed(Error.SIZE, "$total bytes, not ${d.size}")
    val hex = digest.digest().joinToString("") { "%02x".format(it) }
    if (hex != d.sha256) throw Failed(Error.CHECKSUM, "SHA-256 $hex, not ${d.sha256}")
  }

  /**
   * d downloaded into the cache, checked (copyChecked), then added and put in use as Settings adds
   * a package (GpuDriverHelper.addDriver): its metadata. Blocking: off the main thread. The
   * download is deleted after, used or not.
   */
  fun download(context: Context, d: Driver, progress: (Long) -> Unit = {}): GpuDriverHelper.DriverMetadata {
    GpuDriverHelper.init(context)
    val dir = File(context.cacheDir, "driver-download").apply { deleteRecursively(); mkdirs() }
    val file = File(dir, d.fileName)
    try {
      val conn = (URL(d.url).openConnection() as HttpURLConnection).apply {
        connectTimeout = TIMEOUT_MS
        readTimeout = TIMEOUT_MS
        instanceFollowRedirects = true /* a release asset redirects to GitHub's file host */
        setRequestProperty("User-Agent", "RetroDX/${BuildConfig.VERSION_NAME} (Android)")
      }
      try {
        if (conn.responseCode != HttpURLConnection.HTTP_OK) {
          throw Failed(Error.NETWORK, "HTTP ${conn.responseCode}")
        }
        conn.inputStream.use { input -> FileOutputStream(file).use { copyChecked(input, it, d, progress) } }
      } catch (e: Failed) {
        throw e
      } catch (e: IOException) {
        throw Failed(Error.NETWORK, e.message ?: e.javaClass.simpleName)
      } finally {
        conn.disconnect()
      }
      val r = GpuDriverHelper.addDriver(context, Uri.fromFile(file), d.fileName)
      if (r.error != null || r.driver == null) throw Failed(Error.NOT_A_DRIVER, "not added: ${r.error}")
      return r.driver
    } finally {
      dir.deleteRecursively()
    }
  }

  private const val TIMEOUT_MS = 20_000
}
